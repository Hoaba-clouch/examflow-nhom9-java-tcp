package vn.nhom9.quiz.client;

import vn.nhom9.quiz.common.Message;
import vn.nhom9.quiz.common.Models.QuestionEvent;
import vn.nhom9.quiz.server.ExamServer;
import vn.nhom9.quiz.ui.Theme;
import vn.nhom9.quiz.ui.ThemeReveal;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

/** Real TCP DEMO through a test-owned fault-injecting relay; never claims SQL persistence. */
public final class ClientUpgradeChecks {
    private static int passed;
    private static final List<ClientWindow> windows=new ArrayList<>();
    public static void main(String[] args)throws Exception{
        edt(()->{Theme.install();Theme.setDark(false);Theme.reducedMotion=true;return null;});
        try{
            if(List.of(args).contains("--heartbeat-only")){healthyHeartbeat();System.out.println("CLIENT HEARTBEAT CHECKS PASSED: "+passed+" (hidden test-owned Swing window + real TCP DEMO)");return;}
            if(List.of(args).contains("--handshake-only")){silentHandshakes();System.out.println("CLIENT HANDSHAKE CHECKS PASSED: "+passed+" (silent test TCP peer, accelerated Swing timeout)");return;}
            if(List.of(args).contains("--visual-only")){
                try(ExamServer server=new ExamServer(0,true,30,s->{})){server.start();ClientWindow w=prepare(server.port());click(w,"primary");waitFor("visual exam",5000,()->question(w)!=null);
                    server.broadcast("Phòng thi lưu ý: kiểm tra phương án trước khi xác nhận. Chúc các bạn làm bài tốt!");waitFor("visual notice",5000,()->edt(()->!member(w,"notices",Map.class).isEmpty()));nativeEvidence(w);}
                System.out.println("CLIENT UPGRADE VISUAL CAPTURES: actual TCP DEMO notice + native light/dark, no SQL");return;
            }
            healthyHeartbeat();sameQuestionRecovery();offlineDeadlines();silentHandshakes();
            System.out.println("CLIENT UPGRADE CHECKS PASSED: "+passed+" (real TCP DEMO + fault relay, native Swing; no SQL persistence)");
        }finally{edt(()->{for(ClientWindow w:windows)w.dispose();Theme.reducedMotion=false;return null;});}
    }
    private static void healthyHeartbeat()throws Exception{
        try(ExamServer server=new ExamServer(0,true,30,s->{})){
            server.start();ClientWindow w=prepare(server.port());
            try{
                waitFor("ready requests completed",5000,()->edt(()->member(w,"pending",Map.class).isEmpty()));
                ClientConnection original=value(w,"connection",ClientConnection.class);
                javax.swing.Timer heartbeat=value(w,"heartbeatTimer",javax.swing.Timer.class);
                edt(()->{heartbeat.stop();return null;});
                for(int i=0;i<2;i++){
                    long stale=System.nanoTime()-TimeUnit.SECONDS.toNanos(19);
                    edt(()->{
                        set(w,"lastReceivedNanos",stale);
                        for(var listener:heartbeat.getActionListeners())listener.actionPerformed(new java.awt.event.ActionEvent(heartbeat,0,"test-heartbeat"));
                        check(member(w,"pending",Map.class).containsValue("HEARTBEAT"),"Window records its heartbeat request before asynchronous reply delivery");
                        return null;
                    });
                    waitFor("PONG refresh and request cleanup",3000,()->edt(()->member(w,"lastReceivedNanos",Long.class)>stale
                            &&!member(w,"pending",Map.class).containsValue("HEARTBEAT")));
                    check(value(w,"connection",ClientConnection.class)==original&&value(w,"connected",Boolean.class)
                                    &&!value(w,"reconnecting",Boolean.class),
                            "Healthy PONG refreshes the window watchdog and clears pending heartbeat without reconnecting");
                }
            }finally{edt(()->{w.dispose();return null;});}
            waitFor("heartbeat window cleanup",3000,()->server.connectedCount()==0);
            check(server.activeCount()==0,"Idle heartbeat regression creates no exam attempt and closes its own connection");
        }
    }
    private static void silentHandshakes()throws Exception{
        for(boolean resuming:List.of(false,true))try(ServerSocket silent=new ServerSocket(0,1,InetAddress.getLoopbackAddress())){
            AtomicReference<Socket> accepted=new AtomicReference<>();java.util.concurrent.atomic.AtomicBoolean eof=new java.util.concurrent.atomic.AtomicBoolean();
            Thread peer=new Thread(()->{try(Socket socket=silent.accept()){accepted.set(socket);socket.setSoTimeout(4000);while(socket.getInputStream().read()!=-1){}eof.set(true);}catch(IOException ignored){}},"silent-test-peer");peer.setDaemon(true);peer.start();
            ClientWindow w=edt(()->{ClientWindow frame=new ClientWindow();windows.add(frame);
                if(resuming){frame.preview("exam");set(frame,"preview",false);set(frame,"endpoint","127.0.0.1:"+silent.getLocalPort());set(frame,"resumeAttemptId","00000000-0000-0000-0000-000000000000");set(frame,"resumeToken","0".repeat(64));set(frame,"reconnecting",true);invoke(frame,"openRecovery");}
                else{frame.configureServer("127.0.0.1",silent.getLocalPort());member(frame,"primary",JButton.class).doClick(0);}return frame;});
            try{
                waitFor("silent peer handshake timer",5000,()->value(w,"handshakeTimer",javax.swing.Timer.class)!=null);
                edt(()->{javax.swing.Timer timer=member(w,"handshakeTimer",javax.swing.Timer.class);check(timer.getInitialDelay()==8000&&!timer.isRepeats(),"Handshake timeout is finite and independent of the exam deadline");timer.setInitialDelay(120);timer.restart();return null;});
                waitFor("silent peer timed out",3000,()->value(w,"handshakeTimer",Object.class)==null&&value(w,"connection",Object.class)==null);
                if(resuming)check(value(w,"reconnecting",Boolean.class)&&screen(w).equals("EXAM")&&value(w,"reconnectTimer",javax.swing.Timer.class)!=null,
                        "A silent resume handshake returns to bounded retry while preserving the exam surface");
                else check(screen(w).equals("CONNECT")&&!value(w,"busy",Boolean.class)&&!value(w,"connected",Boolean.class),
                        "A silent initial handshake releases busy state and permits a connection retry");
                waitFor("silent peer socket closed",2500,eof::get);check(eof.get(),"Handshake timeout closes the test transport instead of leaving a reader behind");
            }finally{edt(()->{w.dispose();return null;});Socket socket=accepted.get();if(socket!=null)socket.close();}
        }
    }
    private static void sameQuestionRecovery()throws Exception{
        try(ExamServer server=new ExamServer(0,true,30,s->{})){
            server.start();try(Relay relay=new Relay(server.port())){
                ClientWindow w=prepare(relay.port());
                JComboBox<?> topics=edt(()->member(w,"topicSelector",JComboBox.class));
                waitFor("topic catalogue",5000,()->edt(()->topics.getItemCount()>1));
                edt(()->{topics.setSelectedIndex(1);return null;});
                check(edt(()->!member(w,"selectedTopic",String.class).isBlank()),"Ready screen selects a server-provided eligible subject");
                click(w,"primary");waitFor("first question + resume credential",5000,()->question(w)!=null&&!value(w,"resumeToken",String.class).isEmpty());
                QuestionEvent first=question(w);Object page=value(w,"examPage",JPanel.class),clock=value(w,"clock",Object.class),card=value(w,"examQuestion",Object.class);
                edt(()->{member(w,"options",JButton[].class)[1].doClick(0);return null;});
                check(value(w,"selectedOption",String.class).equals("B"),"An unanswered option is selected before the notice and network interruption");
                server.broadcast("Thông báo kiểm thử <html> & tiếng Việt\nThời gian vẫn tiếp tục.");
                waitFor("passive push notice",5000,()->edt(()->member(w,"noticeText",JLabel.class).getText().contains("Thông báo kiểm thử")));
                check(edt(()->Boolean.TRUE.equals(member(w,"noticeText",JLabel.class).getClientProperty("html.disable")))
                        &&value(w,"examPage",Object.class)==page&&value(w,"clock",Object.class)==clock
                        &&value(w,"selectedOption",String.class).equals("B"),"A TCP notice renders literal text without resetting page, clock or selected option");
                ClientConnection before=value(w,"connection",ClientConnection.class);relay.drop();
                waitFor("automatic same-question resume",12000,()->value(w,"connection",Object.class)!=before
                        &&!value(w,"reconnecting",Boolean.class)&&value(w,"connected",Boolean.class)
                        &&question(w)!=null&&question(w).attemptId().equals(first.attemptId()));
                check(question(w).number()==1&&value(w,"examPage",Object.class)==page&&value(w,"examQuestion",Object.class)==card
                        &&value(w,"clock",Object.class)==clock&&value(w,"selectedOption",String.class).equals("B"),
                        "Reconnect retains the same attempt, question, native surfaces and unsubmitted selection");
                check(value(w,"initialRemainingMillis",Long.class)<30000&&question(w).deadlineEpochMillis()==first.deadlineEpochMillis(),
                        "Reconnect keeps the original server deadline and does not grant another 30 seconds");
                edt(()->{member(w,"options",JButton[].class)[2].doClick(0);return null;});
                check(value(w,"selectedOption",String.class).equals("C"),"Retained option listeners still work after resuming the same question");
                click(w,"primary");waitFor("answer after resume",5000,()->question(w)!=null&&question(w).number()==2);
                check(question(w).attemptId().equals(first.attemptId()),"Submitting after recovery advances the original attempt exactly once");
                for(int i=0;i<25;i++){
                    final int n=i;edt(()->{invoke(w,"receive",Message.class,Message.of("CMD_NOTICE",0,"bounded-"+n,""+System.currentTimeMillis(),"Thông báo "+n));return null;});
                }
                check(edt(()->member(w,"notices",Map.class).size()==20),"Client notice history is bounded to 20 entries");
                nativeEvidence(w);
                edt(()->{w.dispose();return null;});
                waitFor("disposed client cleanup",5000,()->server.activeCount()==0&&server.connectedCount()==0);
                check(edt(()->member(w,"heartbeatTimer",javax.swing.Timer.class)==null&&member(w,"reconnectTimer",javax.swing.Timer.class)==null),
                        "Closing a client abandons its attached attempt and stops reconnect/heartbeat timers");
            }
        }
    }
    private static void offlineDeadlines()throws Exception{
        try(ExamServer server=new ExamServer(0,true,2,s->{})){
            server.start();try(Relay relay=new Relay(server.port())){
                ClientWindow w=prepare(relay.port());click(w,"primary");
                waitFor("short deadline first question",5000,()->question(w)!=null);
                String attempt=question(w).attemptId();relay.allow=false;relay.drop();
                waitFor("reconnect mode",5000,()->value(w,"reconnecting",Boolean.class));
                Thread.sleep(2600);relay.allow=true;
                waitFor("deadline advanced offline",12000,()->!value(w,"reconnecting",Boolean.class)&&question(w)!=null&&question(w).number()>1);
                check(question(w).attemptId().equals(attempt),"Offline deadline recovery does not start a replacement attempt");
                check(edt(()->member(w,"resumeToken",String.class).length()==64),"Resume credential remains in client memory for further interruptions");
                check(question(w).durationSeconds()==2&&value(w,"initialRemainingMillis",Long.class)<=2000,
                        "Test-only two-second server deadlines keep advancing while the client is unreachable");
                edt(()->{w.dispose();return null;});
            }
        }
    }
    private static ClientWindow prepare(int port)throws Exception{
        ClientWindow w=edt(()->{ClientWindow frame=new ClientWindow();windows.add(frame);frame.configureServer("127.0.0.1",port);return frame;});
        click(w,"primary");waitFor("database",5000,()->screen(w).equals("DATABASE"));click(w,"primary");
        waitFor("student",5000,()->screen(w).equals("STUDENT"));
        edt(()->{member(w,"studentName",JTextField.class).setText("Thí sinh phục hồi");member(w,"studentId",JTextField.class).setText("RESUME01");member(w,"studentPhone",JTextField.class).setText("0901234567");return null;});
        click(w,"primary");waitFor("ready",5000,()->edt(()->member(w,"primary",JButton.class).getText().startsWith("Bắt đầu")));return w;
    }
    private static void nativeEvidence(ClientWindow w)throws Exception{
        if(GraphicsEnvironment.isHeadless())return;
        Path dir=Path.of(".build","upgrade-client-evidence");Files.createDirectories(dir);Robot robot=new Robot();
        for(boolean dark:List.of(false,true)){
            edt(()->{Rectangle usable=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();w.setSize(Math.min(1320,usable.width),Math.min(820,usable.height));w.setLocation(usable.x,usable.y);w.setVisible(true);w.toFront();w.finishAnimations();
                if(Theme.isDark()!=dark)ThemeReveal.toggle(w,(JComponent)find(w,"theme-toggle"));w.repaint();return null;});
            robot.waitForIdle();Thread.sleep(140);
            Rectangle bounds=edt(()->w.getBounds());BufferedImage shot=robot.createScreenCapture(bounds);
            ImageIO.write(shot,"png",dir.resolve(dark?"client-notice-dark.png":"client-notice-light.png").toFile());
        }
        edt(()->{Theme.setDark(false);return null;});
    }
    private static Component find(Component c,String name){if(name.equals(c.getName()))return c;if(c instanceof Container p)for(Component child:p.getComponents()){Component found=find(child,name);if(found!=null)return found;}return null;}
    private static QuestionEvent question(ClientWindow w)throws Exception{return value(w,"currentQuestion",QuestionEvent.class);}
    private static String screen(ClientWindow w)throws Exception{return value(w,"screen",Object.class).toString();}
    private static void click(ClientWindow w,String field)throws Exception{edt(()->{member(w,field,JButton.class).doClick(0);return null;});}
    private static <T>T value(Object o,String n,Class<T> t)throws Exception{return edt(()->member(o,n,t));}
    private static <T>T member(Object o,String n,Class<T> t)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return t.cast(f.get(o));}
    private static void invoke(Object o,String n,Class<?> type,Object a)throws Exception{Method m=o.getClass().getDeclaredMethod(n,type);m.setAccessible(true);m.invoke(o,a);}
    private static void invoke(Object o,String n)throws Exception{Method m=o.getClass().getDeclaredMethod(n);m.setAccessible(true);m.invoke(o);}
    private static void set(Object o,String n,Object v)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);f.set(o,v);}
    private static <T>T edt(Callable<T> c)throws Exception{if(SwingUtilities.isEventDispatchThread())return c.call();AtomicReference<T> v=new AtomicReference<>();AtomicReference<Throwable> e=new AtomicReference<>();SwingUtilities.invokeAndWait(()->{try{v.set(c.call());}catch(Throwable x){e.set(x);}});if(e.get()!=null)throw new Exception(e.get());return v.get();}
    private static void waitFor(String label,long millis,Callable<Boolean> condition)throws Exception{long end=System.nanoTime()+millis*1000000;while(System.nanoTime()<end){if(condition.call())return;Thread.sleep(15);}throw new AssertionError("Timed out: "+label);}
    private static void check(boolean b,String label){if(!b)throw new AssertionError(label);System.out.println("PASS "+(++passed)+": "+label);}
    private static final class Relay implements AutoCloseable{
        final ServerSocket listener;final int target;final Set<Socket> sockets=ConcurrentHashMap.newKeySet();volatile boolean open=true,allow=true;
        Relay(int target)throws IOException{this.target=target;listener=new ServerSocket(0,10,InetAddress.getLoopbackAddress());Thread t=new Thread(this::accept,"test-relay");t.setDaemon(true);t.start();}
        int port(){return listener.getLocalPort();}
        void accept(){while(open)try{Socket a=listener.accept();if(!allow){a.close();continue;}Socket b=new Socket(InetAddress.getLoopbackAddress(),target);sockets.add(a);sockets.add(b);pump(a,b);pump(b,a);}catch(IOException e){if(open)throw new UncheckedIOException(e);}}
        void pump(Socket a,Socket b){Thread t=new Thread(()->{try{a.getInputStream().transferTo(b.getOutputStream());}catch(IOException ignored){}finally{close(a);close(b);}},"test-relay-pump");t.setDaemon(true);t.start();}
        void close(Socket s){sockets.remove(s);try{s.close();}catch(IOException ignored){}}
        void drop(){for(Socket s:List.copyOf(sockets))close(s);}
        public void close(){open=false;try{listener.close();}catch(IOException ignored){}drop();}
    }
}
