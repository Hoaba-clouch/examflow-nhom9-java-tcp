package vn.nhom9.quiz.tests;

import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;
import vn.nhom9.quiz.common.*;
import vn.nhom9.quiz.common.Models.*;
import vn.nhom9.quiz.server.ExamServer;
import vn.nhom9.quiz.server.QuestionBankStore;

/** Real ephemeral-TCP DEMO checks. No real SQL Server persistence is exercised here. */
public final class UpgradeNetworkChecks {
    private static int passed;
    private UpgradeNetworkChecks() {}
    public static void main(String[] args)throws Exception{
        if(args.length==1&&args[0].equals("--duplicate-student-only")){
            run("A detached active attempt blocks a second exam for the same student",UpgradeNetworkChecks::detachedStudentAdmission);return;
        }
        run("Opt-in resume authenticates, excludes a second transport, and preserves deadlines",UpgradeNetworkChecks::resume);
        run("A detached active attempt blocks a second exam for the same student",UpgradeNetworkChecks::detachedStudentAdmission);
        run("Detached attempts keep authoritative timers and recover a final result exactly once",UpgradeNetworkChecks::detachedCompletion);
        run("Topic counts, exact-topic selection and bank snapshots share one server store",UpgradeNetworkChecks::topics);
        run("Notices reach two clients with validated content and no exam-state change",UpgradeNetworkChecks::broadcast);
        run("A stuck output writer cannot stall deadlines or a healthy peer",UpgradeNetworkChecks::slowWriter);
        run("Explicit quit/abandon and legacy disconnect release attempts",UpgradeNetworkChecks::abandon);
        run("Completed attachment changes and finite retention release old sessions",UpgradeNetworkChecks::retention);
        run("Simulated SQL failure serializes cleanup before configuration replacement",UpgradeNetworkChecks::sqlCleanup);
        run("Unchecked repository failures terminate timers and still release transport resources",UpgradeNetworkChecks::uncheckedFailure);
        run("Retained attempt admission is bounded while detached active work is protected",UpgradeNetworkChecks::capacity);
        System.out.println("UPGRADE TCP DEMO RESULT: "+passed+" passed (not real SQL persistence)");
    }
    private static void resume()throws Exception{
        try(ExamServer server=server(3);Peer original=ready(server,"RESUME01",true);Peer challenger=new Peer(server.port())){
            Started first=original.start("");
            check(first.token.matches("[0-9a-f]{64}"),"Session secret is not random 256-bit hex");
            challenger.hello(true);
            error(challenger.request("CMD_RESUME",first.id,"bad"),"RESUME_INVALID");
            String wrong=first.token.charAt(0)=='0'?"1"+first.token.substring(1):"0"+first.token.substring(1);
            error(challenger.request("CMD_RESUME",first.id,wrong),"RESUME_INVALID");
            error(challenger.request("CMD_RESUME",first.id,first.token),"RESUME_ACTIVE");
            original.close();await(()->server.connectedCount()==1,2000,"Old transport did not detach");
            Message recovered=challenger.request("CMD_RESUME",first.id,first.token);
            check(recovered.type().equals("CMD_RESUMED")&&recovered.fields().size()==5,"Invalid recovery envelope");
            check(recovered.field(1).equals("RESUME01")&&recovered.field(4).equals("DEMO"),"Recovered identity/storage changed");
            QuestionEvent replay=question(challenger.next());
            check(replay.number()==1&&replay.question().equals(first.question.question()),"Reconnect changed the unanswered question");
            check(replay.deadlineEpochMillis()==first.question.deadlineEpochMillis(),"Reconnect reset the deadline");
            Message after=challenger.answer(replay,"B");QuestionEvent second=question(after);
            Message duplicate=challenger.request("CMD_SUBMIT_ANSWER",first.id,Integer.toString(replay.question().id()),"A");
            check(duplicate.type().equals("CMD_ANSWER_ACK")&&duplicate.field(0).equals("false"),"Replayed answer was accepted twice");
            check(second.number()==2,"Recovered answer did not advance exactly once");
            check(challenger.request("CMD_PING").field(0).equals("PONG"),"Resume damaged transport framing");
        }
    }
    private static void detachedCompletion()throws Exception{
        try(ExamServer server=server(1);Peer first=ready(server,"DETACHED01",true)){
            Started started=first.start("");QuestionEvent q=started.question;
            // Nine accepted answers; leave the tenth question to its original server deadline.
            for(int i=1;i<10;i++)q=question(first.answer(q,"A"));
            check(q.number()==10,"Expected final question before disconnection");
            first.close();await(()->server.connectedCount()==0,2000,"Transport did not detach");
            await(()->server.completedCount()==1,3000,"Detached final question failed to expire/finish");
            check(server.activeCount()==0,"Completed detached attempt remains active");
            try(Peer recovered=new Peer(server.port())){
                recovered.hello(true);check(recovered.request("CMD_RESUME",started.id,started.token).type().equals("CMD_RESUMED"),"Completed recovery failed");
                ExamResult result=Wire.result(recovered.next());
                check(result.total()==10&&result.reviews().size()==10&&result.reviews().get(9).timedOut(),"Offline completion lost final timeout");
                check(result.reviews().subList(0,9).stream().noneMatch(Review::timedOut),"Answered questions became timeout duplicates");
                check(server.completedCount()==1&&server.results().size()==1,"Recovery counted completion twice");
                check(recovered.request("CMD_RESUME",started.id,started.token).type().equals("CMD_RESUMED"),"Idempotent recovery failed");
                Wire.result(recovered.next());check(server.completedCount()==1,"Repeat result replay counted completion twice");
            }
        }
        try(ExamServer server=server(1);Peer first=ready(server,"DETACHED02",true)){
            Started started=first.start("");first.close();await(()->server.connectedCount()==0,2000,"Transport did not detach");
            Thread.sleep(2200);
            try(Peer recovered=new Peer(server.port())){
                recovered.hello(true);recovered.request("CMD_RESUME",started.id,started.token);QuestionEvent q=question(recovered.next());
                check(q.number()>=3,"Disconnected timers paused");
                check(q.deadlineEpochMillis()>System.currentTimeMillis()-200,"Replay sent a stale expired question");
            }
        }
    }
    private static void detachedStudentAdmission()throws Exception{
        try(ExamServer server=server(30);Peer first=ready(server,"DETACHED_DUPLICATE01",true)){
            Started original=first.start("");first.close();
            await(()->server.connectedCount()==0,2000,"Original attempt did not detach");
            check(server.activeCount()==1,"Detached resumable attempt stopped being active");
            try(Peer second=ready(server,"DETACHED_DUPLICATE01",true)){
                error(second.request("CMD_START_EXAM"),"INVALID_INPUT");
                check(server.activeCount()==1,"Duplicate rejection changed the detached attempt count");
                check(second.request("CMD_RESUME",original.id,original.token).type().equals("CMD_RESUMED"),"Duplicate rejection damaged the original recovery credential");
                QuestionEvent recovered=question(second.next());
                check(recovered.attemptId().equals(original.id)&&recovered.deadlineEpochMillis()==original.question.deadlineEpochMillis(),
                        "Recovery after duplicate rejection changed the original question deadline");
                check(second.request("CMD_ABANDON").field(0).equals("ABANDONED")&&server.activeCount()==0,
                        "Abandoning the recovered attempt did not release student admission");
                Started retry=second.start("");
                check(!retry.id.equals(original.id)&&retry.question.number()==1&&server.activeCount()==1,
                        "Student could not start a fresh exam after explicit abandonment");
            }
        }
    }
    private static void topics()throws Exception{
        try(ExamServer server=server(3);Peer peer=ready(server,"TOPICS01",true)){
            Map<String,Integer> counts=topicCounts(peer.request("CMD_TOPICS"));
            check(counts.size()>=2&&counts.values().stream().allMatch(n->n>=10),"Seeded topics cannot form ten-question exams");
            String topic=counts.keySet().iterator().next();
            Set<Integer> eligible=new HashSet<>();for(QuestionBankStore.Entry row:server.questionBank().list())if(row.active()&&row.topic().equals(topic))eligible.add(row.id());
            Started started=peer.start(topic);QuestionEvent q=started.question;
            int firstId=q.question().id();QuestionBankStore.Entry edit=server.questionBank().list().stream().filter(e->e.id()==firstId).findFirst().orElseThrow();
            server.questionBank().save(new QuestionBankStore.Entry(edit.id(),edit.topic(),"Nội dung chỉnh sửa sau khi bắt đầu",edit.options(),edit.answer(),true));
            String oldText=q.question().text();Set<Integer> seen=new HashSet<>();ExamResult result;
            while(true){
                check(eligible.contains(q.question().id())&&seen.add(q.question().id()),"Topic exam included another topic/duplicate");
                Message next=peer.answer(q,"A");if(next.type().equals("CMD_RESULT")){result=Wire.result(next);break;}q=question(next);
            }
            check(seen.size()==10&&result.reviews().get(0).questionText().equals(oldText),"Bank edit mutated an in-progress snapshot");
            List<QuestionBankStore.Entry> topicRows=server.questionBank().list().stream().filter(e->e.active()&&e.topic().equals(topic)).toList();
            for(int i=9;i<topicRows.size();i++)server.questionBank().setActive(topicRows.get(i).id(),false);
            check(topicCounts(peer.request("CMD_TOPICS")).get(topic)==9,"Topic counts did not use edited shared bank");
            error(peer.request("CMD_START_EXAM",topic),"INVALID_INPUT");
            error(peer.request("CMD_START_EXAM","missing-topic"),"INVALID_INPUT");
            check(peer.start("").question.total()==10,"All-topics fallback failed after topic became undersized");
        }
    }
    private static void broadcast()throws Exception{
        try(ExamServer server=server(3);Peer first=ready(server,"NOTICE01",true);Peer second=new Peer(server.port());Peer unready=new Peer(server.port())){
            second.hello(true);Started started=first.start("");
            check(server.broadcast("Thông báo kiểm thử\nGiữ nguyên bài thi.")==2,"Broadcast recipient count must include greeted clients only");
            Message a=first.next(),b=second.next();
            check(a.type().equals("CMD_NOTICE")&&a.requestId()==0&&a.fields().size()==3,"Notice envelope differs from protocol");
            check(a.fields().equals(b.fields())&&a.longField(1)>0,"Recipients received different broadcast identity/timestamp");
            check(a.field(2).contains("\n")&&server.activeCount()==1,"Notice changed an exam or removed newlines");
            for(String invalid:List.of(" ","x".repeat(1001),"bad\ttext","bad\rtext","bad\u0000text")){
                try{server.broadcast(invalid);throw new AssertionError("Invalid notice accepted");}catch(IllegalArgumentException expected){}
            }
            check(first.request("CMD_PING").field(0).equals("PONG"),"Invalid broadcast damaged the client stream");
            check(question(first.answer(started.question,"A")).number()==2,"Notice advanced/changed the current question");
        }
    }
    private static void slowWriter()throws Exception{
        try(ExamServer server=server(1);Peer stuck=ready(server,"SLOW01",true);Peer healthy=new Peer(server.port())){
            healthy.hello(true);Started started=stuck.start("");
            Object handler=handlers(server).stream().filter(h->{try{return ((Socket)value(h,"socket")).getPort()==stuck.socket.getLocalPort();}catch(Exception error){throw new RuntimeException(error);}}).findFirst().orElseThrow();
            DataOutputStream original=(DataOutputStream)value(handler,"output");CountDownLatch blocked=new CountDownLatch(1);
            DataOutputStream stalled=new DataOutputStream(new OutputStream(){
                @Override public void write(int b)throws IOException{write(new byte[]{(byte)b},0,1);}
                @Override public void write(byte[] b,int off,int len)throws IOException{
                    blocked.countDown();Socket socket;
                    try{socket=(Socket)value(handler,"socket");}catch(Exception error){throw new IOException(error);}
                    while(!socket.isClosed())try{Thread.sleep(10);}catch(InterruptedException error){Thread.currentThread().interrupt();throw new IOException(error);}
                    throw new SocketException("Test-owned blocked output was closed");
                }
            });
            set(handler,"output",stalled);
            long begin=System.nanoTime();check(server.broadcast("Slow-reader isolation")==2,"Notice queue failed");
            check(TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-begin)<250,"Broadcast blocked caller");
            check(blocked.await(2,TimeUnit.SECONDS),"Did not establish stuck output");
            check(healthy.next().type().equals("CMD_NOTICE"),"Slow writer blocked another recipient");
            check(healthy.request("CMD_PING").field(0).equals("PONG"),"Slow writer blocked healthy protocol");
            Object retained=((Map<?,?>)value(server,"retained")).get(started.id);
            await(()->{try{return ((Integer)value(retained,"index"))>=2;}catch(Exception error){throw new RuntimeException(error);}},3000,"Blocked output stalled exam deadlines");
            await(()->{try{return ((Socket)value(handler,"socket")).isClosed();}catch(Exception error){throw new RuntimeException(error);}},5000,"Stuck output watchdog failed to close transport");
            check(server.activeCount()==1,"Watchdog interrupted opt-in retained attempt");
            // Keep the original stream reachable only for this test; no socket writer is left alive.
            check(original!=null,"Missing original stream");
        }
    }
    private static void abandon()throws Exception{
        try(ExamServer server=server(2)){
            Started abandoned;
            try(Peer peer=ready(server,"ABANDON01",true)){
                abandoned=peer.start("");check(peer.request("CMD_ABANDON").field(0).equals("ABANDONED"),"Abandon failed");
                check(server.activeCount()==0,"Abandon left active state");
                check(peer.request("CMD_PING").field(0).equals("PONG"),"Abandon closed reusable transport");
                Started quit=peer.start("");check(peer.request("CMD_QUIT").field(0).equals("BYE"),"QUIT did not flush acknowledgement");
                check(server.activeCount()==0,"QUIT retained an active attempt");
                try(Peer other=new Peer(server.port())){other.hello(true);error(other.request("CMD_RESUME",quit.id,quit.token),"RESUME_EXPIRED");}
            }
            try(Peer other=new Peer(server.port())){other.hello(true);error(other.request("CMD_RESUME",abandoned.id,abandoned.token),"RESUME_EXPIRED");}
            try(Peer legacy=ready(server,"LEGACY01",false)){QuestionEvent q=question(legacy.request("CMD_START_EXAM"));check(q.number()==1,"Legacy start contract changed");}
            await(()->server.activeCount()==0,2000,"Legacy disconnect retained attempt");
        }
    }
    private static void retention()throws Exception{
        try(ExamServer server=server(2);Peer peer=ready(server,"RETAIN01",true)){
            Started started=peer.start("");ExamResult result=finish(peer,started.question);
            check(result.attemptId().equals(started.id),"Wrong completed attempt");
            peer.request("CMD_STUDENT_INFO","RETAIN02","Sinh viên tiếp theo","0901234567");
            try(Peer recovery=new Peer(server.port())){
                recovery.hello(true);check(recovery.request("CMD_RESUME",started.id,started.token).type().equals("CMD_RESUMED"),"Completed attempt stayed attached after registration change");
                Wire.result(recovery.next());
            }
            Object a=((Map<?,?>)value(server,"retained")).get(started.id);set(a,"retainUntil",System.nanoTime()-1);
            await(()->{try{return !((Map<?,?>)value(server,"retained")).containsKey(started.id);}catch(Exception error){throw new RuntimeException(error);}},2500,"Expired result remained retained");
            try(Peer recovery=new Peer(server.port())){recovery.hello(true);error(recovery.request("CMD_RESUME",started.id,started.token),"RESUME_EXPIRED");}
            check(server.results().size()==1,"Session eviction removed the separately retained result history");
            Started next=peer.start("");peer.close();await(()->server.connectedCount()==0,2000,"Active transport did not detach");
            Object active=((Map<?,?>)value(server,"retained")).get(next.id);Object repository=value(active,"repository");server.close();
            check(((Map<?,?>)value(repository,"answers")).isEmpty(),"Shutdown leaked detached repository answers");
            check(((ScheduledThreadPoolExecutor)value(server,"timers")).isShutdown(),"Shutdown left deadline executor live");
        }
    }
    private static void sqlCleanup()throws Exception{
        CountDownLatch interruptEntered=new CountDownLatch(1),releaseInterrupt=new CountDownLatch(1);
        AtomicBoolean interrupting=new AtomicBoolean(),closeDuringCleanup=new AtomicBoolean();
        ExecutorService pool=Executors.newSingleThreadExecutor();
        try(ExamServer server=server(1);Peer peer=ready(server,"SQL_FAILURE01",true)){
            Object handler=handlers(server).get(0),original=value(handler,"repository");
            Class<?> contract=Class.forName("vn.nhom9.quiz.server.ExamRepository");
            Object failing=java.lang.reflect.Proxy.newProxyInstance(contract.getClassLoader(),new Class<?>[]{contract},(proxy,method,args)->{
                method.setAccessible(true);
                if(method.getName().equals("answer"))throw new java.sql.SQLException("Test-owned answer failure");
                if(method.getName().equals("interrupt")){
                    interrupting.set(true);interruptEntered.countDown();
                    try{if(!releaseInterrupt.await(5,TimeUnit.SECONDS))throw new java.sql.SQLException("Cleanup test release timed out");}
                    finally{interrupting.set(false);}
                }
                if(method.getName().equals("close")&&interrupting.get())closeDuringCleanup.set(true);
                try{return method.invoke(original,args);}catch(InvocationTargetException error){throw error.getCause();}
            });
            set(handler,"repository",failing);peer.start("");
            check(interruptEntered.await(3,TimeUnit.SECONDS),"Simulated SQL cleanup did not start");
            AtomicInteger errors=new AtomicInteger();
            Future<Message> reconfigured=pool.submit(()->{
                long id=++peer.sequence;
                Wire.write(peer.output,Message.of("CMD_SQL_CONFIG",id,"localhost","1433","QuizTcpNhom9","demo","demo","true"));
                Message response;
                do{response=peer.next();if(response.type().equals("ERROR")&&response.requestId()==0)errors.incrementAndGet();}while(response.requestId()!=id);
                return response;
            });
            Thread.sleep(150);
            check(!closeDuringCleanup.get()&&!reconfigured.isDone(),"Configuration closed/replaced a repository still inside abort cleanup");
            releaseInterrupt.countDown();
            check(reconfigured.get(3,TimeUnit.SECONDS).type().equals("OK"),"Configuration did not recover after SQL cleanup");
            check(errors.get()==1&&!closeDuringCleanup.get(),"Failure event/cleanup sequence was lost");
        }finally{releaseInterrupt.countDown();pool.shutdownNow();check(pool.awaitTermination(4,TimeUnit.SECONDS),"Failure test worker did not stop");}
    }
    private static void uncheckedFailure()throws Exception{
        AtomicBoolean closed=new AtomicBoolean();
        try(ExamServer server=server(1);Peer peer=ready(server,"RUNTIME_FAILURE01",true)){
            Object handler=handlers(server).get(0),original=value(handler,"repository");
            Class<?> contract=Class.forName("vn.nhom9.quiz.server.ExamRepository");
            Object failing=java.lang.reflect.Proxy.newProxyInstance(contract.getClassLoader(),new Class<?>[]{contract},(proxy,method,args)->{
                method.setAccessible(true);
                if(method.getName().equals("answer")||method.getName().equals("interrupt"))throw new IllegalStateException("INTERNAL_TEST_SECRET_MUST_NOT_BE_SENT");
                try{
                    Object result=method.invoke(original,args);
                    if(method.getName().equals("close")){closed.set(true);throw new IllegalStateException("Test-owned close failure");}
                    return result;
                }catch(InvocationTargetException error){throw error.getCause();}
            });
            set(handler,"repository",failing);Started started=peer.start("");
            Message failure=peer.next();error(failure,"SESSION_ERROR");
            check(failure.requestId()==0&&failure.fields().stream().noneMatch(f->f.contains("INTERNAL_TEST_SECRET")||f.contains(started.token)),"Internal failure leaked sensitive exception/token text");
            check(server.activeCount()==0&&!((Map<?,?>)value(server,"retained")).containsKey(started.id),"Unchecked timer failure left a recoverable active authority");
            peer.close();await(()->server.connectedCount()==0,2000,"Unchecked repository close failure leaked transport registration");
            check(closed.get(),"Interrupted repository was not closed");
        }
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static void capacity()throws Exception{
        try(ExamServer server=server(3);Peer peer=ready(server,"CAPACITY01",true)){
            Map retained=(Map)value(server,"retained");
            // Fill admission slots with aliases to one genuine active authority, avoiding 1,000 sockets/JDBC connections.
            Started active=peer.start("");Object authority=retained.get(active.id);
            for(int i=1;i<1000;i++)retained.put("test-slot-"+i,authority);
            try(Peer second=ready(server,"CAPACITY02",true)){
                error(second.request("CMD_START_EXAM"),"SERVER_BUSY");check(retained.size()==1000,"Admission grew beyond retention cap");
                check(retained.get(active.id)==authority&&value(authority,"state").equals("IN_PROGRESS"),"Admission evicted live detached-capable work");
                check(second.request("CMD_PING").field(0).equals("PONG"),"Capacity rejection damaged connection");
            }finally{retained.entrySet().removeIf(e->((Map.Entry)e).getKey().toString().startsWith("test-slot-"));}
        }
    }
    private record Started(String id,String token,QuestionEvent question){}
    private static ExamServer server(int seconds)throws Exception{ExamServer s=new ExamServer(0,true,seconds,ignored->{});s.start();return s;}
    private static Peer ready(ExamServer server,String student,boolean resume)throws Exception{
        Peer p=new Peer(server.port());try{p.hello(resume);check(p.request("CMD_SQL_CONFIG","localhost","1433","QuizTcpNhom9","demo","demo","true").type().equals("OK"),"Configure failed");check(p.request("CMD_STUDENT_INFO",student,"Sinh viên kiểm thử","0901234567").type().equals("OK"),"Register failed");return p;}catch(Throwable failure){p.close();throw failure;}
    }
    private static ExamResult finish(Peer peer,QuestionEvent q)throws Exception{while(true){Message next=peer.answer(q,"A");if(next.type().equals("CMD_RESULT"))return Wire.result(next);q=question(next);}}
    private static QuestionEvent question(Message message){check(message.type().equals("CMD_QUESTION")&&message.fields().size()==11,"Expected answer-key-free eleven-field question, got "+message.type());return Wire.question(message);}
    private static Map<String,Integer> topicCounts(Message message){check(message.type().equals("CMD_TOPICS")&&message.fields().size()%2==0,"Invalid topic envelope");Map<String,Integer> counts=new TreeMap<>();for(int i=0;i<message.fields().size();i+=2)counts.put(message.field(i),message.intField(i+1));return counts;}
    private static List<?> handlers(ExamServer server)throws Exception{return List.copyOf(((Map<?,?>)value(server,"clients")).values());}
    private static Object value(Object target,String name)throws Exception{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);}
    private static void set(Object target,String name,Object value)throws Exception{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);f.set(target,value);}
    private static void error(Message message,String code){check(message.type().equals("ERROR")&&message.field(0).equals(code),"Expected "+code+", got "+message.type()+message.fields());}
    private static void check(boolean condition,String failure){if(!condition)throw new AssertionError(failure);}
    private static void await(BooleanSupplier condition,long milliseconds,String failure)throws Exception{long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(milliseconds);while(!condition.getAsBoolean()){if(System.nanoTime()>=deadline)throw new AssertionError(failure);Thread.sleep(15);}}
    private interface Check{void run()throws Exception;}
    private static void run(String name,Check check)throws Exception{check.run();System.out.println("PASS "+(++passed)+" "+name);}
    private static final class Peer implements AutoCloseable{
        final Socket socket=new Socket();final DataInputStream input;final DataOutputStream output;long sequence;
        Peer(int port)throws IOException{socket.connect(new InetSocketAddress("127.0.0.1",port),2000);socket.setSoTimeout(5000);socket.setTcpNoDelay(true);input=new DataInputStream(new BufferedInputStream(socket.getInputStream()));output=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));}
        Message next()throws IOException{return Wire.read(input);}
        Message request(String type,String... fields)throws IOException{long id=++sequence;Wire.write(output,Message.of(type,id,fields));Message response=next();check(response.requestId()==id,"Unexpected event while awaiting "+type+": "+response.type());return response;}
        void hello(boolean resume)throws IOException{Message hello=resume?request("CMD_HELLO","RESUME"):request("CMD_HELLO");check(hello.type().equals("OK")&&hello.fields().equals(List.of("SERVER","1","ExamFlow","DEMO")),"HELLO compatibility changed");}
        Started start(String topic)throws IOException{long id=++sequence;Wire.write(output,Message.of("CMD_START_EXAM",id,topic));Message session=next();check(session.type().equals("CMD_SESSION")&&session.requestId()==0&&session.fields().size()==2,"Missing session event before first question");Message question=next();check(question.requestId()==id,"Wrong first question request id");QuestionEvent q=question(question);check(q.attemptId().equals(session.field(0)),"Session/question attempt mismatch");return new Started(session.field(0),session.field(1),q);}
        Message answer(QuestionEvent q,String selected)throws IOException{Message ack=request("CMD_SUBMIT_ANSWER",q.attemptId(),Integer.toString(q.question().id()),selected);check(ack.type().equals("CMD_ANSWER_ACK")&&ack.field(0).equals("true"),"Answer rejected");return next();}
        @Override public void close()throws IOException{socket.close();}
    }
}
