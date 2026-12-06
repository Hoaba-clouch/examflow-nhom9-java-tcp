package vn.nhom9.quiz.client;

import vn.nhom9.quiz.server.ExamServer;
import vn.nhom9.quiz.server.ServerWindow;
import vn.nhom9.quiz.common.Message;
import vn.nhom9.quiz.common.Models.ExamResult;
import vn.nhom9.quiz.common.Models.QuestionEvent;
import vn.nhom9.quiz.common.Models.Student;
import vn.nhom9.quiz.ui.Theme;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.net.ServerSocket;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Real Swing button actions over real TCP; DEMO deliberately does not claim SQL persistence. */
public final class ClientFlowChecks {
    private static ClientWindow window;
    private static int passed;

    public static void main(String[] args) throws Exception {
        Theme.reducedMotion=true;
        edt(()->{Theme.install();window=new ClientWindow();return null;});
        try {
            int unused;
            try(ServerSocket socket=new ServerSocket(0)){unused=socket.getLocalPort();}
            connect(unused);
            waitFor("connection refusal",5000,()->!bool("busy")&&text("status").contains("Chưa kết nối"));
            check(!bool("connected"),"A refused connection stays retryable");
            try(ExamServer server=new ExamServer(0,true,2,line->{})) {
                server.start();connect(server.port());
                waitFor("database screen",5000,()->screen("DATABASE"));
                check("DEMO".equals(value("storageMode")),"Handshake shows explicit DEMO storage");
                click("primary");waitFor("student screen",5000,()->screen("STUDENT"));
                edt(()->{field("studentName",JTextField.class).setText("X");field("studentId",JTextField.class).setText("SVUI01");field("studentPhone",JTextField.class).setText("0901234567");return null;});
                click("primary");
                check(text("status").contains("120"),"Student validation runs before network submission");
                edt(()->{field("studentName",JTextField.class).setText("Thí sinh kiểm thử giao diện");field("studentId",JTextField.class).setText("svui01");field("studentPhone",JTextField.class).setText("1234567");return null;});
                click("primary");waitFor("ready screen",5000,()->text("primary").startsWith("Bắt đầu"));
                check(((Student)value("student")).id().equals("SVUI01"),"Ready state uses the canonical student ID acknowledged by the Server");
                click("primary");waitFor("first question",5000,()->questionNumber()==1);
                check(edt(()->field("questionTimer",Timer.class).isRunning()),"The visible countdown timer remains running after screen change");
                check(edt(()->field("options",JButton[].class)[0].getAccessibleContext().getAccessibleName().startsWith("A. ")),"Answer accessibility names include their visible letter");
                waitFor("automatic timeout",5000,()->questionNumber()==2);
                check(questionNumber()==2,"Server timeout advances the actual Client without a click");
                for(int number=2;number<=10;number++) {
                    final int expected=number;
                    waitFor("question "+expected,5000,()->questionNumber()==expected);
                    edt(()->{JButton[] choices=field("options",JButton[].class);choices[0].doClick(0);field("primary",JButton.class).doClick(0);return null;});
                }
                waitFor("result screen",5000,()->screen("RESULT"));
                ExamResult result=(ExamResult)value("lastResult");
                check(result.total()==10&&result.reviews().size()==10&&result.skipped()>=1,
                        "Ten-question live TCP result includes the timed-out question");
                check(result.correct()+result.incorrect()+result.skipped()==10,
                        "Result counters agree with the server total");
                edt(()->{capture(Paths.get(".build/screenshots/client-live-demo-result.png"));return null;});
                click("primary");waitFor("retake ready",1000,()->text("primary").startsWith("Bắt đầu"));
                check(screen("STUDENT"),"Retake returns to ready state without reconnecting");
                click("primary");waitFor("retake first question",5000,()->questionNumber()==1);
                check(server.activeCount()==1,"Retake creates one active server attempt");
                Timer activeTimer=edt(()->field("questionTimer",Timer.class));
                edt(()->{var receive=ClientWindow.class.getDeclaredMethod("receive",Message.class);receive.setAccessible(true);receive.invoke(window,Message.of("ERROR",0,"DATABASE_ERROR","Không thể ghi câu trả lời."));return null;});
                check(screen("CONNECT")&&!bool("connected")&&value("connection")==null,
                        "A database error during an active exam closes TCP and returns to connection retry");
                check(!edt(activeTimer::isRunning)&&value("questionTimer")==null&&questionNumber()==0,
                        "An interrupted exam stops its countdown instead of waiting forever for another question");
                check(text("status").contains("Lượt thi bị gián đoạn")&&text("status").contains("CSDL"),
                        "Database failure explains recovery without claiming an exam result was saved");
                connect(server.port());waitFor("database after interruption",5000,()->screen("DATABASE"));
                click("primary");waitFor("student after interruption",5000,()->screen("STUDENT"));
                click("primary");waitFor("ready after interruption",5000,()->text("primary").startsWith("Bắt đầu"));
                click("primary");waitFor("fresh attempt after interruption",5000,()->questionNumber()==1);
                // Close only the test-owned Server, exercising actual lost-connection callbacks.
                server.close();waitFor("disconnect recovery callback",5000,()->bool("reconnecting")&&!bool("connected"));
                check(screen("EXAM")&&questionNumber()==1&&((String)value("resumeToken")).length()==64,
                        "A stopped Server preserves the current exam while the opt-in Client retries its connection");
                check(edt(()->!field("primary",JButton.class).isEnabled()&&!field("skip",JButton.class).isEnabled()),
                        "Recovery never allows answer submission through a disconnected transport");
                edt(()->{var receive=ClientWindow.class.getDeclaredMethod("receive",Message.class);receive.setAccessible(true);receive.invoke(window,Message.of("ERROR",0,"SESSION_ERROR","Lượt thi không thể tiếp tục."));return null;});
                check(screen("CONNECT")&&!bool("reconnecting")&&((String)value("resumeToken")).isEmpty()&&value("questionTimer")==null,
                        "A simulated terminal session error clears the recovery credential and stops the exam timer");
            }
            try(ExamServer sqlServer=new ExamServer(0,false,30,line->{})) {
                sqlServer.start();connect(sqlServer.port());waitFor("SQL configuration",5000,()->screen("DATABASE"));
                edt(()->{field("windowsAuth",JCheckBox.class).doClick(0);return null;});
                check(edt(()->!field("sqlUser",JTextField.class).isEnabled()&&!field("sqlPassword",JPasswordField.class).isEnabled()),
                        "Windows authentication disables SQL credentials");
                check(text("status").contains("Java Server"),"Windows authentication explains whose account is used");
            }
            serverWindowChecks();
            System.out.println("CLIENT FLOW CHECKS PASSED: "+passed+" (Swing + real TCP DEMO; SQL persistence not covered here)");
        } finally {edt(()->{window.dispose();return null;});}
    }
    private static void serverWindowChecks()throws Exception{
        int selectedPort;try(ServerSocket socket=new ServerSocket(0)){selectedPort=socket.getLocalPort();}
        ServerWindow starting=edt(()->{ServerWindow w=new ServerWindow(selectedPort,true,30);w.startServer();w.dispose();return w;});
        try{
            waitFor("disposed Server start to complete",5000,()->edt(()->!member(starting,"busy",Boolean.class)));
            waitFor("disposed startup listener to close",5000,()->canBind(selectedPort));
            check(edt(()->!member(starting,"refresher",Timer.class).isRunning()),"Disposing during Server startup stops monitoring and releases its TCP listener");
        }finally{edt(()->{starting.dispose();return null;});}
        int livePort;try(ServerSocket socket=new ServerSocket(0)){livePort=socket.getLocalPort();}
        ServerWindow running=edt(()->new ServerWindow(livePort,true,30));
        try{
            edt(()->{running.startServer();return null;});
            waitFor("lifecycle Server start",5000,()->edt(()->{ExamServer s=member(running,"server",ExamServer.class);return s!=null&&s.isRunning();}));
            ExamServer live=edt(()->member(running,"server",ExamServer.class));
            edt(()->{
                var update=ServerWindow.class.getDeclaredMethod("updateResults",List.class);update.setAccessible(true);
                Student student=new Student("SORT","<html>Literal Name","1234567");
                long jan=Instant.parse("2026-01-31T10:00:00Z").toEpochMilli(),feb=Instant.parse("2026-02-01T10:00:00Z").toEpochMilli();
                update.invoke(running,List.of(new ExamResult("one",student,2,8,0,10,2.0,jan,jan,"DEMO",List.of()),new ExamResult("two",student,10,0,0,10,10.0,feb,feb,"DEMO",List.of())));
                JTable table=member(running,"resultTable",JTable.class);member(running,"refresher",Timer.class).stop();
                table.getRowSorter().toggleSortOrder(5);
                check(((Number)table.getValueAt(0,5)).doubleValue()==2.0,"Result scores sort numerically, including 10.0");
                table.getRowSorter().toggleSortOrder(6);
                check(table.getValueAt(0,6).equals(Instant.ofEpochMilli(jan)),"Completion times sort chronologically across month boundaries");
                JLabel rendered=(JLabel)table.prepareRenderer(table.getCellRenderer(0,1),0,1);
                check(Boolean.TRUE.equals(rendered.getClientProperty("html.disable")),"Student names in monitoring tables render as literal text");
                JLabel score=(JLabel)table.prepareRenderer(table.getCellRenderer(0,5),0,5);
                check(score.getText().equals("2.0"),"Typed scores retain one-decimal display formatting");
                running.dispose();return null;
            });
            waitFor("disposed live Server listener",5000,()->!live.isRunning()&&canBind(livePort));
            check(!live.isRunning(),"Programmatic Server-window disposal closes its running Server asynchronously");
        }finally{edt(()->{running.dispose();return null;});}
    }
    private static boolean canBind(int port){try(ServerSocket socket=new ServerSocket()){socket.setReuseAddress(true);socket.bind(new InetSocketAddress(port));return true;}catch(java.io.IOException busy){return false;}}
    private static <T>T member(Object object,String name,Class<T> type)throws Exception{Field field=object.getClass().getDeclaredField(name);field.setAccessible(true);return type.cast(field.get(object));}
    private static void connect(int port)throws Exception {
        edt(()->{field("hostField",JTextField.class).setText("localhost");field("portField",JTextField.class).setText(""+port);field("primary",JButton.class).doClick(0);return null;});
    }
    private static void click(String name)throws Exception {edt(()->{field(name,JButton.class).doClick(0);return null;});}
    private static int questionNumber()throws Exception {return edt(()->{QuestionEvent question=field("currentQuestion",QuestionEvent.class);return question==null?0:question.number();});}
    private static String text(String name)throws Exception {return edt(()->{Object c=field(name,Object.class);return c instanceof JLabel l?l.getText():c instanceof JButton b?b.getText():"";});}
    private static boolean bool(String name)throws Exception{return (Boolean)value(name);}
    private static Object value(String name)throws Exception{return edt(()->field(name,Object.class));}
    private static boolean screen(String name)throws Exception {return edt(()->field("screen",Object.class).toString().equals(name));}
    private static <T>T field(String name,Class<T> type)throws Exception {Field field=ClientWindow.class.getDeclaredField(name);field.setAccessible(true);return type.cast(field.get(window));}
    private static <T>T edt(Callable<T> action)throws Exception {
        if(SwingUtilities.isEventDispatchThread())return action.call();
        AtomicReference<T> value=new AtomicReference<>();AtomicReference<Exception> error=new AtomicReference<>();
        SwingUtilities.invokeAndWait(()->{try{value.set(action.call());}catch(Exception e){error.set(e);}});
        if(error.get()!=null)throw error.get();return value.get();
    }
    private static void waitFor(String label,long millis,Callable<Boolean> condition)throws Exception {
        long end=System.nanoTime()+millis*1_000_000;
        while(System.nanoTime()<end){if(condition.call())return;Thread.sleep(20);}
        throw new AssertionError("Timed out waiting for "+label+"; screen="+value("screen")+"; status="+text("status"));
    }
    private static void check(boolean value,String label){if(!value)throw new AssertionError(label);System.out.println("PASS "+(++passed)+": "+label);}
    private static void capture(Path path)throws Exception {
        window.finishAnimations();window.getContentPane().setSize(window.getSize());
        for(int i=0;i<4;i++)layout(window.getContentPane());
        BufferedImage image=new BufferedImage(window.getWidth(),window.getHeight(),BufferedImage.TYPE_INT_RGB);
        Graphics2D g=image.createGraphics();window.getContentPane().printAll(g);g.dispose();Files.createDirectories(path.getParent());ImageIO.write(image,"png",path.toFile());
    }
    private static void layout(Container component){component.invalidate();component.doLayout();for(Component child:component.getComponents())if(child instanceof Container c)layout(c);}
}
