package vn.nhom9.quiz.client;

import vn.nhom9.quiz.common.Message;
import vn.nhom9.quiz.common.Wire;
import vn.nhom9.quiz.server.ExamServer;
import javax.swing.SwingUtilities;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.lang.reflect.Field;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Headless regressions for TCP/EDT delivery and the server's registration rules. */
public final class ClientConnectionChecks {
    private static int passed;

    public static void main(String[] args)throws Exception{
        if(args.length==1&&args[0].equals("--pong-only")){heartbeatRepliesReachApplication();return;}
        queuedFramesBeforeEof(false);
        queuedFramesBeforeEof(true);
        silentServerExpiresClientConnection();
        heartbeatRepliesReachApplication();
        List<String> callbacks=new ArrayList<>();
        ClientConnection closed=new ClientConnection(m->callbacks.add("message"),e->callbacks.add("failure"));
        closed.close();closed.connect("localhost",1,()->callbacks.add("connected"));closed.send("CMD_HELLO");
        SwingUtilities.invokeAndWait(()->{});
        check(callbacks.isEmpty(),"Connecting/sending after explicit close is harmless and emits no callback");
        check(ClientWindow.studentValidation("SV_123","Nguyễn An","1234567")==null,"Client accepts the server's seven-digit phone minimum");
        check(ClientWindow.studentValidation("A".repeat(32),"Nguyễn "+"A".repeat(113),"+123456789012345")==null,"Client accepts the server's 32-character ID and 120-character name maxima");
        check(ClientWindow.studentValidation("AB","Nguyễn An","1234567")!=null,"Client rejects a two-character student ID before sending");
        check(ClientWindow.studentValidation("SV.A","Nguyễn An","1234567")!=null,"Client rejects student-ID punctuation unsupported by the server");
        check(ClientWindow.studentValidation("SVÉ","Nguyễn An","1234567")!=null,"Client rejects student IDs outside the server's ASCII alphabet");
        check(ClientWindow.studentValidation("SVA","12","1234567")!=null,"Client rejects a name without two letters");
        check(ClientWindow.studentValidation("SVA","An\nBình","1234567")!=null,"Client rejects control characters in names");
        check(ClientWindow.studentValidation("SVA","A".repeat(121),"1234567")!=null,"Client rejects names above the server limit");
        check(ClientWindow.studentValidation("SVA","Nguyễn An","123456")!=null,"Client rejects phones below the server limit");
        System.out.println("CLIENT CONNECTION CHECKS PASSED: "+passed+" (headless Swing dispatch + real TCP)");
    }

