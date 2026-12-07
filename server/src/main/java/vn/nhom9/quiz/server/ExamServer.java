package vn.nhom9.quiz.server;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.security.SecureRandom;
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
    private static final int MAX_CLIENTS=100, MAX_RETAINED=1000, OUTPUT_CAPACITY=64;
    private static final long RETENTION_NANOS=TimeUnit.MINUTES.toNanos(15);
    private static final long WRITE_LIMIT_NANOS=TimeUnit.SECONDS.toNanos(3);
    private final int configuredPort;
    private final boolean demo;
    private final int secondsPerQuestion;
    private final Consumer<String> logger;
    private final QuestionBankStore questionBank=new QuestionBankStore();
    private final ConcurrentMap<Integer,ClientHandler> clients=new ConcurrentHashMap<>();
    private final ConcurrentMap<String,Attempt> retained=new ConcurrentHashMap<>();
    private final Object retentionLock=new Object();
    private final SecureRandom secrets=new SecureRandom();
    private final ConcurrentLinkedDeque<ExamResult> completed=new ConcurrentLinkedDeque<>();
    private final AtomicInteger clientSequence=new AtomicInteger();
    private final AtomicInteger completedTotal=new AtomicInteger();
    private final ScheduledThreadPoolExecutor timers=new ScheduledThreadPoolExecutor(4,r->{Thread t=new Thread(r,"exam-deadline");t.setDaemon(true);return t;});
    // Separate from question timers: transport backpressure never occupies a deadline worker.
    private final ScheduledExecutorService maintenance=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"exam-maintenance");t.setDaemon(true);return t;});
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
        maintenance.scheduleAtFixedRate(this::maintain,1,1,TimeUnit.SECONDS);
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
                    if(clients.size()>=MAX_CLIENTS){socket.close();continue;}
                    try{socket.setTcpNoDelay(true);}catch(IOException error){socket.close();throw error;}
                    id=clientSequence.incrementAndGet();handler=new ClientHandler(id,socket);clients.put(id,handler);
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
    public QuestionBankStore questionBank(){return questionBank;}
    public QuestionBankStore questionBankStore(){return questionBank;}
    public int connectedCount(){return clients.size();}
    public int activeCount(){
        int active=(int)retained.values().stream().filter(a->a.state.equals("IN_PROGRESS")).count();
        return active+(int)clients.values().stream().filter(c->{Attempt a=c.attempt;return a!=null&&!a.resumable&&a.state.equals("IN_PROGRESS");}).count();
    }
    public int completedCount(){return completedTotal.get();}
    public List<ExamResult> results(){return List.copyOf(completed);}
    /** Read-only best-effort UI snapshots, without taking a JDBC/session lock on EDT. */
    public List<String[]> sessions(){
        List<String[]> rows=new ArrayList<>();
        for(ClientHandler c:clients.values()){
            Student s=c.student;Attempt a=c.attempt;
            rows.add(new String[]{s==null?"—":s.id(),s==null?"Chưa nhập thông tin":s.fullName(),
                    c.socket.getRemoteSocketAddress().toString(),a==null?c.state:a.state,Math.min((a==null?c.index:a.index)+1,10)+"/10"});
        }
        for(Attempt a:retained.values())if(a.transport==null&&a.state.equals("IN_PROGRESS"))
            rows.add(new String[]{a.student.id(),a.student.fullName(),"Đang chờ kết nối lại",a.state,Math.min(a.index+1,10)+"/10"});
        rows.sort(Comparator.comparing(r->r[0]));return rows;
    }
    /** Queue an announcement independently for each greeted transport. Never writes to sockets here. */
    public int broadcast(String text){
        if(text==null)throw new IllegalArgumentException("Thông báo không được để trống.");
        String value=text.strip();
        if(value.isEmpty()||value.length()>1000||value.codePoints().anyMatch(c->Character.isISOControl(c)&&c!='\n'))
            throw new IllegalArgumentException("Thông báo cần có 1–1000 ký tự; chỉ cho phép xuống dòng.");
        if(!running)return 0;
        Message notice=Message.of("CMD_NOTICE",0,UUID.randomUUID().toString(),Long.toString(System.currentTimeMillis()),value);
        int delivered=0;
        for(ClientHandler c:clients.values())if(c.greeted&&c.offer(notice,false))delivered++;
        return delivered;
    }
    private void maintain(){
        long now=System.nanoTime();
        for(ClientHandler c:clients.values())if(c.writingSince!=0&&now-c.writingSince>=WRITE_LIMIT_NANOS)c.closeSocket();
        // Finished attempts have already relinquished their repository and timers.
        for(Attempt a:retained.values())if(!a.state.equals("IN_PROGRESS")&&now-a.retainUntil>=0)retained.remove(a.id,a);
    }
    private boolean retain(Attempt attempt){
        synchronized(retentionLock){
            if(closed)return false;
            if(retained.size()>=MAX_RETAINED){
                Attempt oldest=retained.values().stream().filter(a->!a.state.equals("IN_PROGRESS"))
                        .min(Comparator.comparingLong(a->a.retainUntil)).orElse(null);
                if(oldest!=null)retained.remove(oldest.id,oldest);
            }
            if(retained.size()>=MAX_RETAINED)return false;
            retained.put(attempt.id,attempt);return true;
        }
    }
    private void log(String text){try{logger.accept(text);}catch(RuntimeException ignored){}}
    @Override public void close(){
        List<ClientHandler> closing;
        synchronized(this){if(closed)return;closed=true;running=false;closing=List.copyOf(clients.values());}
        ServerSocket current=listener;if(current!=null)try{current.close();}catch(IOException ignored){}
        // Close first, so even an external writer holding a handler monitor is released.
        for(ClientHandler c:closing)c.closeSocket();
        for(ClientHandler c:closing)c.shutdown();
        for(Attempt a:retained.values())synchronized(a){a.abort();a.closeRepository();}
        retained.clear();timers.shutdownNow();maintenance.shutdownNow();
        log("Server đã dừng; các lượt chưa hoàn tất được đánh dấu gián đoạn.");
    }

    private record Outbound(Message message,boolean closeAfter){}
    private final class ClientHandler implements Runnable {
        final int id;
        final Socket socket;
        private volatile DataOutputStream output;
        private ExamRepository repository;
        private volatile boolean greeted;
        private boolean resumeEnabled;
        private boolean reviewOptionsEnabled;
        private volatile boolean disconnected;
        private boolean deliberateQuit;
        private final BlockingQueue<Outbound> outgoing=new ArrayBlockingQueue<>(OUTPUT_CAPACITY);
        private volatile long writingSince;
        private volatile Thread writer;
        volatile Student student;
        volatile String state="CONNECTED";
        volatile int index=-1;
        private volatile Attempt attempt;
        private ScheduledFuture<?> helloExpiry;
        ClientHandler(int id,Socket socket){this.id=id;this.socket=socket;}
        @Override public void run(){
            try{
                DataInputStream input=new DataInputStream(new BufferedInputStream(socket.getInputStream()));
                output=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
                writer=new Thread(this::writeLoop,"client-writer-"+id);writer.setDaemon(true);writer.start();
                while(!disconnected){Message request=Wire.read(input);handle(request);}
            }catch(EOFException|SocketException ignored){}
            catch(IOException error){if(!disconnected)log("Client #"+id+" ngắt do lỗi khung dữ liệu hoặc kết nối.");}
            finally{shutdown();}
        }
        private void writeLoop(){
            try{
                while(!disconnected){
                    Outbound frame=outgoing.take();writingSince=System.nanoTime();
                    try{Wire.write(output,frame.message());}finally{writingSince=0;}
                    if(frame.closeAfter()){closeSocket();return;}
                }
            }catch(InterruptedException error){Thread.currentThread().interrupt();}
            catch(IOException error){closeSocket();}
        }
        private boolean offer(Message message,boolean closeAfter){
            if(disconnected||socket.isClosed())return false;
            if(outgoing.offer(new Outbound(message,closeAfter)))return true;
            // A stalled reader cannot retain an unbounded event queue or block another client.
            closeSocket();return false;
        }
        private synchronized void handle(Message m)throws IOException{
            if(disconnected||deliberateQuit)return;
            if(m.requestId()==0){error(m,"REQUEST_ID","Mã yêu cầu phải lớn hơn 0.");return;}
            try{
                if(m.type().equals("CMD_HELLO")){
                    if(m.fields().isEmpty()){
                        if(!greeted){resumeEnabled=false;reviewOptionsEnabled=false;}
                    }else if(m.fields().size()==1&&m.field(0).equals("RESUME")){
                        if(greeted&&!resumeEnabled)throw new IllegalArgumentException("Cần chọn chế độ khôi phục khi bắt tay lần đầu.");
                        resumeEnabled=true;
                    }else if(m.fields().equals(List.of("RESUME","REVIEW_OPTIONS"))){
                        if(greeted&&(!resumeEnabled||!reviewOptionsEnabled))throw new IllegalArgumentException("Cần chọn nội dung xem lại khi bắt tay lần đầu.");
                        resumeEnabled=true;reviewOptionsEnabled=true;
                    }else throw new IllegalArgumentException("Số trường dữ liệu không đúng giao thức.");
                    if(helloExpiry!=null){helloExpiry.cancel(false);helloExpiry=null;}
                    // Queue HELLO before making this connection eligible for announcements.
                    send(Message.of("OK",m.requestId(),"SERVER","1","ExamFlow",demo?"DEMO":"SQL_SERVER"));greeted=true;return;
                }
                if(!greeted){error(m,"HELLO_REQUIRED","Cần thực hiện bắt tay kết nối trước.");return;}
                switch(m.type()){
                    case "CMD_PING" -> {fields(m,0);send(Message.of("OK",m.requestId(),"PONG"));}
                    case "CMD_SQL_CONFIG" -> configure(m);
                    case "CMD_STUDENT_INFO" -> register(m);
                    case "CMD_TOPICS" -> topics(m);
                    case "CMD_START_EXAM" -> startExam(m);
                    case "CMD_RESUME" -> resume(m);
                    case "CMD_SUBMIT_ANSWER" -> submit(m);
                    case "CMD_ABANDON" -> {fields(m,0);abandon();send(Message.of("OK",m.requestId(),"ABANDONED"));}
                    case "CMD_QUIT" -> {fields(m,0);deliberateQuit=true;abandon();if(!offer(Message.of("OK",m.requestId(),"BYE"),true))closeSocket();}
                    default -> error(m,"UNKNOWN_COMMAND","Lệnh không được hỗ trợ.");
                }
            }catch(IllegalArgumentException error){error(m,"INVALID_INPUT",error.getMessage()==null?"Dữ liệu gửi lên không hợp lệ.":error.getMessage());}
            catch(SQLException error){
                log("Client #"+id+" gặp lỗi CSDL (SQLState "+Objects.toString(error.getSQLState(),"unknown")+").");
                Attempt a=attempt;if(a!=null)synchronized(a){a.abort();}
                error(m,"DATABASE_ERROR",databaseMessage(error));
            }
        }
        private void configure(Message m)throws IOException,SQLException{
            if(m.fields().size()!=6&&m.fields().size()!=7)throw new IllegalArgumentException("Thiếu hoặc thừa trường cấu hình SQL.");
            requireNotRunning();
            String host=bounded(m.field(0),1,255,"Địa chỉ SQL"),database=bounded(m.field(2),1,128,"Tên database");
            if(host.contains(";")||host.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Địa chỉ SQL không hợp lệ.");
            int port=parsePort(m.field(1));String auth=m.fields().size()==7?m.field(6):"SQL";
            if(!auth.equals("SQL")&&!auth.equals("WINDOWS"))throw new IllegalArgumentException("Kiểu xác thực SQL không hợp lệ.");
            boolean windows=auth.equals("WINDOWS");String username=bounded(m.field(3),windows||demo?0:1,128,"Tài khoản SQL");
            String password=m.field(4);if(password.length()>256)throw new IllegalArgumentException("Mật khẩu quá dài.");
            if(!m.field(5).equals("true")&&!m.field(5).equals("false"))throw new IllegalArgumentException("Tùy chọn chứng chỉ không hợp lệ.");
            ExamRepository candidate=demo?new DemoRepository(questionBank):new SqlRepository(host,port,database,username,password,Boolean.parseBoolean(m.field(5)),windows);
            ExamRepository previous=repository;repository=candidate;
            if(previous!=null)try{previous.close();}catch(SQLException|RuntimeException ignored){}
            releaseCompletedAttachment();attempt=null;student=null;index=-1;state="DATABASE_READY";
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
            releaseCompletedAttachment();attempt=null;student=new Student(studentId,name,phone);state="STUDENT_READY";index=-1;
            send(Message.of("OK",m.requestId(),"STUDENT",student.id()));
        }
        private void topics(Message m)throws IOException,SQLException{
            fields(m,0);requireRepository();
            // A repository/JDBC connection belongs to the attempt lock while it is active.
            List<QuestionBank.Item> items;Attempt a=attempt;
            if(a!=null)synchronized(a){items=repository.questions();}else items=repository.questions();
            Map<String,Integer> counts=new TreeMap<>();for(QuestionBank.Item item:items)counts.merge(item.topic(),1,Integer::sum);
            if(counts.size()>Wire.MAX_FIELDS/2)throw new IllegalArgumentException("Ngân hàng có quá nhiều chủ đề để liệt kê.");
            List<String> values=new ArrayList<>();counts.forEach((topic,count)->{values.add(topic);values.add(Integer.toString(count));});
            send(new Message("CMD_TOPICS",m.requestId(),values));
        }
        private void startExam(Message m)throws SQLException,IOException{
            if(m.fields().size()>1)throw new IllegalArgumentException("Số trường dữ liệu không đúng giao thức.");
            requireNotRunning();requireRepository();
            if(student==null)throw new IllegalArgumentException("Cần nhập thông tin sinh viên trước khi thi.");
            String topic=m.fields().isEmpty()?"":bounded(m.field(0),0,80,"Chủ đề");
            List<QuestionBank.Item> available=new ArrayList<>(repository.questions(topic));
            if(available.size()<10)throw new IllegalArgumentException("Chủ đề/ngân hàng câu hỏi cần có ít nhất 10 câu đang hoạt động.");
            Set<Integer> ids=new HashSet<>();
            for(QuestionBank.Item item:available){
                Question q=item.question();
                if(!ids.add(q.id())||q.text().isBlank()||q.text().length()>2000||q.options().size()!=4||
                        q.options().stream().anyMatch(o->o==null||o.isBlank()||o.length()>500)||!item.answer().matches("[A-D]"))
                    throw new IllegalArgumentException("Ngân hàng câu hỏi có dữ liệu không hợp lệ.");
            }
            Collections.shuffle(available);
            Attempt a=new Attempt(this,List.copyOf(available.subList(0,10)),resumeEnabled);
            synchronized(retentionLock){
                // A resumable attempt stays active after its transport detaches.
                // Admission and attachment happen under this same lock for every start.
                for(Attempt existing:retained.values()){
                    if(existing.state.equals("IN_PROGRESS")&&existing.student.id().equals(student.id()))
                        throw new IllegalArgumentException("Mã sinh viên "+student.id()+" đang thi ở một phiên khác.");
                }
                for(ClientHandler other:clients.values()){
                    Attempt existing=other.attempt;
                    if(other!=this&&existing!=null&&!existing.resumable&&existing.state.equals("IN_PROGRESS")&&existing.student.id().equals(student.id()))
                        throw new IllegalArgumentException("Mã sinh viên "+student.id()+" đang thi ở một phiên khác.");
                }
                if(a.resumable&&!retain(a)){error(m,"SERVER_BUSY","Server đã đạt giới hạn lượt thi lưu tạm. Vui lòng thử lại sau.");return;}
                releaseCompletedAttachment();attempt=a;
            }
            try{repository.begin(a.id,student,a.exam,a.startedAt);}
            catch(SQLException|RuntimeException error){synchronized(retentionLock){if(attempt==a)attempt=null;retained.remove(a.id,a);}throw error;}
            synchronized(a){
                a.syncView();log("Sinh viên "+student.id()+" bắt đầu lượt thi "+a.id.substring(0,8));
                if(a.resumable)a.emit(Message.of("CMD_SESSION",0,a.id,a.secret));
                a.emitQuestion(m.requestId());
            }
        }
        private void resume(Message m)throws IOException,SQLException{
            fields(m,2);
            if(!resumeEnabled){error(m,"RESUME_INVALID","Cần bắt tay với chế độ khôi phục lượt thi.");return;}
            String id=m.field(0),token=m.field(1);
            if(!id.matches("[0-9a-fA-F-]{36}")||!token.matches("[0-9a-f]{64}")){error(m,"RESUME_INVALID","Thông tin khôi phục không hợp lệ.");return;}
            Attempt a=retained.get(id);
            if(a==null){error(m,"RESUME_EXPIRED","Lượt thi không còn trong bộ nhớ của Server.");return;}
            synchronized(a){
                if(!MessageDigest.isEqual(a.secret.getBytes(java.nio.charset.StandardCharsets.US_ASCII),token.getBytes(java.nio.charset.StandardCharsets.US_ASCII))){error(m,"RESUME_INVALID","Thông tin khôi phục không hợp lệ.");return;}
                if(!a.state.equals("IN_PROGRESS")&&!a.state.equals("COMPLETED")||!a.state.equals("IN_PROGRESS")&&System.nanoTime()-a.retainUntil>=0){
                    error(m,"RESUME_EXPIRED","Lượt thi đã kết thúc hoặc hết thời gian lưu tạm.");return;
                }
                if(a.transport!=null&&a.transport!=this){error(m,"RESUME_ACTIVE","Lượt thi vẫn đang gắn với kết nối trước. Vui lòng thử lại.");return;}
                if(attempt!=null&&attempt!=a&&attempt.state.equals("IN_PROGRESS")){error(m,"RESUME_ACTIVE","Kết nối này đang có một lượt thi khác.");return;}
                if(a.state.equals("IN_PROGRESS")&&System.nanoTime()>=a.deadlineNanos){
                    try{a.settle("",true);a.advance();}
                    catch(SQLException error){a.abort();if(a.transport==null)a.closeRepository();throw error;}
                }
                releaseCompletedAttachment();
                if(repository!=null&&repository!=a.repository)try{repository.close();}catch(SQLException|RuntimeException ignored){}
                repository=a.repository;attempt=a;student=a.student;a.transport=this;a.syncView();
                send(Message.of("CMD_RESUMED",m.requestId(),a.id,a.student.id(),a.student.fullName(),a.student.phone(),a.storageMode));
                if(a.result!=null)a.emitResult(0);else a.emitCurrentQuestion(0);
            }
        }
        private void submit(Message m)throws IOException,SQLException{
            fields(m,3);String selected=m.field(2);
            if(!selected.isEmpty()&&!selected.matches("[A-D]"))throw new IllegalArgumentException("Đáp án phải là A, B, C, D hoặc bỏ trống.");
            int questionId;
            try{questionId=Integer.parseInt(m.field(1));}catch(NumberFormatException error){throw new IllegalArgumentException("Mã câu hỏi không hợp lệ.");}
            Attempt a=attempt;
            if(a==null){ack(m,false,"Câu hỏi đã chốt hoặc không thuộc lượt thi hiện tại.");return;}
            synchronized(a){
                if(a.transport!=this||!a.state.equals("IN_PROGRESS")||!a.id.equals(m.field(0))||a.exam.get(a.index).question().id()!=questionId){ack(m,false,"Câu hỏi đã chốt hoặc không thuộc lượt thi hiện tại.");return;}
                if(System.nanoTime()>=a.deadlineNanos){ack(m,false,"Đã hết thời gian trả lời câu này.");a.settle("",true);a.advance();return;}
                a.settle(selected,false);ack(m,true,"Đã ghi nhận câu trả lời.");a.advance();
            }
        }
        private void releaseCompletedAttachment(){
            Attempt previous=attempt;
            if(previous!=null)synchronized(previous){if(!previous.state.equals("IN_PROGRESS")&&previous.transport==this)previous.transport=null;}
        }
        private void abandon(){Attempt a=attempt;if(a!=null)synchronized(a){if(a.transport==this){a.abort();a.transport=null;}}attempt=null;index=-1;state=repository==null?"CONNECTED":student==null?"DATABASE_READY":"STUDENT_READY";}
        private void ack(Message request,boolean accepted,String message)throws IOException{send(Message.of("CMD_ANSWER_ACK",request.requestId(),Boolean.toString(accepted),message));}
        private void error(Message request,String code,String text)throws IOException{send(Message.of("ERROR",request.requestId(),code,text));}
        private void send(Message message)throws IOException{if(!offer(message,false))throw new IOException("Connection output unavailable");}
        private void requireRepository(){if(repository==null)throw new IllegalArgumentException("Cần cấu hình kết nối CSDL trước.");}
        private void requireNotRunning(){
            Attempt a=attempt;
            if(a!=null)synchronized(a){
                if(a.state.equals("IN_PROGRESS"))throw new IllegalArgumentException("Không thể thay đổi thông tin khi bài thi đang diễn ra.");
            }
        }
        private synchronized void expireBeforeHello(){
            if(greeted||disconnected)return;
            log("Client #"+id+" bị đóng vì không hoàn tất bắt tay trong "+PRE_HELLO_TIMEOUT_SECONDS+" giây.");
            closeSocket();shutdown();
        }
        void closeSocket(){try{socket.close();}catch(IOException ignored){}}
        void shutdown(){
            closeSocket();
            synchronized(this){
                if(disconnected)return;disconnected=true;if(helloExpiry!=null){helloExpiry.cancel(false);helloExpiry=null;}
                Attempt a=attempt;
                if(a!=null)synchronized(a){
                    if(a.transport==this){
                        a.transport=null;
                        if(a.state.equals("IN_PROGRESS")&&a.resumable&&!closed&&!deliberateQuit)repository=null;
                        else{a.abort();a.repository=null;}
                    }else if(a.repository==repository)repository=null;
                }
                if(repository!=null)try{repository.close();}catch(SQLException|RuntimeException ignored){}
                repository=null;outgoing.clear();Thread worker=writer;if(worker!=null)worker.interrupt();
                state="CLOSED";clients.remove(id);log("Client #"+id+" đã ngắt kết nối.");
            }
        }
    }

    /** All state transitions and repository access for one attempt use this monitor. */
    private final class Attempt {
        final String id=UUID.randomUUID().toString();
        final String secret;
        final boolean resumable;
        final Student student;
        final String storageMode;
        final long startedAt=System.currentTimeMillis();
        final List<QuestionBank.Item> exam;
        final List<Review> reviews=new ArrayList<>();
        volatile String state="IN_PROGRESS";
        volatile int index;
        volatile ClientHandler transport;
        volatile long retainUntil=Long.MAX_VALUE;
        private ExamRepository repository;
        private long deadlineNanos;
        private long deadlineMillis;
        private ScheduledFuture<?> timeout;
        private ExamResult result;
        Attempt(ClientHandler owner,List<QuestionBank.Item> exam,boolean resumable){
            this.transport=owner;this.student=owner.student;this.repository=owner.repository;this.storageMode=repository.mode();this.exam=exam;this.resumable=resumable;
            byte[] bytes=new byte[32];secrets.nextBytes(bytes);this.secret=HexFormat.of().formatHex(bytes);
        }
        void syncView(){ClientHandler c=transport;if(c!=null){c.student=student;c.state=state;c.index=index;}}
        void emit(Message m){ClientHandler c=transport;if(c!=null)c.offer(m,false);}
        void emitResult(long requestId){ClientHandler c=transport;if(c!=null)c.offer(Wire.result(requestId,result,c.reviewOptionsEnabled),false);}
        void settle(String selected,boolean timedOut)throws SQLException{
            QuestionBank.Item current=exam.get(index);boolean correct=current.answer().equals(selected);
            repository.answer(id,index+1,selected,correct,timedOut,System.currentTimeMillis());
            if(timeout!=null){timeout.cancel(false);timeout=null;}
            reviews.add(new Review(index+1,current.question().text(),selected,current.answer(),correct,timedOut,current.question().options()));
            log("Sinh viên "+student.id()+" · đã chốt câu "+(index+1)+"/10"+(timedOut?" (hết giờ)":""));
        }
        void advance()throws SQLException{
            index++;syncView();if(index<10){emitQuestion(0);return;}
            int right=(int)reviews.stream().filter(Review::correct).count(),skipped=(int)reviews.stream().filter(r->r.selected().isEmpty()).count();
            ExamResult finished=new ExamResult(id,student,right,10-right-skipped,skipped,10,right,startedAt,System.currentTimeMillis(),storageMode,reviews);
            repository.finish(finished);result=finished;state="COMPLETED";retainUntil=System.nanoTime()+RETENTION_NANOS;syncView();
            // An attached handler retains its configuration for a new attempt; a detached attempt closes JDBC now.
            if(transport==null)closeRepository();else repository=null;
            completedTotal.incrementAndGet();completed.addFirst(finished);while(completed.size()>1000)completed.pollLast();
            emitResult(0);log("Sinh viên "+student.id()+" hoàn tất · "+right+"/10 · "+storageMode);
        }
        void emitQuestion(long requestId){
            int expected=index;deadlineNanos=System.nanoTime()+TimeUnit.SECONDS.toNanos(secondsPerQuestion);deadlineMillis=System.currentTimeMillis()+secondsPerQuestion*1000L;
            timeout=timers.schedule(()->onTimeout(expected),Math.max(0,deadlineNanos-System.nanoTime()),TimeUnit.NANOSECONDS);
            emitCurrentQuestion(requestId);
        }
        void emitCurrentQuestion(long requestId){emit(Wire.question(requestId,new QuestionEvent(id,index+1,10,exam.get(index).question(),deadlineMillis,secondsPerQuestion)));}
        private synchronized void onTimeout(int expected){
            if(!state.equals("IN_PROGRESS")||index!=expected)return;
            long remaining=deadlineNanos-System.nanoTime();
            if(remaining>0){timeout=timers.schedule(()->onTimeout(expected),remaining,TimeUnit.NANOSECONDS);return;}
            try{settle("",true);advance();}
            catch(SQLException error){abort();emit(Message.of("ERROR",0,"DATABASE_ERROR",databaseMessage(error)));if(transport==null)closeRepository();}
            catch(RuntimeException error){
                // Driver/runtime failures must terminate this authority rather than silently cancel its scheduled future.
                abort();emit(Message.of("ERROR",0,"SESSION_ERROR","Không thể tiếp tục lượt thi. Vui lòng cấu hình lại kết nối hoặc liên hệ quản trị viên."));
                if(transport==null)closeRepository();
                log("Lượt thi "+id.substring(0,8)+" đã dừng do lỗi xử lý nội bộ.");
            }
        }
        void abort(){
            if(timeout!=null){timeout.cancel(false);timeout=null;}
            if(state.equals("IN_PROGRESS")){
                state="INTERRUPTED";syncView();retained.remove(id,this);
                try{if(repository!=null)repository.interrupt(id,System.currentTimeMillis());}
                catch(SQLException|RuntimeException ignored){log("Không thể cập nhật trạng thái gián đoạn cho lượt thi "+id.substring(0,8)+"; cần kiểm tra CSDL.");}
            }
        }
        void closeRepository(){ExamRepository closing=repository;repository=null;if(closing!=null)try{closing.close();}catch(SQLException|RuntimeException ignored){}}
    }
    private static void fields(Message message,int count){if(message.fields().size()!=count)throw new IllegalArgumentException("Số trường dữ liệu không đúng giao thức.");}
    private static String bounded(String input,int min,int max,String label){
        String value=input.strip();
        if(value.length()<min||value.length()>max||value.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException(label+" cần có "+min+"–"+max+" ký tự hợp lệ.");
        return value;
    }
    private static int parsePort(String input){try{int port=Integer.parseInt(input);if(port>=1&&port<=65535)return port;}catch(NumberFormatException ignored){}throw new IllegalArgumentException("Cổng SQL phải từ 1 đến 65535.");}
    private static String databaseMessage(SQLException error){
        if("JDBC_DRIVER".equals(error.getSQLState()))return "Thiếu Microsoft JDBC Driver. Chạy scripts/setup-jdbc.ps1 rồi mở lại Server.";
        if("QUESTION_COUNT".equals(error.getSQLState()))return "Ngân hàng câu hỏi SQL cần có ít nhất 10 câu đang hoạt động (HoatDong=1). Hãy chạy database/02_seed.sql.";
        if(error.getErrorCode()==18456)return "SQL Server từ chối đăng nhập. Kiểm tra tài khoản, mật khẩu và chế độ xác thực.";
        if(error.getErrorCode()==4060)return "Không mở được database. Kiểm tra tên database và quyền tài khoản.";
        if(error.getErrorCode()==208||error.getErrorCode()==207)return "Cấu trúc database chưa đúng. Hãy chạy database/01_schema.sql và database/02_seed.sql.";
        return "Thao tác SQL chưa thành công. Kiểm tra địa chỉ/cổng, chứng chỉ, quyền truy cập và trạng thái dịch vụ. Phần đã lưu được giữ trong CSDL.";
    }
}
