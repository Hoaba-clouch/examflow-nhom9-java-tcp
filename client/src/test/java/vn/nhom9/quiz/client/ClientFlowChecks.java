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
        responsiveUiChecks();
        try {
            int unused;
            try(ServerSocket socket=new ServerSocket(0)){unused=socket.getLocalPort();}
            JTextField initialHost=edt(()->field("hostField",JTextField.class));
            connect(unused);
            waitFor("connection refusal",5000,()->!bool("busy")&&text("status").contains("Chưa kết nối"));
            check(!bool("connected"),"A refused connection stays retryable");
            check(edt(()->field("hostField",JTextField.class)==initialHost),"A refused connection on CONNECT updates status in-place without rebuilding the form");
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
                edt(()->{findButton(window.getContentPane(),"Sửa thông tin").doClick(0);return null;});
                waitFor("back to student form from ready",1000,()->text("primary").startsWith("Lưu thông tin"));
                click("primary");waitFor("back to ready after edit",5000,()->text("primary").startsWith("Bắt đầu"));
                click("primary");waitFor("first question",5000,()->questionNumber()==1);
                check(edt(()->field("questionTimer",Timer.class).isRunning()),"The visible countdown timer remains running after screen change");
                check(edt(()->field("options",JButton[].class)[0].getAccessibleContext().getAccessibleName().startsWith("A. ")),"Answer accessibility names include their visible letter");
                check(edt(()->{
                    JPanel page=field("examPage",JPanel.class);
                    Action selectB=page.getActionMap().get("exam.select.1");
                    if(selectB==null)return false;
                    selectB.actionPerformed(new java.awt.event.ActionEvent(page,java.awt.event.ActionEvent.ACTION_PERFORMED,"B"));
                    return "B".equals(field("selectedOption",String.class))&&field("primary",JButton.class).isEnabled();
                }),"Exam keyboard shortcut selects option B and enables submit");
                check(edt(()->{
                    JPanel dots=field("examDots",JPanel.class);
                    if(dots.getComponentCount()==0)return false;
                    Component first=((Container)dots.getComponent(0)).getComponent(0);
                    return first.getForeground().getRGB()==Theme.ACCENT_INK.getRGB();
                }),"Active question dot uses high-contrast ACCENT_INK foreground");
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
                // This test injects only the Client's terminal error frame. Mirror the
                // real Server error path's abort first; a plain TCP close must retain
                // a healthy resumable DEMO attempt and keep its student ID reserved.
                edt(()->{field("connection",ClientConnection.class).send("CMD_ABANDON");return null;});
                waitFor("synthetic database failure server cleanup",3000,()->server.activeCount()==0);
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
                edt(()->{
                    QuestionEvent q1=field("currentQuestion",QuestionEvent.class);
                    var submitField=ClientWindow.class.getDeclaredField("submitQuestion");submitField.setAccessible(true);submitField.setInt(window,q1.question().id());
                    var pendingNumField=ClientWindow.class.getDeclaredField("pendingQuestionNumber");pendingNumField.setAccessible(true);pendingNumField.setInt(window,1);
                    var pendingOptField=ClientWindow.class.getDeclaredField("pendingOption");pendingOptField.setAccessible(true);pendingOptField.set(window,"A");
                    @SuppressWarnings("unchecked") var pendingMap=(java.util.Map<Long,String>)field("pending",java.util.Map.class);
                    pendingMap.put(99999L,"SUBMIT:"+q1.question().id());
                    var receive=ClientWindow.class.getDeclaredMethod("receive",Message.class);receive.setAccessible(true);
                    receive.invoke(window,Message.of("CMD_ANSWER_ACK",99999L,"false","Rejected"));
                    java.util.BitSet ans=field("answered",java.util.BitSet.class);
                    java.util.BitSet skp=field("skipped",java.util.BitSet.class);
                    check(!ans.get(1)&&!skp.get(1)&&submitField.getInt(window)==-1,"Rejected answer ACK leaves answered/skipped BitSets clear");
                    return null;
                });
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
                var detailMethod=ServerWindow.class.getDeclaredMethod("formatResultDetail",ExamResult.class);detailMethod.setAccessible(true);
                ExamResult detailSample=new ExamResult("attempt-1",new Student("SV,01","Nguyễn \"An\"","0901234567"),1,0,0,10,1.0,jan,feb,"DEMO",List.of(new vn.nhom9.quiz.common.Models.Review(1,"Câu 1?","A","A",true,false)));
                String detailText=(String)detailMethod.invoke(null,detailSample);
                check(detailText.contains("Câu 01 [Đúng]: Câu 1?")&&detailText.contains("Đã chọn: A | Đáp án đúng: A"),"Server result detail formatter formats question breakdown");
                var csvMethod=ServerWindow.class.getDeclaredMethod("formatResultsCsv",List.class);csvMethod.setAccessible(true);
                String csvText=(String)csvMethod.invoke(null,List.of(detailSample));
                check(csvText.contains("\"SV,01\",\"Nguyễn \"\"An\"\"\""),"Server CSV export escapes commas and quotes properly");
                JTextField search=member(running,"searchField",JTextField.class);
                check(search.getPreferredSize().height>=40&&search.getInsets().top+search.getInsets().bottom<=16,"Server search field has enough inner height for Vietnamese glyphs");
                search.setText("nonexistent-filter");
                check(table.getRowCount()==0,"Result table filter hides non-matching rows");
                search.setText("");
                check(table.getRowCount()==2,"Clearing result table filter restores all rows");
                running.dispose();return null;
            });
            waitFor("disposed live Server listener",5000,()->!live.isRunning()&&canBind(livePort));
            check(!live.isRunning(),"Programmatic Server-window disposal closes its running Server asynchronously");
        }finally{edt(()->{running.dispose();return null;});}
    }
    private static void responsiveUiChecks()throws Exception{
        Dimension initial=edt(window::getSize);
        Rectangle bounds=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        check(initial.width<=bounds.width-24&&initial.height<=bounds.height-24&&initial.width>=Math.min(1040,bounds.width-24),
                "Client initial window fits the available logical display area without double-scaling");
        Dimension serverInitial=edt(()->{ServerWindow server=new ServerWindow(5000,true,30);Dimension size=server.getSize();server.dispose();return size;});
        check(serverInitial.width<=bounds.width-24&&serverInitial.height<=bounds.height-24&&serverInitial.width>=Math.min(1040,bounds.width-24),
                "Server initial window fits the available logical display area without double-scaling");
        check(edt(()->{
            ServerWindow server=new ServerWindow(5000,true,30);server.setSize(760,500);server.getContentPane().setSize(server.getSize());layout(server.getContentPane());
            JButton replay=findButtonOrNull(server.getContentPane(),"Xem hiệu ứng");boolean compact=replay!=null&&!replay.isVisible();
            server.setSize(1200,800);server.getContentPane().setSize(server.getSize());layout(server.getContentPane());boolean wide=replay!=null&&replay.isVisible();server.dispose();return compact&&wide;
        }),"Server hides the optional replay control only when its narrow toolbar cannot fit");
        check(edt(()->{
            Class<?> type=java.util.Arrays.stream(ClientWindow.class.getDeclaredClasses()).filter(c->c.getSimpleName().equals("ColumnsLayout")).findFirst().orElseThrow();
            var constructor=type.getDeclaredConstructor(double.class);constructor.setAccessible(true);
            JPanel columns=new JPanel((java.awt.LayoutManager)constructor.newInstance(0.58));
            JPanel left=new JPanel(),right=new JPanel();left.setPreferredSize(new Dimension(420,180));right.setPreferredSize(new Dimension(300,150));columns.add(left);columns.add(right);
            columns.setSize(760,420);columns.doLayout();Rectangle a=left.getBounds(),b=right.getBounds();
            return a.x==0&&b.x==0&&b.y>=a.y+a.height&&b.x+b.width<=columns.getWidth();
        }),"Client content columns stack inside a narrow viewport without horizontal overflow");
        check(edt(()->{
            var method=ClientWindow.class.getDeclaredMethod("message",String.class,boolean.class);method.setAccessible(true);
            String longError="Không thể kết nối cơ sở dữ liệu. Kiểm tra địa chỉ, cổng, quyền truy cập và cấu hình SQL. ".repeat(8);
            JLabel status=(JLabel)method.invoke(null,longError,true);JPanel parent=new JPanel();parent.setLayout(new BoxLayout(parent,BoxLayout.Y_AXIS));parent.setSize(260,260);parent.add(status);parent.doLayout();
            return status.getPreferredSize().height>46&&status.getHeight()>=status.getPreferredSize().height;
        }),"Long wrapped Client errors expand beyond one line instead of clipping at a fixed height");
        check(edt(()->{
            Class<?> type=java.util.Arrays.stream(ServerWindow.class.getDeclaredClasses()).filter(c->c.getSimpleName().equals("ResponsiveControlLayout")).findFirst().orElseThrow();
            var constructor=type.getDeclaredConstructor();constructor.setAccessible(true);JPanel controls=new JPanel((java.awt.LayoutManager)constructor.newInstance());
            for(int width:new int[]{180,205,130,125}){JPanel child=new JPanel();child.setPreferredSize(new Dimension(width,73));controls.add(child);}
            controls.setSize(520,170);controls.doLayout();Rectangle a=controls.getComponent(0).getBounds(),b=controls.getComponent(1).getBounds(),c=controls.getComponent(2).getBounds(),d=controls.getComponent(3).getBounds();
            return a.y==b.y&&c.y==d.y&&c.y>a.y&&d.x+d.width<=controls.getWidth()&&d.y+d.height<=controls.getHeight();
        }),"Server controls wrap into two rows and remain inside a narrow window");
        check(edt(()->{
            Class<?> type=java.util.Arrays.stream(ServerWindow.class.getDeclaredClasses()).filter(c->c.getSimpleName().equals("AdaptiveStatsLayout")).findFirst().orElseThrow();
            var constructor=type.getDeclaredConstructor();constructor.setAccessible(true);JPanel stats=new JPanel((java.awt.LayoutManager)constructor.newInstance());
            for(int i=0;i<3;i++){JPanel child=new JPanel();child.setPreferredSize(new Dimension(220,100));stats.add(child);}
            stats.setSize(560,340);stats.doLayout();Rectangle a=stats.getComponent(0).getBounds(),b=stats.getComponent(1).getBounds(),c=stats.getComponent(2).getBounds();
            return a.x==0&&b.x==0&&c.x==0&&b.y>=a.y+a.height&&c.y>=b.y+b.height&&c.y+c.height<=stats.getHeight();
        }),"Server summary cards stack and remain visible at a small content width");
        check(edt(()->{
            boolean wasDark=Theme.isDark();
            try{
                Theme.setDark(true);
                double pillContrast=contrastRatio(Theme.ACCENT_ON_HERO_PILL,Theme.resolve(new Color(0x39342A)));
                double scoreContrast=contrastRatio(Theme.ACCENT_ON_INK,Theme.INK);
                double dotContrast=contrastRatio(Theme.ACCENT_INK,Theme.ACCENT);
                JCheckBox reduce=field("reducedMotionBox",JCheckBox.class);
                return pillContrast>=4.5&&scoreContrast>=3.5&&dotContrast>=4.5&&reduce.getIcon()!=null&&reduce.getSelectedIcon()!=null;
            }finally{Theme.setDark(wasDark);}
        }),"Dark mode hero pill, result score, active dot contrast and custom checkbox icons meet thresholds");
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
    private static JButton findButton(Container root,String prefix) {
        JButton found=findButtonOrNull(root,prefix);
        if(found==null)throw new AssertionError("Missing button starting with: "+prefix);
        return found;
    }
    private static JButton findButtonOrNull(Container root,String prefix) {
        for(Component child:root.getComponents()) {
            if(child instanceof JButton b&&b.getText()!=null&&b.getText().startsWith(prefix))return b;
            if(child instanceof Container c){JButton nested=findButtonOrNull(c,prefix);if(nested!=null)return nested;}
        }
        return null;
    }
    private static double contrastRatio(Color a,Color b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    private static double luminance(Color c){return .2126*linear(c.getRed())+.7152*linear(c.getGreen())+.0722*linear(c.getBlue());}
    private static double linear(int v){double c=v/255d;return c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);}
    private static void layout(Container component){component.invalidate();component.doLayout();for(Component child:component.getComponents())if(child instanceof Container c)layout(c);}
}