    private static void queuedFramesBeforeEof(boolean explicitClose)throws Exception{
        CountDownLatch connected=new CountDownLatch(1),edtBlocked=new CountDownLatch(1),releaseEdt=new CountDownLatch(1),send=new CountDownLatch(1),failed=new CountDownLatch(1);
        List<String> events=new ArrayList<>();AtomicReference<Throwable> serverError=new AtomicReference<>();
        try(ServerSocket listener=new ServerSocket(0)){
            listener.setSoTimeout(5000);
            Thread server=new Thread(()->{
                try(Socket peer=listener.accept()){
                    await(send,"permission to send complete frame");
                    Wire.write(new DataOutputStream(peer.getOutputStream()),Message.of("CMD_RESULT",7,"complete-frame"));
                }catch(Throwable error){serverError.set(error);}
            },"client-eof-regression-server");server.setDaemon(true);server.start();
            try(ClientConnection connection=new ClientConnection(message->{events.add("message:"+message.field(0));events.add("edt:"+SwingUtilities.isEventDispatchThread());},failure->{events.add("failure");failed.countDown();})){
                connection.connect("localhost",listener.getLocalPort(),connected::countDown);
                await(connected,"connected callback");
                SwingUtilities.invokeLater(()->{edtBlocked.countDown();try{await(releaseEdt,"EDT test barrier");}catch(Exception error){throw new RuntimeException(error);}});
                await(edtBlocked,"EDT to reach barrier");send.countDown();
                Field closed=ClientConnection.class.getDeclaredField("closed");closed.setAccessible(true);
                long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
                while(!closed.getBoolean(connection)&&System.nanoTime()<end)Thread.sleep(5);
                check(closed.getBoolean(connection),"EOF closes transport resources while the EDT is occupied");
                if(explicitClose)connection.close();
                releaseEdt.countDown();
                if(!explicitClose)await(failed,"failure callback after final frame");
                SwingUtilities.invokeAndWait(()->{});
                check(explicitClose?events.isEmpty():events.equals(List.of("message:complete-frame","edt:true","failure")),explicitClose?"Explicit close suppresses messages and failure callbacks already queued":"A complete frame reaches the EDT before the following EOF failure");
                server.join(1000);if(serverError.get()!=null)throw new AssertionError("Test TCP server failed",serverError.get());
            }finally{send.countDown();releaseEdt.countDown();}
        }
    }
    private static void silentServerExpiresClientConnection()throws Exception{
        CountDownLatch connected=new CountDownLatch(1),pingReceived=new CountDownLatch(1),failed=new CountDownLatch(1);
        AtomicReference<String> received=new AtomicReference<>();AtomicReference<Throwable> serverError=new AtomicReference<>();
        List<String> callbacks=new ArrayList<>();
        try(ServerSocket listener=new ServerSocket(0)){
            listener.setSoTimeout(5000);
            Thread server=new Thread(()->{
                try(Socket peer=listener.accept()){
                    Message ping=Wire.read(new DataInputStream(peer.getInputStream()));
                    received.set(ping.type());pingReceived.countDown();
                    while(peer.getInputStream().read()!=-1){}
                }catch(Throwable error){serverError.set(error);}
            },"silent-server-liveness-regression");server.setDaemon(true);server.start();
            try(ClientConnection connection=new ClientConnection(message->callbacks.add("message"),failure->{callbacks.add("failure:"+failure);failed.countDown();},25,250)){
                connection.connect("localhost",listener.getLocalPort(),connected::countDown);
                await(connected,"connected callback before silent peer timeout");
                await(pingReceived,"client heartbeat to the silent peer");
                await(failed,"failure callback for an unresponsive peer");
                SwingUtilities.invokeAndWait(()->{});
                Field closed=ClientConnection.class.getDeclaredField("closed");closed.setAccessible(true);
                check("CMD_PING".equals(received.get()),"Client did not send a liveness probe after TCP connect");
                check(closed.getBoolean(connection),"Unresponsive peer did not close the Client transport");
                check(callbacks.size()==1&&callbacks.get(0).startsWith("failure:"),"Silent peer surfaced an unexpected frame or missed its failure callback");
            }finally{server.join(2000);}
            if(serverError.get()!=null)throw new AssertionError("Silent-peer fixture failed",serverError.get());
        }
    }
    private static void heartbeatRepliesReachApplication()throws Exception{
        CountDownLatch connected=new CountDownLatch(1);LinkedBlockingQueue<Message> replies=new LinkedBlockingQueue<>();
        AtomicReference<String> failure=new AtomicReference<>();
        try(ExamServer server=new ExamServer(0,true,30,line->{})){
            server.start();
            try(ClientConnection connection=new ClientConnection(message->{
                if(!SwingUtilities.isEventDispatchThread())throw new AssertionError("Reply did not reach the EDT");
                replies.add(message);
            },failure::set)){
                connection.connect("localhost",server.port(),connected::countDown);await(connected,"heartbeat test connection");
                long helloId=connection.send("CMD_HELLO");Message hello=replies.poll(5,TimeUnit.SECONDS);
                check(hello!=null&&hello.requestId()==helloId&&hello.type().equals("OK"),"HELLO reaches the application before heartbeat probes");
                for(int i=0;i<2;i++){
                    long pingId=connection.send("CMD_PING");Message pong=replies.poll(5,TimeUnit.SECONDS);
                    check(pong!=null&&pong.requestId()==pingId&&pong.type().equals("OK")&&pong.fields().equals(List.of("PONG")),
                            "Requested PONG reaches application liveness and pending-request handling on the EDT");
                }
                check(failure.get()==null,"Healthy PONG replies do not fail the transport");
            }
        }
    }
    private static void await(CountDownLatch latch,String label)throws Exception{if(!latch.await(5,TimeUnit.SECONDS))throw new AssertionError("Timed out waiting for "+label);}
    private static void check(boolean condition,String label){if(!condition)throw new AssertionError(label);System.out.println("PASS "+(++passed)+": "+label);}
}
