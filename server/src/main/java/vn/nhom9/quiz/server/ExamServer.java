package vn.nhom9.quiz.server;

import java.io.*;
import java.net.*;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import vn.nhom9.quiz.common.*;
import vn.nhom9.quiz.common.Models.*;

/** TCP application server: the sole owner of exam state, deadlines and scoring. */
public final class ExamServer implements AutoCloseable {
    private static final int PRE_HELLO_TIMEOUT_SECONDS=5;
    private static final int SOCKET_IDLE_TIMEOUT_MILLIS=60_000;
    private final int configuredPort;
    private final boolean demo;
    private final int secondsPerQuestion;
    private final Consumer<String> logger;
    private final ConcurrentMap<Integer,ClientHandler> clients=new ConcurrentHashMap<>();
    private final Set<String> activeStudents=ConcurrentHashMap.newKeySet();
    private final ConcurrentLinkedDeque<ExamResult> completed=new ConcurrentLinkedDeque<>();
    private final AtomicInteger clientSequence=new AtomicInteger();
    private final AtomicInteger completedTotal=new AtomicInteger();
    private final ScheduledThreadPoolExecutor timers=new ScheduledThreadPoolExecutor(4,r->{Thread t=new Thread(r,"exam-deadline");t.setDaemon(true);return t;});
    private volatile ServerSocket listener;
    private volatile boolean running;
    private volatile boolean closed;

    public ExamServer(int port,boolean demo,int secondsPerQuestion,Consumer<String> logger){
        if(port<0||port>65535)throw new IllegalArgumentException("Cổng không hợp lệ.");
        if(secondsPerQuestion<1||secondsPerQuestion>300)throw new IllegalArgumentException("Thời gian câu hỏi phải từ 1 đến 300 giây.");
        this.configuredPort=port;this.demo=demo;this.secondsPerQuestion=secondsPerQuestion;
        this.logger=logger==null?s->{}:logger;
        timers.setRemoveOnCancelPolicy(true);
    }
    public synchronized void start()throws IOException{
        if(closed)throw new IOException("Server đã đóng.");
        if(running)return;
        ServerSocket server=new ServerSocket();server.setReuseAddress(true);
        try{server.bind(new InetSocketAddress(configuredPort),100);}
        catch(IOException error){server.close();throw error;}
        listener=server;running=true;
        Thread acceptor=new Thread(this::acceptLoop,"exam-acceptor");acceptor.setDaemon(false);acceptor.start();
        log("Server lắng nghe cổng "+port()+" · "+(demo?"DEMO: dữ liệu chỉ trong bộ nhớ":"SQL Server: mỗi Client cấu hình kết nối riêng"));
    }
    private void acceptLoop(){
        while(running){
            try{
                Socket socket=listener.accept();
                int id;ClientHandler handler;
                synchronized(this){
                    if(!running){socket.close();break;}
                    if(clients.size()>=100){
                        log("Từ chối kết nối từ "+socket.getRemoteSocketAddress()+": máy chủ đã đạt tối đa 100 kết nối.");
                        socket.close();continue;
                    }
                    try{socket.setTcpNoDelay(true);}catch(IOException error){socket.close();throw error;}
                    id=clientSequence.incrementAndGet();
                    handler=new ClientHandler(id,socket);clients.put(id,handler);
                    handler.helloExpiry=timers.schedule(handler::expireBeforeHello,PRE_HELLO_TIMEOUT_SECONDS,TimeUnit.SECONDS);
                }
                Thread worker=new Thread(handler,"client-handler-"+id);worker.setDaemon(true);worker.start();
                log("Client #"+id+" đã kết nối từ "+socket.getRemoteSocketAddress());
            }catch(IOException error){if(running)log("Lỗi tiếp nhận kết nối: "+error.getClass().getSimpleName());}
        }
    }
    public int port(){ServerSocket current=listener;return current==null?configuredPort:current.getLocalPort();}
    public boolean isRunning(){return running;}
    public boolean isDemo(){return demo;}
    public int secondsPerQuestion(){return secondsPerQuestion;}
    public int connectedCount(){return clients.size();}
    public int activeCount(){return(int)clients.values().stream().filter(c->c.state.equals("IN_PROGRESS")).count();}
    public int completedCount(){return completedTotal.get();}
    public List<ExamResult> results(){return List.copyOf(completed);}
    /** Read-only best-effort UI snapshots, without taking a JDBC/session lock on EDT. */
    public List<String[]> sessions(){
        List<ClientHandler> snapshot=new ArrayList<>(clients.values());
        snapshot.sort(Comparator.comparing((ClientHandler c)->{Student s=c.student;return s==null?"":s.id();}).thenComparingInt(c->c.id));
        List<String[]> rows=new ArrayList<>(snapshot.size());
        for(ClientHandler c:snapshot){
            Student s=c.student;
            rows.add(new String[]{s==null?"—":s.id(),s==null?"Chưa nhập thông tin":s.fullName(),
                    c.socket.getRemoteSocketAddress().toString(),c.state,Math.min(c.index+1,10)+"/10"});
        }
        return rows;
    }
    private void log(String text){try{logger.accept(text);}catch(RuntimeException ignored){}}
    @Override public void close(){
        List<ClientHandler> closing;
        synchronized(this){if(closed)return;closed=true;running=false;closing=List.copyOf(clients.values());}
        ServerSocket current=listener;if(current!=null)try{current.close();}catch(IOException ignored){}
        // Closing sockets first releases any write holding a handler's session lock.
        for(ClientHandler c:closing)c.closeSocket();
        for(ClientHandler c:closing)c.shutdown();
        timers.shutdownNow();log("Server đã dừng; các lượt chưa hoàn tất được đánh dấu gián đoạn.");
    }

    private final class ClientHandler implements Runnable {
        final int id;
        final Socket socket;
        private DataOutputStream output;
        private ExamRepository repository;
        private boolean greeted;
        private volatile boolean disconnected;
        volatile Student student;
        volatile String state="CONNECTED";
        volatile int index=-1;
        private String attemptId;
        private String activeStudentId;
        private long startedAt;
        private long deadlineNanos;
        private List<QuestionBank.Item> exam=List.of();
        private final List<Review> reviews=new ArrayList<>();
        private ScheduledFuture<?> timeout;
        private ScheduledFuture<?> helloExpiry;
        ClientHandler(int id,Socket socket){this.id=id;this.socket=socket;}
        @Override public void run(){
            try{
                DataInputStream input=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
                output=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
                while(!disconnected){Message request=Wire.read(input);handle(request);}
            }catch(EOFException|SocketException ignored){}
            catch(IOException error){if(!disconnected)log("Client #"+id+" ngắt do lỗi khung dữ liệu hoặc kết nối.");}
            finally{shutdown();}
        }
        private synchronized void handle(Message m)throws IOException{
            if(disconnected)return;
            if(m.requestId()==0){error(m,"REQUEST_ID","Mã yêu cầu phải lớn hơn 0.");return;}
            try{
                if(m.type().equals("CMD_HELLO")){
                    fields(m,0);greeted=true;if(helloExpiry!=null)helloExpiry.cancel(false);
                    socket.setSoTimeout(SOCKET_IDLE_TIMEOUT_MILLIS);
                    send(Message.of("OK",m.requestId(),"SERVER","1","ExamFlow",demo?"DEMO":"SQL_SERVER",Long.toString(System.currentTimeMillis())));return;
                }
                if(!greeted){error(m,"HELLO_REQUIRED","Cần thực hiện bắt tay kết nối trước.");return;}
                switch(m.type()){
                    case "CMD_PING" -> {fields(m,0);send(Message.of("OK",m.requestId(),"PONG"));}
                    case "CMD_SQL_CONFIG" -> configure(m);
                    case "CMD_STUDENT_INFO" -> register(m);
                    case "CMD_START_EXAM" -> startExam(m);
                    case "CMD_SUBMIT_ANSWER" -> submit(m);
                    case "CMD_QUIT" -> {fields(m,0);send(Message.of("OK",m.requestId(),"BYE"));shutdown();}
                    default -> error(m,"UNKNOWN_COMMAND","Lệnh không được hỗ trợ.");
                }
            }catch(IllegalArgumentException error){error(m,"INVALID_INPUT",error.getMessage()==null?"Dữ liệu gửi lên không hợp lệ.":error.getMessage());}
            catch(SQLException error){
                log("Client #"+id+" gặp lỗi CSDL (SQLState "+Objects.toString(error.getSQLState(),"unknown")+").");
                if(state.equals("IN_PROGRESS"))abort();
                error(m,"DATABASE_ERROR",databaseMessage(error));
            }
        }
        private void configure(Message m)throws IOException,SQLException{
            if(m.fields().size()!=6&&m.fields().size()!=7)throw new IllegalArgumentException("Thiếu hoặc thừa trường cấu hình SQL.");
            requireNotRunning();
            String host=bounded(m.field(0),1,255,"Địa chỉ SQL"),database=bounded(m.field(2),1,128,"Tên database");
            if(host.contains(";")||host.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Địa chỉ SQL không hợp lệ.");
            int port=parsePort(m.field(1));
            String auth=m.fields().size()==7?m.field(6):"SQL";
            if(!auth.equals("SQL")&&!auth.equals("WINDOWS"))throw new IllegalArgumentException("Kiểu xác thực SQL không hợp lệ.");
            boolean windows=auth.equals("WINDOWS");
            String username=bounded(m.field(3),windows||demo?0:1,128,"Tài khoản SQL");
            String password=m.field(4);
            if(password.length()>256)throw new IllegalArgumentException("Mật khẩu quá dài.");
            if(!m.field(5).equals("true")&&!m.field(5).equals("false"))throw new IllegalArgumentException("Tùy chọn chứng chỉ không hợp lệ.");
            ExamRepository candidate=demo?new DemoRepository():new SqlRepository(host,port,database,username,password,Boolean.parseBoolean(m.field(5)),windows);
            ExamRepository previous=repository;repository=candidate;
            if(previous!=null)try{previous.close();}catch(SQLException ignored){}
            student=null;state="DATABASE_READY";
            send(Message.of("OK",m.requestId(),"DATABASE",demo?"DEMO: ngân hàng câu hỏi trong bộ nhớ, không lưu SQL.":"Đã kết nối SQL Server · "+database,repository.mode()));
            log("Client #"+id+" sẵn sàng CSDL · "+repository.mode());
        }
        private void register(Message m)throws IOException{
            fields(m,3);requireNotRunning();requireRepository();
            String studentId=bounded(m.field(0),3,32,"Mã sinh viên").toUpperCase(Locale.ROOT);
            if(!studentId.matches("[A-Z0-9_-]{3,32}"))throw new IllegalArgumentException("Mã sinh viên chỉ gồm chữ, số, dấu gạch ngang hoặc gạch dưới.");
            String name=bounded(m.field(1),2,120,"Họ tên");
            if(name.codePoints().filter(Character::isLetter).count()<2)throw new IllegalArgumentException("Họ tên cần có ít nhất hai chữ cái.");
            String phone=bounded(m.field(2),7,20,"Số điện thoại");
            if(!phone.matches("\\+?[0-9]{7,15}"))throw new IllegalArgumentException("Số điện thoại cần có 7–15 chữ số, có thể bắt đầu bằng +.");
            student=new Student(studentId,name,phone);state="STUDENT_READY";
            send(Message.of("OK",m.requestId(),"STUDENT",student.id()));
        }
        private void startExam(Message m)throws SQLException,IOException{
            fields(m,0);requireNotRunning();requireRepository();
            if(student==null)throw new IllegalArgumentException("Cần nhập thông tin sinh viên trước khi thi.");
            List<QuestionBank.Item> available=new ArrayList<>(repository.questions());
            if(available.size()<10)throw new IllegalArgumentException("Ngân hàng câu hỏi cần có ít nhất 10 câu đang hoạt động.");
            Set<Integer> ids=new HashSet<>();
            for(QuestionBank.Item item:available){
                Question q=item.question();
                if(!ids.add(q.id())||q.text().isBlank()||q.text().length()>2000||q.options().size()!=4||
                        q.options().stream().anyMatch(o->o==null||o.isBlank()||o.length()>500)||!item.answer().matches("[A-D]"))
                    throw new IllegalArgumentException("Ngân hàng câu hỏi có dữ liệu không hợp lệ.");
            }
            Collections.shuffle(available);
            exam=List.copyOf(available.subList(0,10));
            String nextId=UUID.randomUUID().toString();long started=System.currentTimeMillis();
            if(!activeStudents.add(student.id()))
                throw new IllegalArgumentException("Mã sinh viên "+student.id()+" đang thi ở một phiên khác.");
            try{
                repository.begin(nextId,student,exam,started);
            }catch(Throwable error){
                activeStudents.remove(student.id());
                try{repository.interrupt(nextId,System.currentTimeMillis());}
                catch(SQLException cleanupError){
                    if(cleanupError!=error)error.addSuppressed(cleanupError);
                    log("Không thể đối soát lượt thi "+nextId.substring(0,8)+" sau lỗi bắt đầu; cần kiểm tra trạng thái trong CSDL.");
                }
                throw error;
            }
            activeStudentId=student.id();attemptId=nextId;startedAt=started;index=0;reviews.clear();state="IN_PROGRESS";
            log("Sinh viên "+student.id()+" bắt đầu lượt thi "+attemptId.substring(0,8));
            emitQuestion(m.requestId());
        }
        private void submit(Message m)throws IOException,SQLException{
            fields(m,3);
            String selected=m.field(2);
            if(!selected.isEmpty()&&!selected.matches("[A-D]"))throw new IllegalArgumentException("Đáp án phải là A, B, C, D hoặc bỏ trống.");
            int questionId;
            try{questionId=Integer.parseInt(m.field(1));}catch(NumberFormatException error){throw new IllegalArgumentException("Mã câu hỏi không hợp lệ.");}
            if(!state.equals("IN_PROGRESS")||!Objects.equals(attemptId,m.field(0))||exam.get(index).question().id()!=questionId){
                ack(m,false,"Câu hỏi đã chốt hoặc không thuộc lượt thi hiện tại.");return;
            }
            if(System.nanoTime()>=deadlineNanos){
                ack(m,false,"Đã hết thời gian trả lời câu này.");settle("",true);advance();return;
            }
            settle(selected,false);ack(m,true,"Đã ghi nhận câu trả lời.");advance();
        }
        private void settle(String selected,boolean timedOut)throws SQLException{
            QuestionBank.Item current=exam.get(index);boolean correct=current.answer().equals(selected);
            repository.answer(attemptId,index+1,selected,correct,timedOut,System.currentTimeMillis());
            if(timeout!=null)timeout.cancel(false);
            reviews.add(new Review(index+1,current.question().text(),selected,current.answer(),correct,timedOut));
            log("Sinh viên "+student.id()+" · đã chốt câu "+(index+1)+"/10"+(timedOut?" (hết giờ)":""));
        }
        private void advance()throws IOException,SQLException{
            index++;
            if(index<10){emitQuestion(0);return;}
            int right=(int)reviews.stream().filter(Review::correct).count();
            int skipped=(int)reviews.stream().filter(r->r.selected().isEmpty()).count();
            ExamResult result=new ExamResult(attemptId,student,right,10-right-skipped,skipped,10,right,
                    startedAt,System.currentTimeMillis(),repository.mode(),reviews);
            repository.finish(result);state="COMPLETED";releaseActiveStudent();completedTotal.incrementAndGet();
            completed.addFirst(result);while(completed.size()>1000)completed.pollLast();
            send(Wire.result(0,result));
            log("Sinh viên "+student.id()+" hoàn tất · "+right+"/10 · "+repository.mode());
        }
        private void emitQuestion(long requestId)throws IOException{
            int expected=index;
            deadlineNanos=System.nanoTime()+TimeUnit.SECONDS.toNanos(secondsPerQuestion);
            long deadlineMillis=System.currentTimeMillis()+secondsPerQuestion*1000L;
            send(Wire.question(requestId,new QuestionEvent(attemptId,index+1,10,exam.get(index).question(),deadlineMillis,secondsPerQuestion)));
            timeout=timers.schedule(()->onTimeout(expected),Math.max(0,deadlineNanos-System.nanoTime()),TimeUnit.NANOSECONDS);
        }
        private synchronized void onTimeout(int expected){
            if(disconnected||!state.equals("IN_PROGRESS")||index!=expected)return;
            long remaining=deadlineNanos-System.nanoTime();
            if(remaining>0){timeout=timers.schedule(()->onTimeout(expected),remaining,TimeUnit.NANOSECONDS);return;}
            try{settle("",true);advance();}
            catch(SQLException error){abort();try{send(Message.of("ERROR",0,"DATABASE_ERROR",databaseMessage(error)));}catch(IOException ignored){shutdown();}}
            catch(IOException error){shutdown();}
        }
        private void ack(Message request,boolean accepted,String message)throws IOException{
            send(Message.of("CMD_ANSWER_ACK",request.requestId(),Boolean.toString(accepted),message));
        }
        private void error(Message request,String code,String text)throws IOException{send(Message.of("ERROR",request.requestId(),code,text));}
        private void send(Message message)throws IOException{Wire.write(output,message);}
        private void requireRepository(){if(repository==null)throw new IllegalArgumentException("Cần cấu hình kết nối CSDL trước.");}
        private void requireNotRunning(){if(state.equals("IN_PROGRESS"))throw new IllegalArgumentException("Không thể thay đổi thông tin khi bài thi đang diễn ra.");}
        private void abort(){
            if(timeout!=null)timeout.cancel(false);
            if(state.equals("IN_PROGRESS")){
                state="INTERRUPTED";releaseActiveStudent();
                try{repository.interrupt(attemptId,System.currentTimeMillis());}
                catch(SQLException ignored){log("Không thể cập nhật trạng thái gián đoạn cho Client #"+id+"; cần kiểm tra CSDL.");}
            }
        }
        private void releaseActiveStudent(){
            if(activeStudentId!=null){activeStudents.remove(activeStudentId);activeStudentId=null;}
        }
        private synchronized void expireBeforeHello(){
            if(greeted||disconnected)return;
            log("Client #"+id+" bị đóng vì không hoàn tất bắt tay trong "+PRE_HELLO_TIMEOUT_SECONDS+" giây.");
            closeSocket();shutdown();
        }
        void closeSocket(){
            try{socket.close();}catch(IOException ignored){}
        }
        void shutdown(){
            closeSocket();
            synchronized(this){
                if(disconnected)return;disconnected=true;if(helloExpiry!=null)helloExpiry.cancel(false);
                abort();
                if(repository!=null)try{repository.close();}catch(SQLException ignored){}
                state="CLOSED";clients.remove(id);log("Client #"+id+" đã ngắt kết nối.");
            }
        }
    }
    private static void fields(Message message,int count){if(message.fields().size()!=count)throw new IllegalArgumentException("Số trường dữ liệu không đúng giao thức.");}
    private static String bounded(String input,int min,int max,String label){
        String value=input.strip();
        if(value.length()<min||value.length()>max||value.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException(label+" cần có "+min+"–"+max+" ký tự hợp lệ.");
        return value;
    }
    private static int parsePort(String input){
        try{int port=Integer.parseInt(input);if(port>=1&&port<=65535)return port;}catch(NumberFormatException ignored){}
        throw new IllegalArgumentException("Cổng SQL phải từ 1 đến 65535.");
    }
    private static String databaseMessage(SQLException error){
        if("JDBC_DRIVER".equals(error.getSQLState()))return "Thiếu Microsoft JDBC Driver. Chạy scripts/setup-jdbc.ps1 rồi mở lại Server.";
        if("QUESTION_COUNT".equals(error.getSQLState()))return "Ngân hàng câu hỏi SQL cần có ít nhất 10 câu đang hoạt động (HoatDong=1). Hãy chạy database/02_seed.sql.";
        if(error.getErrorCode()==18456)return "SQL Server từ chối đăng nhập. Kiểm tra tài khoản, mật khẩu và chế độ xác thực.";
        if(error.getErrorCode()==4060)return "Không mở được database. Kiểm tra tên database và quyền tài khoản.";
        if(error.getErrorCode()==208||error.getErrorCode()==207)return "Cấu trúc database chưa đúng. Hãy chạy database/01_schema.sql và database/02_seed.sql.";
        return "Thao tác SQL chưa thành công. Kiểm tra địa chỉ/cổng, chứng chỉ, quyền truy cập và trạng thái dịch vụ. Phần đã lưu được giữ trong CSDL.";
    }
}
