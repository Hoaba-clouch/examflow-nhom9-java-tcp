package vn.nhom9.quiz.client;

import vn.nhom9.quiz.common.Message;
import vn.nhom9.quiz.common.Wire;
import vn.nhom9.quiz.common.Models.*;
import vn.nhom9.quiz.ui.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.*;
import java.util.List;

/** Native Swing Client. Only the application Server communicates with SQL Server. */
public final class ClientWindow extends JFrame {
    private static final int EXAM_COLUMNS_MIN_WIDTH=640;
    private enum Screen { CONNECT, DATABASE, STUDENT, EXAM, RESULT }
    private Screen screen=Screen.CONNECT;
    private final MotionPanel content=new MotionPanel(){
        @Override public boolean getScrollableTracksViewportHeight(){
            // A stacked exam needs an outer scrollbar so its clock/progress remain reachable.
            return (screen==Screen.EXAM&&getWidth()>=EXAM_COLUMNS_MIN_WIDTH)||super.getScrollableTracksViewportHeight();
        }
    };
    private final JLabel connectionBadge=Theme.label("Chưa kết nối",12,Theme.MUTED,true);
    private final JLabel sidebarStatus=Theme.label("Sẵn sàng kết nối",12,Theme.MUTED,false);
    private final JLabel sectionLabel=Theme.label("KHÔNG GIAN THI  /  TỔNG QUAN",11,Theme.MUTED,true);
    private final JLabel[] steps=new JLabel[5];
    private final NavRail navigation=new NavRail();
    private final Map<Long,String> pending=new HashMap<>();
    private ClientConnection connection;
    private String storageMode="",endpoint="";
    private String lastSqlHost="localhost",lastSqlPort="1433",lastSqlDb="QuizTcpNhom9",lastSqlUser="";
    private boolean lastWindowsAuth=false,lastTrustCertificate=true;
    private boolean connected,busy,preview,legacyReviewHandshake;
    private Student student;
    private QuestionEvent currentQuestion;
    private ExamResult lastResult;
    private String selectedOption="",pendingOption="";
    private int submitQuestion=-1,pendingQuestionNumber=-1;
    private long helloSentMillis,serverClockOffsetMillis;
    private JTextField hostField,portField,sqlHost,sqlPort,sqlDb,sqlUser,studentId,studentName,studentPhone;
    private JPasswordField sqlPassword;
    private JCheckBox trustCertificate,windowsAuth,reducedMotionBox;
    private ActionButton primary,skip;
    private JLabel status;
    private javax.swing.Timer questionTimer,resultTimer;
    private ClockDial clock;
    private OptionButton[] options;
    private JPanel examPage,examDots;
    private QuestionTransition examQuestion;
    private JScrollPane examQuestionScroll;
    private RoundedPanel examProgressCard;
    private JLabel examProgress;
    private long questionStartedNanos,initialRemainingMillis;
    private final BitSet answered=new BitSet();
    private final BitSet skipped=new BitSet();
    private final JLabel noticeText=Theme.label("Thông báo từ giảng viên sẽ xuất hiện tại đây.",11,Theme.MUTED,false);
    private final ActionButton noticeAction=ActionButton.secondary("Xem");
    private final LinkedHashMap<String,String> notices=new LinkedHashMap<>();
    private SourceComboBox topicSelector;
    private JLabel topicStatus;
    private final LinkedHashMap<String,String> topicChoices=new LinkedHashMap<>();
    private String selectedTopic="",resumeAttemptId="",resumeToken="";
    private boolean reconnecting,awaitingResumeQuestion,resultNeedsConfiguration;
    private int reconnectAttempts;
    private long lastReceivedNanos;
    private javax.swing.Timer reconnectTimer,heartbeatTimer,handshakeTimer;

    public ClientWindow(){
        super("ExamFlow — Thi trắc nghiệm TCP | Nhóm 9 | Marlo 1.4.2");
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        Dimension initial=Theme.initialWindowSize(1320,880);
        setMinimumSize(new Dimension(Math.min(760,initial.width),Math.min(500,initial.height)));
        setSize(initial);setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent e){requestClose();}public void windowOpened(WindowEvent e){SwingUtilities.invokeLater(ClientWindow.this::replayAnimations);}});
        JPanel root=new JPanel(new BorderLayout(20,0));root.setBackground(Theme.BG);root.setBorder(new EmptyBorder(18,18,18,22));
        JScrollPane sidebarScroll=new JScrollPane(MotionPanel.wrap(buildSidebar(),"sidebar"));
        sidebarScroll.setPreferredSize(new Dimension(262,400));sidebarScroll.setBorder(null);sidebarScroll.setOpaque(false);
        sidebarScroll.getViewport().setOpaque(false);sidebarScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sidebarScroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);sidebarScroll.getVerticalScrollBar().setUnitIncrement(20);
        root.add(sidebarScroll,BorderLayout.WEST);
        JPanel main=new JPanel(new BorderLayout(0,16));main.setOpaque(false);
        JPanel top=new JPanel(new BorderLayout(0,7));top.setOpaque(false);
        top.add(MotionPanel.wrap(buildTopbar(),"topbar"),BorderLayout.NORTH);top.add(buildNoticeBar(),BorderLayout.SOUTH);
        main.add(top,BorderLayout.NORTH);
        JScrollPane scroll=new JScrollPane(content);scroll.setOpaque(false);scroll.getViewport().setOpaque(false);scroll.setBorder(null);scroll.getVerticalScrollBar().setUnitIncrement(20);scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        main.add(scroll,BorderLayout.CENTER);root.add(main,BorderLayout.CENTER);setContentPane(root);
        showConnect("");Theme.applyTo(root);
    }

    /** A fixed-height, passive surface: a server push never moves or interrupts the exam. */
    private JComponent buildNoticeBar(){
        RoundedPanel bar=new RoundedPanel(Theme.CARD,13);bar.setName("client-notice-bar");bar.setPreferredSize(new Dimension(400,39));
        bar.setBorder(new EmptyBorder(3,12,3,5));JPanel row=new JPanel(new BorderLayout(10,0));row.setOpaque(false);
        noticeText.setName("client-notice-text");noticeText.putClientProperty("html.disable",Boolean.TRUE);
        row.add(noticeText,BorderLayout.CENTER);noticeAction.setPreferredSize(new Dimension(98,29));noticeAction.setFont(Theme.font(11,Font.BOLD));
        noticeAction.setEnabled(false);noticeAction.addActionListener(e->{if(reconnecting){retryResume();return;}showNotices();});row.add(noticeAction,BorderLayout.EAST);bar.add(row);return bar;
    }

    private void showNotices(){
        if(notices.isEmpty())return;
        MarloModal.information(this,"Thông báo từ giảng viên","20 thông báo gần nhất của kết nối này. Đồng hồ thi vẫn tiếp tục.",String.join("\n\n",notices.values()));
    }

    private void receiveNotice(Message message){
        if(message.fields().size()!=3||message.field(0).isBlank()||message.field(0).length()>80||message.field(2).isBlank()||message.field(2).length()>1000)
            throw new IllegalArgumentException("Invalid notice");
        long at=message.longField(1);String time=java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        if(notices.containsKey(message.field(0)))return;
        notices.put(message.field(0),time+" · "+message.field(2));while(notices.size()>20)notices.remove(notices.keySet().iterator().next());
        String flat=message.field(2).replace('\n',' ').replace('\r',' ');noticeText.setText(time+" · "+flat);noticeText.setToolTipText(flat);noticeText.setForeground(Theme.INFO);
        if(!reconnecting){noticeAction.setText("Xem ("+notices.size()+")");noticeAction.setEnabled(true);}
        noticeText.getAccessibleContext().setAccessibleDescription("Thông báo từ giảng viên: "+flat);
    }

    private JComponent buildSidebar(){
        JPanel sidebar=Theme.column();
        RoundedPanel card=new RoundedPanel(Theme.CARD,28);card.setBorder(new EmptyBorder(14,14,12,14));
        JPanel contents=Theme.column();
        JPanel brand=new JPanel(new BorderLayout(8,0));brand.setAlignmentX(Component.LEFT_ALIGNMENT);brand.setOpaque(false);brand.add(new BrandMark(),BorderLayout.WEST);
        JPanel name=Theme.column();name.add(Theme.label("examflow",21,Theme.INK,true));JLabel tagline=Theme.label("Mỗi câu hỏi, một bước tiến.",10,Theme.MUTED,false);tagline.setFont(Theme.mediumFont(10.5f));name.add(tagline);brand.add(name,BorderLayout.CENTER);brand.setMaximumSize(new Dimension(248,52));contents.add(brand);
        contents.add(Box.createVerticalStrut(18));contents.add(Theme.label("KỲ THI CỦA BẠN",10,Theme.MUTED,true));contents.add(Box.createVerticalStrut(10));
        String[] titles={"Kết nối Server","Cấu hình dữ liệu","Thông tin thí sinh","Phòng thi","Kết quả bài thi"};
        String[] icons={"server","database","user","quiz","result"};
        for(int i=0;i<titles.length;i++){
            steps[i]=navigation.addStep(titles[i],icons[i]);
            steps[i].setToolTipText("Bước "+(i+1)+" · Tiến trình cập nhật theo phiên thi");
        }
        contents.add(navigation);
        contents.add(Box.createVerticalGlue());contents.add(Box.createVerticalStrut(10));
        RoundedPanel course=new RoundedPanel(Theme.WELL,22);course.setBorder(new EmptyBorder(12,14,12,12));JPanel courseText=Theme.column();courseText.add(Theme.label("NHÓM 09 · ĐỀ TÀI 02",10,Theme.MUTED,true));courseText.add(Box.createVerticalStrut(5));courseText.add(Theme.label("Lập trình mạng",15,Theme.INK,true));courseText.add(Box.createVerticalStrut(3));courseText.add(Theme.label("Java Swing / TCP / SQL Server",10,Theme.MUTED,false));course.add(courseText);course.setMaximumSize(new Dimension(Integer.MAX_VALUE,86));contents.add(course);contents.add(Box.createVerticalStrut(10));
        ActionButton help=ActionButton.secondary("Hướng dẫn sử dụng");help.setFont(Theme.font(12,Font.BOLD));help.setAlignmentX(Component.LEFT_ALIGNMENT);help.setMaximumSize(new Dimension(Integer.MAX_VALUE,38));help.setPreferredSize(new Dimension(196,38));help.addActionListener(e->showHelp());contents.add(help);
        card.add(contents);sidebar.add(card);sidebar.add(Box.createVerticalStrut(10));
        RoundedPanel bottom=new RoundedPanel(Theme.CARD,26);bottom.setBorder(new EmptyBorder(12,16,12,16));JPanel state=Theme.column();state.add(Theme.label("TRẠNG THÁI KẾT NỐI",9,Theme.MUTED,true));state.add(Box.createVerticalStrut(5));state.add(sidebarStatus);bottom.add(state);bottom.setMaximumSize(new Dimension(Integer.MAX_VALUE,70));sidebar.add(bottom);
        sidebar.setPreferredSize(new Dimension(250,sidebar.getPreferredSize().height));
        return sidebar;
    }

    private JComponent buildTopbar(){
        JPanel bar=new JPanel(new BorderLayout()){
            @Override public void doLayout(){
                Component actions=((BorderLayout)getLayout()).getLayoutComponent(BorderLayout.EAST);
                if(actions instanceof Container panel&&panel.getComponentCount()>0)panel.getComponent(0).setVisible(getWidth()>=620);
                if(actions!=null)sectionLabel.setVisible(getWidth()>=sectionLabel.getPreferredSize().width+actions.getPreferredSize().width+18);
                super.doLayout();
            }
        };bar.setOpaque(false);bar.setBorder(new EmptyBorder(3,2,4,0));
        bar.add(sectionLabel,BorderLayout.WEST);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,8,0));actions.setOpaque(false);
        ActionButton replay=ActionButton.secondary("Xem hiệu ứng");replay.setName("replay-motion");replay.setFont(Theme.font(11,Font.BOLD));replay.setBorder(new EmptyBorder(7,11,7,11));replay.setPreferredSize(new Dimension(112,34));replay.setToolTipText("Phát lại chuyển động xuất hiện — không đổi dữ liệu bài thi");replay.addActionListener(e->{Theme.reducedMotion=false;reducedMotionBox.setSelected(false);replayAnimations();});actions.add(replay);
        actions.add(ThemeReveal.createToggle(this));
        JCheckBox reduce=Theme.checkbox("Giảm chuyển động",Theme.reducedMotion);reducedMotionBox=reduce;reduce.setFont(Theme.font(11,Font.PLAIN));reduce.setForeground(Theme.MUTED);reduce.addActionListener(e->{Theme.reducedMotion=reduce.isSelected();if(Theme.reducedMotion){finishAnimations();ThemeReveal.finish(this);}});actions.add(reduce);
        RoundedPanel badge=new RoundedPanel(Theme.CARD,30);badge.setBorder(new EmptyBorder(10,14,10,16));connectionBadge.setBorder(new EmptyBorder(0,0,0,4));badge.add(connectionBadge);actions.add(badge);bar.add(actions,BorderLayout.EAST);return bar;
    }

    private void setScreen(Screen next,JComponent page){
        int direction=next.ordinal()>=screen.ordinal()?1:-1;screen=next;stopQuestionTimer();
        if(resultTimer!=null)resultTimer.stop();
        navigation.select(next.ordinal());
        String[] sections={"TỔNG QUAN","KẾT NỐI DỮ LIỆU","HỒ SƠ THÍ SINH","ĐANG LÀM BÀI","KẾT QUẢ"};sectionLabel.setText("KHÔNG GIAN THI  /  "+sections[next.ordinal()]);
        content.transitionTo(page,direction);
        SwingUtilities.invokeLater(()->{JViewport viewport=(JViewport)SwingUtilities.getAncestorOfClass(JViewport.class,content);if(viewport!=null)viewport.setViewPosition(new Point());});
    }

    private JPanel page(String eyebrow,String title,String description){
        JPanel page=new JPanel(new BorderLayout(0,16));page.setOpaque(false);page.setBorder(new EmptyBorder(2,0,8,0));
        JPanel heading=Theme.column();JLabel overline=Theme.label(eyebrow,11,Theme.MUTED,true);overline.putClientProperty("motion.role","row");heading.add(overline);heading.add(Box.createVerticalStrut(6));heading.add(new MotionTitle(title,Theme.semiboldFont(32),Theme.INK));heading.add(Box.createVerticalStrut(6));JLabel subtitle=paragraph(description,14,Theme.MUTED);subtitle.putClientProperty("motion.role","row");heading.add(subtitle);page.add(heading,BorderLayout.NORTH);return page;
    }

    private void showConnect(String error){
        busy=false;currentQuestion=null;pending.clear();
        JPanel page=page("CHÀO MỪNG ĐẾN VỚI EXAMFLOW","Sẵn sàng cho một khởi đầu tốt.","Kết nối phòng thi, chuẩn bị tinh thần và thể hiện kiến thức của bạn.");
        JPanel body=new JPanel(new BorderLayout(0,12));body.setOpaque(false);
        JPanel grid=twoColumns(0.54,0.46);
        RoundedPanel hero=card(Theme.INK,26);hero.setBorder(new EmptyBorder(20,24,18,24));
        JPanel heroContent=Theme.column();heroContent.add(pill("TẬP TRUNG VÀO ĐIỀU QUAN TRỌNG",new Color(0x39342A),Theme.ACCENT_ON_HERO_PILL));heroContent.add(Box.createVerticalStrut(14));heroContent.add(paragraph("Kiến thức của bạn.<br>Khoảnh khắc của bạn.",28,Theme.CARD));heroContent.add(Box.createVerticalStrut(10));heroContent.add(paragraph("Một không gian thi rõ ràng, tập trung.<br>Mỗi câu hỏi là một cơ hội để tiến bộ.",13,new Color(0xBABCBE)));heroContent.add(Box.createVerticalGlue());heroContent.add(new OrbitArt());hero.add(heroContent);addGrid(grid,hero,0,0.54);
        RoundedPanel form=card(Theme.CARD,22);form.setBorder(new EmptyBorder(20,24,18,24));JPanel fields=Theme.column();fields.add(Theme.label("Bắt đầu từ kết nối",21,Theme.INK,true));fields.add(Box.createVerticalStrut(5));fields.add(paragraph("Nhập địa chỉ máy đang chạy Java Server.",12,Theme.MUTED));fields.add(Box.createVerticalStrut(14));
        hostField=Theme.field(endpoint.isEmpty()?"localhost":hostFromEndpoint());portField=Theme.field(endpoint.isEmpty()?"5000":portFromEndpoint());
        fields.add(fieldBlock("Địa chỉ Server",hostField));fields.add(Box.createVerticalStrut(11));fields.add(fieldBlock("Cổng TCP",portField));fields.add(Box.createVerticalStrut(11));
        status=message(error.isEmpty()?"Server cần được bật trước khi kết nối.":error,!error.isEmpty());fields.add(status);fields.add(Box.createVerticalStrut(11));
        primary=ActionButton.primary("Kết nối phòng thi   →");primary.setMaximumSize(new Dimension(Integer.MAX_VALUE,46));primary.addActionListener(e->connect());fields.add(primary);fields.add(Box.createVerticalStrut(9));fields.add(paragraph("Kết nối TCP · Giao thức dữ liệu có kiểu",11,Theme.MUTED));form.add(fields);addGrid(grid,form,1,0.46);body.add(grid,BorderLayout.CENTER);
        JPanel stats=new JPanel(new GridLayout(1,3,14,0));stats.setOpaque(false);stats.add(statCard("10","Câu hỏi mỗi lượt thi","Một mục tiêu rõ ràng",Theme.CARD));stats.add(statCard("30s","Thời gian mỗi câu","Tự động chuyển khi hết giờ",Theme.CARD));stats.add(statCard("TCP","Kết nối Client – Server","Chấm điểm tại máy chủ",Theme.PEACH));body.add(stats,BorderLayout.SOUTH);page.add(body,BorderLayout.CENTER);setScreen(Screen.CONNECT,page);getRootPane().setDefaultButton(primary);
    }

    private void showDatabase(){
        busy=false;
        JPanel page=page("BƯỚC 02 / KẾT NỐI DỮ LIỆU","Chuẩn bị nguồn dữ liệu.","Thông tin cấu hình được gửi tới Java Server để thực hiện kết nối SQL Server.");
        RoundedPanel form=card(Theme.CARD,22);form.setBorder(new EmptyBorder(14,22,14,22));JPanel fields=Theme.column();
        fields.add(Theme.label("Cấu hình SQL Server",20,Theme.INK,true));fields.add(Box.createVerticalStrut(3));
        boolean demo="DEMO".equals(storageMode);fields.add(paragraph(demo?"Server đang ở DEMO — không kết nối SQL và không lưu bền.":"Địa chỉ dưới đây được truy cập từ máy Java Server.",12,demo?Theme.BAD:Theme.MUTED));fields.add(Box.createVerticalStrut(10));
        sqlHost=Theme.compactField(lastSqlHost,null);sqlPort=Theme.compactField(lastSqlPort,null);sqlDb=Theme.compactField(lastSqlDb,null);sqlUser=Theme.compactField(lastSqlUser,null);sqlPassword=new JPasswordField();Theme.decorate(sqlPassword);sqlPassword.setPreferredSize(new Dimension(180,40));sqlPassword.setMaximumSize(new Dimension(Integer.MAX_VALUE,40));
        JPanel hostRow=new JPanel(new GridLayout(1,2,12,0));hostRow.setOpaque(false);hostRow.setMaximumSize(new Dimension(Integer.MAX_VALUE,62));hostRow.add(compactFieldBlock("Máy chủ SQL",sqlHost));hostRow.add(compactFieldBlock("Cổng SQL",sqlPort));fields.add(hostRow);fields.add(Box.createVerticalStrut(6));fields.add(compactFieldBlock("Tên database",sqlDb));fields.add(Box.createVerticalStrut(6));windowsAuth=Theme.checkbox("Đăng nhập Windows (máy chủ hiện tại)",lastWindowsAuth);windowsAuth.setFont(Theme.font(12,Font.PLAIN));windowsAuth.setForeground(Theme.INK);windowsAuth.setAlignmentX(Component.LEFT_ALIGNMENT);windowsAuth.addActionListener(e->{sqlUser.setEnabled(!windowsAuth.isSelected());sqlPassword.setEnabled(!windowsAuth.isSelected());if(windowsAuth.isSelected())setStatus("Dùng tài khoản Windows đang chạy Java Server, không phải máy Client.",false);else setStatus("Nhập username và password SQL Server.",false);});fields.add(windowsAuth);fields.add(Box.createVerticalStrut(5));fields.add(compactFieldBlock("Username",sqlUser));fields.add(Box.createVerticalStrut(6));fields.add(compactFieldBlock("Password",sqlPassword));fields.add(Box.createVerticalStrut(6));
        trustCertificate=Theme.checkbox("Tin chứng chỉ tự ký (môi trường thực hành)",lastTrustCertificate);trustCertificate.setFont(Theme.font(11,Font.PLAIN));trustCertificate.setForeground(Theme.MUTED);trustCertificate.setAlignmentX(Component.LEFT_ALIGNMENT);fields.add(trustCertificate);fields.add(Box.createVerticalStrut(5));
        if(lastWindowsAuth&&!demo){sqlUser.setEnabled(false);sqlPassword.setEnabled(false);}
        if(demo){sqlHost.setEnabled(false);sqlPort.setEnabled(false);sqlDb.setEnabled(false);sqlUser.setEnabled(false);sqlPassword.setEnabled(false);trustCertificate.setEnabled(false);windowsAuth.setEnabled(false);}
        status=message(demo?"Chế độ luyện thử: dùng ngân hàng câu hỏi mẫu trong bộ nhớ.":"Mật khẩu không được hiển thị trong nhật ký.",false);fields.add(status);fields.add(Box.createVerticalStrut(6));
        primary=ActionButton.primary(demo?"Dùng dữ liệu DEMO   →":"Kiểm tra & tiếp tục   →");primary.setMaximumSize(new Dimension(Integer.MAX_VALUE,42));primary.addActionListener(e->configureDatabase());fields.add(primary);form.add(fields);
        JPanel aside=explainer("MỘT KẾT NỐI, ĐÚNG VAI TRÒ","Dữ liệu được xử lý<br>tại máy chủ.",new String[]{"01  Client gửi cấu hình SQL","02  Java Server kiểm tra kết nối","03  Server lấy câu hỏi từ CSDL","04  Từng câu trả lời được ghi nhận"},demo?"DEMO: kết quả chỉ tồn tại khi Server đang chạy.":"Client không truy cập trực tiếp cơ sở dữ liệu.");
        JPanel columns=twoColumns(0.58,0.42);addGrid(columns,form,0,0.58);addGrid(columns,aside,1,0.42);page.add(columns);setScreen(Screen.DATABASE,page);getRootPane().setDefaultButton(primary);
    }

    private void showStudent(){
        busy=false;
        JPanel page=page("BƯỚC 03 / HỒ SƠ THÍ SINH","Rất vui được đồng hành cùng bạn.","Điền thông tin để kết quả bài thi được ghi nhận đúng người.");
        RoundedPanel form=card(Theme.CARD,22);form.setBorder(new EmptyBorder(27,28,28,28));JPanel fields=Theme.column();fields.add(Theme.label("Thông tin của bạn",22,Theme.INK,true));fields.add(Box.createVerticalStrut(22));
        studentName=Theme.field(student==null?"":student.fullName());studentId=Theme.field(student==null?"":student.id());studentPhone=Theme.field(student==null?"":student.phone());
        fields.add(fieldBlock("Họ và tên",studentName));fields.add(Box.createVerticalStrut(17));fields.add(fieldBlock("Mã sinh viên",studentId));fields.add(Box.createVerticalStrut(17));fields.add(fieldBlock("Số điện thoại",studentPhone));fields.add(Box.createVerticalStrut(19));status=message("Kiểm tra lại thông tin trước khi bắt đầu.",false);fields.add(status);fields.add(Box.createVerticalStrut(18));
        primary=ActionButton.primary("Lưu thông tin & tiếp tục   →");primary.setMaximumSize(new Dimension(Integer.MAX_VALUE,48));primary.addActionListener(e->registerStudent());fields.add(primary);form.add(fields);
        JPanel columns=twoColumns(0.58,0.42);addGrid(columns,form,0,0.58);addGrid(columns,explainer("TRƯỚC KHI BẮT ĐẦU","Một chút chuẩn bị.<br>Một bài thi tự tin.",new String[]{"10 câu hỏi, mỗi câu 30 giây","Chọn một phương án A, B, C hoặc D","Xác nhận để chuyển sang câu mới","Không quay lại câu đã chốt"},"Server sẽ chấm điểm và gửi kết quả sau câu cuối."),1,0.42);page.add(columns);setScreen(Screen.STUDENT,page);getRootPane().setDefaultButton(primary);
    }

    private void showReady(){
        busy=false;
        JPanel page=page("HỒ SƠ ĐÃ SẴN SÀNG","Bạn đã sẵn sàng chưa?","Hít thở sâu một chút. Bài thi sẽ bắt đầu khi bạn nhấn nút bên dưới.");
        RoundedPanel hero=card(Theme.CARD,26);hero.setBorder(new EmptyBorder(35,38,35,38));JPanel body=Theme.column();body.add(pill("THÔNG TIN ĐÃ ĐƯỢC SERVER GHI NHẬN",Theme.PEACH,Theme.INK));body.add(Box.createVerticalStrut(24));JLabel candidateName=Theme.label("",30,Theme.INK,true);candidateName.putClientProperty("html.disable",Boolean.TRUE);candidateName.setText(student.fullName());body.add(candidateName);body.add(Box.createVerticalStrut(8));body.add(Theme.label(student.id()+"  ·  "+student.phone(),14,Theme.MUTED,false));body.add(Box.createVerticalStrut(30));
        JPanel stats=new JPanel(new GridLayout(1,3,16,0));stats.setOpaque(false);stats.add(statCard("10","Câu hỏi","Không trùng lặp",Theme.WELL));stats.add(statCard("30s","Mỗi câu","Server kiểm soát thời hạn",Theme.WELL));stats.add(statCard("10","Điểm tối đa","Mỗi câu đúng: 1 điểm",Theme.PEACH));body.add(stats);body.add(Box.createVerticalStrut(22));addTopicSelection(body);body.add(Box.createVerticalStrut(18));status=message("DEMO".equals(storageMode)?"Bạn đang luyện thử. Kết quả DEMO không được lưu vào SQL Server.":"Kết quả được ghi nhận trong cơ sở dữ liệu trên Server.",false);body.add(status);body.add(Box.createVerticalStrut(18));
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT,0,0));actions.setOpaque(false);actions.setAlignmentX(Component.LEFT_ALIGNMENT);
        primary=ActionButton.primary("Bắt đầu làm bài   →");primary.setPreferredSize(new Dimension(250,50));primary.addActionListener(e->startExam());actions.add(primary);
        actions.add(Box.createHorizontalStrut(12));
        ActionButton editInfo=ActionButton.secondary("Sửa thông tin");editInfo.setPreferredSize(new Dimension(150,50));editInfo.setEnabled(!preview);editInfo.addActionListener(e->{if(!busy&&!preview)showStudent();});actions.add(editInfo);
        body.add(actions);body.add(Box.createVerticalStrut(15));body.add(paragraph("Hết giờ: câu chưa nộp được tính là bỏ trống. Hãy xác nhận trước khi đồng hồ về 0.",12,Theme.MUTED));hero.add(body);page.add(hero);setScreen(Screen.STUDENT,page);getRootPane().setDefaultButton(primary);
    }

    private void addTopicSelection(JPanel body){
        topicSelector=new SourceComboBox("Tất cả chủ đề");topicSelector.setName("exam-topic-selector");
        topicChoices.clear();topicChoices.put("Tất cả chủ đề","");selectedTopic="";
        topicStatus=Theme.label("Đang lấy danh sách chủ đề từ Server…",11,Theme.MUTED,false);
        topicStatus.putClientProperty("html.disable",Boolean.TRUE);
        body.add(fieldBlock("Chủ đề bài thi · ngẫu nhiên 10 câu đang hoạt động",topicSelector));body.add(Box.createVerticalStrut(7));body.add(topicStatus);
        topicSelector.addActionListener(e->{String label=(String)topicSelector.getSelectedItem();selectedTopic=topicChoices.getOrDefault(label,"");});
        if(connected&&!preview)request("TOPICS","CMD_TOPICS");else topicStatus.setText("Danh sách chủ đề được lấy sau khi kết nối nguồn dữ liệu.");
    }

    private void receiveTopics(Message message){
        if(message.fields().size()%2!=0)throw new IllegalArgumentException("Invalid topics");
        LinkedHashMap<String,String> choices=new LinkedHashMap<>();choices.put("Tất cả chủ đề","");int total=0;
        for(int i=0;i<message.fields().size();i+=2){String name=message.field(i);int count=message.intField(i+1);
            if(name.isBlank()||name.length()>80||name.chars().anyMatch(Character::isISOControl)||count<0||count>100000)throw new IllegalArgumentException("Invalid topic");
            total+=count;if(count>=10)choices.put(name+" · "+count+" câu",name);
        }
        if(topicSelector==null)return;topicChoices.clear();topicChoices.putAll(choices);topicSelector.removeAllItems();
        for(String label:choices.keySet())topicSelector.addItem(label);topicSelector.setSelectedIndex(0);selectedTopic="";
        topicStatus.setText(total+" câu đang hoạt động · chỉ hiện chủ đề có ít nhất 10 câu.");
    }

    private void showQuestion(QuestionEvent question){
        boolean continuing=screen==Screen.EXAM&&currentQuestion!=null
                &&currentQuestion.attemptId().equals(question.attemptId())&&examQuestion!=null;
        stopQuestionTimer();
        if(continuing){
            int prev=currentQuestion.number();
            if(!answered.get(prev))skipped.set(prev);
            content.finish();examQuestion.finish();
        }
        currentQuestion=question;selectedOption="";submitQuestion=-1;pendingOption="";pendingQuestionNumber=-1;busy=false;
        if(!continuing){
            examPage=page("PHÒNG THI / "+("DEMO".equals(storageMode)?"LUYỆN THỬ DEMO":"ĐANG GHI NHẬN KẾT QUẢ"),"Tập trung vào câu hỏi hiện tại.","Lựa chọn phương án phù hợp nhất, sau đó xác nhận để chuyển câu.");
            examPage.setName("exam-page");
            installExamShortcuts(examPage);
            JPanel columns=twoColumns(0.74,0.26);
            examQuestion=new QuestionTransition();examQuestion.setName("exam-question-transition");
            addGrid(columns,examQuestion,0,0.74);
            examProgressCard=buildExamProgress();examProgressCard.setName("exam-progress-card");
            // On a short desktop, preserve the clock at the top and keep the remaining progress content reachable.
            JPanel progressView=new QuestionViewport();progressView.add(examProgressCard,BorderLayout.CENTER);
            JScrollPane progressScroll=examScroll(progressView);progressScroll.setName("exam-progress-scroll");
            addGrid(columns,progressScroll,1,0.26);examPage.add(columns);
        }
        examQuestion.replace(buildQuestionCard(question),continuing);
        updateExamProgress(question);
        if(!continuing)setScreen(Screen.EXAM,examPage);
        getRootPane().setDefaultButton(primary);
        long estimatedServerNow=System.currentTimeMillis()+serverClockOffsetMillis;
        long initial=question.deadlineEpochMillis()-estimatedServerNow;long duration=question.durationSeconds()*1000L;if(initial>duration+5000||initial< -5000)initial=duration;initialRemainingMillis=Math.max(0,Math.min(duration,initial));questionStartedNanos=System.nanoTime();
        questionTimer=new javax.swing.Timer(80,e->tick());questionTimer.start();tick();if(preview){primary.setEnabled(false);skip.setEnabled(false);}
    }

    private RoundedPanel buildQuestionCard(QuestionEvent question){
        RoundedPanel questionCard=card(Theme.CARD,22);questionCard.setBorder(new EmptyBorder(25,27,24,27));questionCard.setPreferredSize(new Dimension(600,390));JPanel body=new JPanel(new BorderLayout(0,17));body.setOpaque(false);
        JPanel questionView=new QuestionViewport();JPanel questionContents=new JPanel(new BorderLayout(0,17));questionContents.setOpaque(false);questionView.add(questionContents,BorderLayout.CENTER);
        JPanel questionTop=Theme.column();JPanel markers=new JPanel(new BorderLayout());markers.setOpaque(false);markers.add(pill("CÂU "+String.format("%02d",question.number())+" / "+question.total(),Theme.PEACH,Theme.INK),BorderLayout.WEST);markers.add(Theme.label("CHỌN MỘT ĐÁP ÁN",10,Theme.MUTED,true),BorderLayout.EAST);questionTop.add(markers);questionTop.add(Box.createVerticalStrut(19));
        JLabel wording=paragraph(Theme.html(question.question().text()),21,Theme.INK);wording.setFont(Theme.font(21,Font.BOLD));questionTop.add(wording);questionContents.add(questionTop,BorderLayout.NORTH);
        JPanel answers=new JPanel(new GridLayout(4,1,0,11));answers.setOpaque(false);options=new OptionButton[4];
        for(int i=0;i<4;i++){final int index=i;OptionButton option=new OptionButton(String.valueOf((char)('A'+i)),question.question().options().get(i));option.addActionListener(e->{if(reconnecting||currentQuestion!=question||submitQuestion==question.question().id()||remainingMillis()<=0)return;selectedOption=String.valueOf((char)('A'+index));for(int j=0;j<4;j++)options[j].selected(j==index);primary.setEnabled(remainingMillis()>0&&!preview);setStatus("Đã chọn phương án "+selectedOption+". Nhấn xác nhận để nộp.",false);});options[i]=option;answers.add(option);}questionContents.add(answers,BorderLayout.CENTER);
        // Only wording/options scroll; status and submission actions stay visible at every supported window size.
        examQuestionScroll=examScroll(questionView);examQuestionScroll.setName("exam-question-scroll");body.add(examQuestionScroll,BorderLayout.CENTER);
        JPanel footer=Theme.column();status=message("Chọn một phương án để tiếp tục.",false);footer.add(status);footer.add(Box.createVerticalStrut(12));JPanel actions=new JPanel(new BorderLayout(12,0));actions.setOpaque(false);skip=ActionButton.secondary("Bỏ qua câu này");skip.setPreferredSize(new Dimension(155,46));skip.addActionListener(e->{if(currentQuestion==question)submitAnswer("");});primary=ActionButton.primary("Xác nhận đáp án   →");primary.setMinimumSize(new Dimension(140,46));primary.setEnabled(false);primary.addActionListener(e->{if(currentQuestion==question)submitAnswer(selectedOption);});actions.add(skip,BorderLayout.WEST);actions.add(primary,BorderLayout.CENTER);footer.add(actions);body.add(footer,BorderLayout.SOUTH);questionCard.add(body);return questionCard;
    }

    private RoundedPanel buildExamProgress(){
        RoundedPanel progressCard=card(Theme.CARD,22);progressCard.setBorder(new EmptyBorder(22,16,20,16));JPanel progress=Theme.column();JLabel timeTitle=Theme.label("THỜI GIAN CÒN LẠI",10,Theme.MUTED,true);timeTitle.setHorizontalAlignment(SwingConstants.CENTER);timeTitle.setMaximumSize(new Dimension(Integer.MAX_VALUE,20));progress.add(timeTitle);progress.add(Box.createVerticalStrut(9));clock=new ClockDial();clock.setAlignmentX(Component.CENTER_ALIGNMENT);progress.add(clock);progress.add(Box.createVerticalStrut(19));JLabel process=Theme.label("Tiến độ bài thi",13,Theme.INK,true);process.setHorizontalAlignment(SwingConstants.CENTER);process.setMaximumSize(new Dimension(Integer.MAX_VALUE,24));progress.add(process);progress.add(Box.createVerticalStrut(14));
        examDots=new JPanel(new GridLayout(2,5,6,8));examDots.setName("exam-progress-dots");examDots.setOpaque(false);examDots.setMaximumSize(new Dimension(200,72));JPanel dotsWrap=new JPanel(new FlowLayout(FlowLayout.CENTER,0,0));dotsWrap.setOpaque(false);dotsWrap.add(examDots);dotsWrap.setMaximumSize(new Dimension(Integer.MAX_VALUE,72));progress.add(dotsWrap);progress.add(Box.createVerticalStrut(20));examProgress=paragraph("",12,Theme.MUTED);progress.add(examProgress);progress.add(Box.createVerticalStrut(20));progress.add(paragraph("Đồng hồ hiển thị thời gian ước tính.<br>Server quyết định thời hạn nộp.",11,Theme.MUTED));progress.add(Box.createVerticalGlue());progress.add(Box.createVerticalStrut(18));progress.add(pill("DEMO".equals(storageMode)?"DỮ LIỆU LUYỆN THỬ":"KẾT NỐI TCP ĐANG HOẠT ĐỘNG",Theme.PEACH,Theme.INK));progressCard.add(progress);return progressCard;
    }

    private void updateExamProgress(QuestionEvent question){
        examDots.removeAll();
        for(int i=1;i<=question.total();i++){
            boolean isCurrent=i==question.number();
            boolean isAnswered=answered.get(i);
            boolean isSkipped=!isAnswered&&(skipped.get(i)||i<question.number());
            Color fill=isCurrent?Theme.ACCENT:(isAnswered?Theme.INK:(isSkipped?Theme.PEACH:Theme.WELL));
            JLabel dot=new JLabel(String.valueOf(i),SwingConstants.CENTER);dot.setFont(Theme.font(12,Font.BOLD));dot.setForeground(isCurrent?Theme.ACCENT_INK:(isAnswered?Theme.CARD:Theme.INK));
            RoundedPanel holder=new RoundedPanel(fill,9);holder.setPreferredSize(new Dimension(32,32));holder.add(dot);examDots.add(holder);
        }
        examProgress.setText("<html><b>"+(question.number()-1)+"</b> / "+question.total()+" câu đã chốt</html>");
        examDots.revalidate();examProgressCard.revalidate();examProgressCard.repaint();
    }

    private void showResult(ExamResult result){
        clearResume();stopRecovery();lastResult=result;currentQuestion=null;busy=false;
        JPanel page=page("BÀI THI ĐÃ HOÀN THÀNH","Một bước tiến nữa của bạn.","Cảm ơn bạn đã hoàn thành bài thi. Kết quả bên dưới được tính tại Server.");
        JPanel body=Theme.column();RoundedPanel summary=card(Theme.INK,26);summary.setBorder(new EmptyBorder(26,30,26,30));JPanel summaryBody=new JPanel(new BorderLayout(30,0));summaryBody.setOpaque(false);JPanel score=Theme.column();score.add(Theme.label("ĐIỂM BÀI THI",11,new Color(0xBABCBE),true));JLabel scoreLabel=Theme.label(String.format(Locale.US,"%.1f",result.score()),66,Theme.ACCENT_ON_INK,true);score.add(scoreLabel);score.add(Theme.label("trên thang điểm 10",12,new Color(0xBABCBE),false));summaryBody.add(score,BorderLayout.WEST);
        JPanel identity=Theme.column();identity.add(pill("DEMO".equals(result.storageMode())?"DEMO · KHÔNG LƯU SQL":"KẾT QUẢ ĐÃ ĐƯỢC SERVER GHI NHẬN",new Color(0x39342A),Theme.ACCENT_ON_HERO_PILL));identity.add(Box.createVerticalStrut(19));identity.add(paragraph(Theme.html(result.student().fullName()),24,Theme.CARD));identity.add(Box.createVerticalStrut(7));identity.add(Theme.label(result.student().id()+"  ·  "+result.student().phone(),13,new Color(0xBABCBE),false));identity.add(Box.createVerticalStrut(12));identity.add(Theme.label("Mã lượt: "+result.attemptId(),10,new Color(0xBABCBE),false));summaryBody.add(identity,BorderLayout.CENTER);summary.add(summaryBody);summary.setMaximumSize(new Dimension(Integer.MAX_VALUE,220));body.add(summary);body.add(Box.createVerticalStrut(15));
        JPanel stats=new JPanel(new GridLayout(1,3,14,0));stats.setOpaque(false);stats.add(statCard(String.format("%02d",result.correct()),"Câu trả lời đúng","Kiến thức đã nắm vững",Theme.CARD));stats.add(statCard(String.format("%02d",result.incorrect()),"Câu trả lời sai","Cơ hội để ôn tập thêm",Theme.CARD));stats.add(statCard(String.format("%02d",result.skipped()),"Câu bỏ trống","Chưa chọn hoặc đã hết giờ",Theme.PEACH));stats.setMaximumSize(new Dimension(Integer.MAX_VALUE,120));body.add(stats);body.add(Box.createVerticalStrut(19));
        body.add(new ResultReviewPanel(result.reviews()));body.add(Box.createVerticalStrut(18));JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT,0,0));actions.setOpaque(false);ActionButton again=ActionButton.primary("Làm một lượt mới   →");primary=again;again.setEnabled(!preview&&connected);again.addActionListener(e->{if(resultNeedsConfiguration)showDatabase();else showReady();});actions.add(again);actions.add(Box.createHorizontalStrut(12));ActionButton end=ActionButton.secondary("Kết thúc phiên");end.addActionListener(e->disconnect());actions.add(end);body.add(actions);status=message("DEMO".equals(result.storageMode())?"Kết quả DEMO chỉ tồn tại trong bộ nhớ của Server.":"Bạn có thể xem lại lịch sử kết quả tại máy chủ.",false);body.add(Box.createVerticalStrut(12));body.add(status);page.add(body);setScreen(Screen.RESULT,page);getRootPane().setDefaultButton(again);
        if(!Theme.reducedMotion&&!preview){long started=System.nanoTime();resultTimer=new javax.swing.Timer(16,e->{if(Theme.reducedMotion){scoreLabel.setText(String.format(Locale.US,"%.1f",result.score()));((javax.swing.Timer)e.getSource()).stop();return;}double t=Math.min(1,(System.nanoTime()-started)/700_000_000d);scoreLabel.setText(String.format(Locale.US,"%.1f",result.score()*(1-Math.pow(1-t,3))));if(t>=1)((javax.swing.Timer)e.getSource()).stop();});resultTimer.start();}
    }

    private void connect(){
        if(busy||preview)return;String host=hostField.getText().trim();int port;
        try{if(host.isEmpty()||host.length()>253)throw new IllegalArgumentException();port=Integer.parseInt(portField.getText().trim());if(port<1||port>65535)throw new IllegalArgumentException();}catch(Exception error){setStatus("Nhập địa chỉ Server và cổng từ 1 đến 65535.",true);return;}
        stopRecovery();clearResume();if(connection!=null)connection.close();endpoint=host+":"+port;notices.clear();noticeAction.setEnabled(false);noticeAction.setText("Xem");noticeText.setText("Thông báo từ giảng viên sẽ xuất hiện tại đây.");setBusy(true,"Đang mở kết nối TCP...");
        openConnection(host,port);
    }

    private void openConnection(String host,int port){
        stopHandshake();legacyReviewHandshake=false;
        ClientConnection[] owner=new ClientConnection[1];ClientConnection next=new ClientConnection(m->{if(connection==owner[0]){lastReceivedNanos=System.nanoTime();receive(m);}},text->{if(connection==owner[0])connectionFailed(text);});
        owner[0]=next;connection=next;lastReceivedNanos=System.nanoTime();next.connect(host,port,()->{if(connection==next){
            handshakeTimer=new javax.swing.Timer(8000,e->{if(connection==next)connectionFailed("Server chưa phản hồi bắt tay/khôi phục trong 8 giây. Hãy kiểm tra Server.");});handshakeTimer.setRepeats(false);handshakeTimer.start();
            request("HELLO","CMD_HELLO","RESUME","REVIEW_OPTIONS");
        }});
    }
    private void configureDatabase(){
        if(busy||preview)return;int port;
        try{port=Integer.parseInt(sqlPort.getText().trim());if(port<1||port>65535)throw new IllegalArgumentException();}catch(Exception error){setStatus("Cổng SQL phải nằm trong khoảng 1–65535.",true);return;}
        String hostText=sqlHost.getText().trim(),dbText=sqlDb.getText().trim(),userText=sqlUser.getText().trim();
        boolean win=windowsAuth.isSelected(),trust=trustCertificate.isSelected();
        if(!"DEMO".equals(storageMode)&&(hostText.isEmpty()||dbText.isEmpty()||(!win&&userText.isEmpty()))){setStatus("Nhập đầy đủ máy chủ, database và username SQL.",true);return;}
        lastSqlHost=hostText;lastSqlPort=String.valueOf(port);lastSqlDb=dbText;lastSqlUser=userText;lastWindowsAuth=win;lastTrustCertificate=trust;
        char[] password=sqlPassword.getPassword();String passwordText=new String(password);Arrays.fill(password,'\0');setBusy(true,"Server đang kiểm tra kết nối dữ liệu...");request("DATABASE","CMD_SQL_CONFIG",hostText,lastSqlPort,dbText,userText,passwordText,String.valueOf(trust),win?"WINDOWS":"SQL");
    }
    private void registerStudent(){
        if(busy||preview)return;String name=studentName.getText().strip(),id=studentId.getText().strip().toUpperCase(Locale.ROOT),phone=studentPhone.getText().strip();
        String error=studentValidation(id,name,phone);if(error!=null){setStatus(error,true);return;}
        student=new Student(id,name,phone);setBusy(true,"Đang gửi thông tin thí sinh...");request("STUDENT","CMD_STUDENT_INFO",id,name,phone);
    }
    static String studentValidation(String id,String name,String phone){
        if(name.length()<2||name.length()>120||name.chars().anyMatch(Character::isISOControl)||name.codePoints().filter(Character::isLetter).count()<2)return "Họ tên cần từ 2 đến 120 ký tự, có ít nhất hai chữ cái và không chứa ký tự điều khiển.";
        if(!id.matches("[A-Z0-9_-]{3,32}"))return "Mã sinh viên gồm 3–32 ký tự A–Z, số, gạch dưới hoặc gạch ngang.";
        if(!phone.matches("\\+?[0-9]{7,15}"))return "Số điện thoại gồm 7–15 chữ số, có thể bắt đầu bằng +.";
        return null;
    }
    private void startExam(){if(busy||preview||!connected||reconnecting)return;clearResume();resultNeedsConfiguration=false;answered.clear();skipped.clear();setBusy(true,"Đang nhận câu hỏi đầu tiên...");if(selectedTopic.isEmpty())request("START","CMD_START_EXAM");else request("START","CMD_START_EXAM",selectedTopic);}
    private void submitAnswer(String option){
        if(preview||!connected||reconnecting||currentQuestion==null||submitQuestion==currentQuestion.question().id()||remainingMillis()<=0)return;
        if(!option.isEmpty()&&!option.matches("[A-D]"))return;
        submitQuestion=currentQuestion.question().id();pendingOption=option;pendingQuestionNumber=currentQuestion.number();
        primary.setEnabled(false);skip.setEnabled(false);for(OptionButton button:options)button.setEnabled(false);setStatus("Đang gửi câu trả lời đến Server...",false);request("SUBMIT:"+submitQuestion,"CMD_SUBMIT_ANSWER",currentQuestion.attemptId(),String.valueOf(submitQuestion),option);
    }
    private void request(String action,String type,String...fields){if(connection==null){connectionFailed("Chưa có kết nối tới Server.");return;}long id=connection.send(type,fields);pending.put(id,action);}
    private void receive(Message message){
        try{
            String action=pending.remove(message.requestId());
            switch(message.type()){
                case "OK" -> {
                    String kind=message.field(0);
                    if("SERVER".equals(kind)&&"HELLO".equals(action)){if(message.intField(1)!=Wire.VERSION){failPermanently("Phiên bản giao thức Client và Server chưa khớp.");return;}connected=true;storageMode=message.field(3);updateConnection();if(reconnecting)request("RESUME","CMD_RESUME",resumeAttemptId,resumeToken);else{stopHandshake();startHeartbeat();showDatabase();}}
                    else if("DATABASE".equals(kind)&&"DATABASE".equals(action)){if(sqlPassword!=null)sqlPassword.setText("");storageMode=message.field(2);updateConnection();showStudent();}
                    else if("STUDENT".equals(kind)&&"STUDENT".equals(action)){student=new Student(message.field(1),student.fullName(),student.phone());showReady();}
                }
                case "CMD_SESSION" -> {
                    if(message.fields().size()!=2||!message.field(0).matches("[a-fA-F0-9-]{36}")||!message.field(1).matches("[a-fA-F0-9]{64}"))throw new IllegalArgumentException("Invalid session");
                    resumeAttemptId=message.field(0);resumeToken=message.field(1);
                }
                case "CMD_RESUMED" -> {
                    if(!reconnecting||message.fields().size()!=5||!message.field(0).equals(resumeAttemptId))throw new IllegalArgumentException("Unexpected resume");
                    student=new Student(message.field(1),message.field(2),message.field(3));storageMode=message.field(4);awaitingResumeQuestion=true;stopHandshake();stopRecovery();connected=true;startHeartbeat();updateConnection();
                    noticeAction.setText(notices.isEmpty()?"Xem":"Xem ("+notices.size()+")");noticeAction.setEnabled(!notices.isEmpty());
                    setStatus("Đã nối lại phiên. Đang đồng bộ trạng thái từ Server…",false);
                }
                case "CMD_QUESTION" -> {
                    QuestionEvent question=Wire.question(message);
                    if(awaitingResumeQuestion){awaitingResumeQuestion=false;resumeQuestion(question);}
                    else if(currentQuestion==null||!currentQuestion.attemptId().equals(question.attemptId())||question.number()>currentQuestion.number())showQuestion(question);
                }
                case "CMD_TOPICS" -> receiveTopics(message);
                case "CMD_NOTICE" -> receiveNotice(message);
                case "CMD_RESULT" -> {resultNeedsConfiguration=awaitingResumeQuestion;showResult(Wire.result(message));}
                case "CMD_ANSWER_ACK" -> {
                    if(action!=null&&action.startsWith("SUBMIT:")&&currentQuestion!=null&&action.equals("SUBMIT:"+currentQuestion.question().id())){
                        if(!Boolean.parseBoolean(message.field(0))){
                            submitQuestion=-1;pendingQuestionNumber=-1;pendingOption="";
                            setStatus(message.field(1),true);tick();for(OptionButton option:options)option.setEnabled(remainingMillis()>0);
                        }else{
                            if(pendingQuestionNumber==currentQuestion.number()){
                                if(pendingOption.isEmpty())skipped.set(pendingQuestionNumber);else answered.set(pendingQuestionNumber);
                            }
                            pendingQuestionNumber=-1;pendingOption="";
                            setStatus("Đã chốt câu trả lời. Đang chuyển câu...",false);
                        }
                    }
                }
                case "ERROR" -> {
                    busy=false;String error=message.fields().size()>1?message.field(1):"Server chưa thực hiện được yêu cầu.";
                    if("HELLO".equals(action)&&!legacyReviewHandshake&&!message.fields().isEmpty()&&"INVALID_INPUT".equals(message.field(0))){
                        // 1.4.1 accepts RESUME alone. Retry once, keeping the same finite handshake deadline.
                        legacyReviewHandshake=true;request("HELLO","CMD_HELLO","RESUME");return;
                    }
                    if("RESUME".equals(action)){
                        if(!message.fields().isEmpty()&&"RESUME_ACTIVE".equals(message.field(0))){connectionFailed("Server đang giải phóng kết nối cũ. Đang thử lại…");return;}
                        failPermanently("Không thể nối lại lượt thi: "+error);return;
                    }
                    if(reconnecting){failPermanently("Server không thể khôi phục phiên: "+error);return;}
                    if("TOPICS".equals(action)){if(topicStatus!=null)topicStatus.setText(error);return;}
                    if(currentQuestion!=null&&!message.fields().isEmpty()&&("DATABASE_ERROR".equals(message.field(0))||"SESSION_ERROR".equals(message.field(0)))){
                        failPermanently("Lượt thi bị gián đoạn. Hãy kiểm tra trạng thái xử lý và CSDL tại Java Server trước khi kết nối lại. "+error);
                        return;
                    }
                    if(action!=null&&action.startsWith("SUBMIT:")&&currentQuestion!=null&&action.equals("SUBMIT:"+currentQuestion.question().id())){submitQuestion=-1;pendingQuestionNumber=-1;pendingOption="";if(options!=null)for(OptionButton option:options)option.setEnabled(remainingMillis()>0);tick();}
                    else if(primary!=null)primary.setEnabled(true);
                    setStatus(error,true);
                }
                default -> setStatus("Nhận được thông điệp chưa được hỗ trợ từ Server.",true);
            }
        }catch(RuntimeException error){failPermanently("Dữ liệu phản hồi không đúng giao thức. Hãy kiểm tra phiên bản Client và Server.");}
    }
    private void connectionFailed(String text){
        connected=false;busy=false;if(connection!=null){connection.close();connection=null;}pending.clear();stopHandshake();stopHeartbeat();
        if(!resumeToken.isEmpty()&&!resumeAttemptId.isEmpty()&&!preview&&screen!=Screen.RESULT){
            reconnecting=true;updateConnection();if(primary!=null)primary.setEnabled(false);if(skip!=null)skip.setEnabled(false);if(options!=null)for(OptionButton option:options)option.setEnabled(false);
            if(reconnectAttempts>=12){busy=false;noticeAction.setText("Nối lại");noticeAction.setEnabled(true);setStatus("Chưa nối lại được. Kiểm tra mạng/Server rồi nhấn Nối lại. Thời gian thi trên Server vẫn chạy.",true);}
            else{busy=true;noticeAction.setText("Đang nối…");noticeAction.setEnabled(false);setStatus(text+" Đang nối lại ("+(reconnectAttempts+1)+"/12); thời gian thi vẫn chạy.",true);
                if(reconnectTimer!=null)reconnectTimer.stop();reconnectTimer=new javax.swing.Timer(Math.min(6000,500*(1<<Math.min(4,reconnectAttempts))),e->openRecovery());reconnectTimer.setRepeats(false);reconnectTimer.start();}
            return;
        }
        storageMode="";stopQuestionTimer();updateConnection();
        if(screen==Screen.RESULT){if(primary!=null)primary.setEnabled(false);setStatus(text,true);return;}
        if(screen==Screen.CONNECT){currentQuestion=null;if(primary!=null)primary.setEnabled(true);setStatus(text,true);return;}
        showConnect(text);
    }

    private void failPermanently(String text){clearResume();stopRecovery();connectionFailed(text);}
    private void clearResume(){resumeAttemptId="";resumeToken="";awaitingResumeQuestion=false;}
    private void stopRecovery(){if(reconnectTimer!=null){reconnectTimer.stop();reconnectTimer=null;}reconnecting=false;reconnectAttempts=0;}
    private void retryResume(){if(resumeToken.isEmpty())return;reconnectAttempts=0;openRecovery();}
    private void openRecovery(){
        if(!reconnecting||resumeToken.isEmpty())return;if(reconnectTimer!=null){reconnectTimer.stop();reconnectTimer=null;}
        reconnectAttempts++;busy=true;noticeAction.setEnabled(false);if(connection!=null)connection.close();pending.clear();
        openConnection(hostFromEndpoint(),Integer.parseInt(portFromEndpoint()));
    }
    private void startHeartbeat(){stopHeartbeat();lastReceivedNanos=System.nanoTime();heartbeatTimer=new javax.swing.Timer(4000,e->{
        if(!connected||reconnecting)return;
        if(System.nanoTime()-lastReceivedNanos>20_000_000_000L){connectionFailed("Server không phản hồi trong 20 giây.");return;}
        request("HEARTBEAT","CMD_PING");
    });heartbeatTimer.start();}
    private void stopHeartbeat(){if(heartbeatTimer!=null){heartbeatTimer.stop();heartbeatTimer=null;}}
    private void stopHandshake(){if(handshakeTimer!=null){handshakeTimer.stop();handshakeTimer=null;}}

    private void resumeQuestion(QuestionEvent question){
        if(!question.attemptId().equals(resumeAttemptId))throw new IllegalArgumentException("Wrong resumed attempt");
        boolean same=currentQuestion!=null&&question.number()==currentQuestion.number()&&question.question().id()==currentQuestion.question().id();
        if(same){
            // Keep the card, native text, selection and focus; only synchronize time and submission state.
            submitQuestion=-1;busy=false;answered.clear(question.number());skipped.clear(question.number());
            long remaining=Math.max(0,Math.min(question.durationSeconds()*1000L,question.deadlineEpochMillis()-System.currentTimeMillis()));
            initialRemainingMillis=remaining;questionStartedNanos=System.nanoTime();
            if(questionTimer==null){questionTimer=new javax.swing.Timer(80,e->tick());questionTimer.start();}
            if(options!=null)for(OptionButton option:options)option.setEnabled(remaining>0);
            setStatus(selectedOption.isEmpty()?"Đã nối lại. Chọn một phương án để tiếp tục.":"Đã nối lại. Phương án "+selectedOption+" chưa được nộp; hãy xác nhận.",false);tick();
        }else{
            int oldNumber=currentQuestion==null?0:currentQuestion.number();
            for(int i=oldNumber;i<question.number();i++)if(i>0&&!answered.get(i))skipped.set(i);
            showQuestion(question);setStatus("Đã nối lại. Các câu hết giờ trong lúc mất mạng đã được Server chốt bỏ trống.",false);
        }
    }

    private void disconnect(){if(currentQuestion!=null&&!preview&&!MarloModal.confirm(this,"Kết thúc phiên","Kết thúc phiên sẽ hủy quyền nối lại bài thi trên Client này. Tiếp tục?","Kết thúc phiên","Tiếp tục làm bài"))return;if(sqlPassword!=null)sqlPassword.setText("");clearResume();stopRecovery();stopHandshake();stopHeartbeat();if(connection!=null){connection.quit();connection=null;}connected=false;storageMode="";pending.clear();preview=false;updateConnection();showConnect("");}
    private void updateConnection(){
        connectionBadge.setText(reconnecting?"Đang nối lại…":connected?("DEMO".equals(storageMode)?"DEMO · "+endpoint:endpoint):"Chưa kết nối");
        connectionBadge.setForeground(reconnecting?Theme.BAD:connected?("DEMO".equals(storageMode)?Theme.ACCENT_TEXT:Theme.GOOD):Theme.MUTED);
        connectionBadge.setIcon(connected&&!reconnecting?dotIcon():null);
        connectionBadge.setIconTextGap(6);
        if(connectionBadge.getParent()!=null)connectionBadge.getParent().revalidate();
        sidebarStatus.setText(reconnecting?"Thời gian thi vẫn tiếp tục":connected?("DEMO".equals(storageMode)?"Luyện thử · không lưu SQL":"Đã kết nối TCP"):"Sẵn sàng kết nối");
    }
    private static Icon dotIcon(){
        return new Icon(){
            public int getIconWidth(){return 8;}
            public int getIconHeight(){return 8;}
            public void paintIcon(Component component,Graphics graphics,int x,int y){
                Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);
                g.setColor(component.getForeground());g.fillOval(x+1,y+1,6,6);g.dispose();
            }
        };
    }
    private void setBusy(boolean value,String text){busy=value;if(primary!=null)primary.setEnabled(!value);setStatus(text,false);}
    private void setStatus(String text,boolean error){if(status!=null){status.setText("<html>"+Theme.html(text)+"</html>");status.setToolTipText(text);status.setForeground(error?Theme.BAD:Theme.MUTED);}}
    private void tick(){if(clock==null||currentQuestion==null)return;long millis=remainingMillis();int seconds=(int)Math.ceil(millis/1000d);clock.update(seconds,millis/(currentQuestion.durationSeconds()*1000d));if(reconnecting){primary.setEnabled(false);skip.setEnabled(false);for(OptionButton option:options)option.setEnabled(false);return;}if(millis<=0){primary.setEnabled(false);skip.setEnabled(false);for(OptionButton option:options)option.setEnabled(false);setStatus("Hết thời gian. Đang chờ Server chuyển câu...",false);}else if(submitQuestion<0&&!preview){primary.setEnabled(!selectedOption.isEmpty());skip.setEnabled(true);}}
    private long remainingMillis(){return Math.max(0,initialRemainingMillis-(System.nanoTime()-questionStartedNanos)/1_000_000);}
    private void stopQuestionTimer(){if(questionTimer!=null){questionTimer.stop();questionTimer=null;}}
    private void requestClose(){if(currentQuestion!=null&&!preview&&!MarloModal.confirm(this,"Xác nhận thoát","Đóng ứng dụng sẽ xóa mã nối lại khỏi bộ nhớ Client. Bạn muốn thoát?","Đóng ứng dụng","Tiếp tục làm bài"))return;dispose();}
    public void dispose(){clearResume();stopRecovery();stopHandshake();stopHeartbeat();MarloModal.dismiss(this);ThemeReveal.finish(this);navigation.finish();if(sqlPassword!=null)sqlPassword.setText("");if(connection!=null){connection.quit();connection=null;}stopQuestionTimer();if(resultTimer!=null)resultTimer.stop();MotionPanel.finishAll(getContentPane());super.dispose();}
    private void showHelp(){MarloModal.information(this,"Hướng dẫn ExamFlow","Kết nối, làm bài và nhận kết quả qua TCP.","1. Bật ứng dụng Server, kiểm tra địa chỉ IP và cổng.\n2. Client kết nối Server và gửi cấu hình SQL.\n3. Nhập thông tin sinh viên, sau đó bắt đầu thi.\n4. Mỗi câu tối đa 30 giây. Chọn đáp án và nhấn xác nhận.\n5. Chọn chủ đề; mỗi chủ đề cần ít nhất 10 câu hoạt động.\n6. Server chấm điểm, ghi nhận kết quả và gửi về Client.\n7. Thông báo giảng viên hiện ở thanh trên; mở Xem để đọc lại.\n\nRớt mạng: Client tự thử nối lại; Server vẫn tính giờ và chốt câu hết hạn. Giữ cả Client lẫn Server đang chạy. Đóng Client làm mất mã nối lại; khởi động lại Server không khôi phục phiên.\n\nNếu dùng DEMO, kết quả chỉ lưu trong bộ nhớ của Server.\nKhi thử trên LAN, dùng IP máy Server và mở đúng cổng TCP.");}
    private String hostFromEndpoint(){int index=endpoint.lastIndexOf(':');return index>0?endpoint.substring(0,index):"localhost";}
    private String portFromEndpoint(){int index=endpoint.lastIndexOf(':');return index>0?endpoint.substring(index+1):"5000";}

    /** Launcher configuration only: never redirects an established session. */
    public void configureServer(String host,int port){
        if(screen!=Screen.CONNECT||connected)throw new IllegalStateException("Only configure a disconnected Client");
        if(host==null||host.isBlank()||port<1||port>65535)throw new IllegalArgumentException("Invalid Server address");
        hostField.setText(host.strip());portField.setText(Integer.toString(port));
    }

    // Explicit visual previews for screenshots, never presented as a real connected exam.
    public void preview(String view){
        preview=true;storageMode="DEMO";connectionBadge.setText("XEM TRƯỚC · CHƯA KẾT NỐI");connectionBadge.setForeground(Theme.BAD);sidebarStatus.setText("Giao diện minh họa");student=new Student("SV-DEMO","Thí sinh minh họa","0900000000");
        switch(view){
            case "database" -> showDatabase();
            case "database-sql" -> {storageMode="SQL_SERVER";showDatabase();}
            case "student" -> showStudent();
            case "ready" -> showReady();
            case "exam" -> {answered.set(1);answered.set(2);showQuestion(new QuestionEvent("PREVIEW",3,10,new Question(3,"Trong mô hình Client–Server ba tầng, thành phần nào trực tiếp kết nối và truy vấn cơ sở dữ liệu?",List.of("Client — giao diện của sinh viên","Application Server — máy chủ ứng dụng","Cả Client và Server đều truy vấn trực tiếp","Bộ định tuyến trong mạng LAN")),System.currentTimeMillis()+24_000,30));stopQuestionTimer();clock.update(24,0.8);setStatus("Xem trước giao diện — chưa có bài thi hoặc kết nối thật.",false);}
            case "result" -> showResult(new ExamResult("PREVIEW",student,8,1,1,10,8.0,System.currentTimeMillis()-240_000,System.currentTimeMillis(),"DEMO",List.of(new Review(1,"ServerSocket có vai trò gì trong ứng dụng TCP?","B","B",true,false),new Review(2,"Phương thức nào khởi chạy một Thread mới?","A","A",true,false),new Review(3,"JDBC được sử dụng để làm gì?","A","C",false,false))));
            default -> showConnect("");
        }
        finishAnimations();if(primary!=null)primary.setEnabled(false);
    }

    private RoundedPanel card(Color fill,int radius){RoundedPanel card=new RoundedPanel(fill,radius);card.setAlignmentX(Component.LEFT_ALIGNMENT);return card;}
    private JComponent statCard(String number,String title,String subtitle,Color fill){RoundedPanel card=card(fill,22);card.setBorder(new EmptyBorder(14,18,14,18));JPanel words=Theme.column();words.add(padLabel(Theme.label(number,28,Theme.INK,true)));words.add(Box.createVerticalStrut(2));words.add(padLabel(Theme.label(title,12,Theme.INK,true)));words.add(Box.createVerticalStrut(4));words.add(padLabel(Theme.label(subtitle,10,Theme.MUTED,false)));card.add(words);return card;}
    private static JLabel padLabel(JLabel label){label.setBorder(new EmptyBorder(0,0,0,8));return label;}
    private JPanel explainer(String eyebrow,String title,String[] lines,String note){RoundedPanel panel=card(Theme.PEACH,22);panel.setBorder(new EmptyBorder(27,25,26,25));JPanel words=Theme.column();words.add(Theme.label(eyebrow,10,Theme.ACCENT_TEXT,true));words.add(Box.createVerticalStrut(23));words.add(paragraph(title,27,Theme.INK));words.add(Box.createVerticalStrut(28));for(String line:lines){words.add(paragraph(line,13,Theme.INK));words.add(Box.createVerticalStrut(18));}words.add(Box.createVerticalGlue());words.add(Box.createVerticalStrut(20));words.add(new OrbitArt());words.add(Box.createVerticalStrut(14));words.add(paragraph(note,11,Theme.ACCENT_TEXT));panel.add(words);return panel;}
    private static JLabel paragraph(String html,int size,Color color){
        JLabel label=new WrappedLabel("<html>"+html+"</html>");label.setFont(Theme.mediumFont(size));label.setForeground(Theme.resolve(color));label.setAlignmentX(Component.LEFT_ALIGNMENT);return label;
    }
    /** HTML text measures itself at the allocated width, so long Vietnamese content wraps. */
    private static final class WrappedLabel extends JLabel {
        WrappedLabel(String text){super(text);}
        @Override public void setBounds(int x,int y,int width,int height){
            boolean changed=width!=getWidth();super.setBounds(x,y,width,height);
            if(changed&&getParent()!=null)SwingUtilities.invokeLater(()->{if(getParent()!=null)getParent().revalidate();});
        }
        public Dimension getPreferredSize(){
            Dimension natural=super.getPreferredSize();int width=0;
            if(getParent()!=null){Insets insets=getParent().getInsets();width=getParent().getWidth()-insets.left-insets.right;}
            if(width<=0)width=getWidth();
            if(width<=0)width=600;
            javax.swing.text.View view=(javax.swing.text.View)getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey);
            if(view==null)return natural;view.setSize(Math.max(1,width),0);
            return new Dimension(width,(int)Math.ceil(view.getPreferredSpan(javax.swing.text.View.Y_AXIS)));
        }
        public Dimension getMinimumSize(){return new Dimension(0,getPreferredSize().height);}
        public Dimension getMaximumSize(){return new Dimension(Integer.MAX_VALUE,getPreferredSize().height);}
    }
    private static final class QuestionViewport extends JPanel implements Scrollable {
        QuestionViewport(){super(new BorderLayout());setOpaque(false);}
        public Dimension getPreferredScrollableViewportSize(){return getPreferredSize();}
        public int getScrollableUnitIncrement(Rectangle visible,int orientation,int direction){return 20;}
        public int getScrollableBlockIncrement(Rectangle visible,int orientation,int direction){return Math.max(20,visible.height-40);}
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return getParent() instanceof JViewport viewport&&viewport.getHeight()>getPreferredSize().height;}
    }
    private static JScrollPane examScroll(JComponent view){
        JScrollPane scroll=new JScrollPane(view);scroll.setOpaque(false);scroll.getViewport().setOpaque(false);scroll.setBorder(null);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);scroll.getVerticalScrollBar().setUnitIncrement(20);
        scroll.setPreferredSize(new Dimension(380,390));Theme.applyTo(scroll);return scroll;
    }
    /** Two responsive columns without letting a label's unwrapped width push a card offscreen. */
    private static final class ColumnsLayout implements LayoutManager {
        private final double fraction;
        private Boolean lastStacked;
        ColumnsLayout(double fraction){this.fraction=fraction;}
        public void addLayoutComponent(String name,Component component){}
        public void removeLayoutComponent(Component component){}
        public Dimension minimumLayoutSize(Container parent){return new Dimension(320,200);}
        public Dimension preferredLayoutSize(Container parent){
            int width=parent.getWidth()>0?parent.getWidth():920;int height=0,count=0;boolean stacked=stacked(width);
            for(Component child:parent.getComponents())if(child.isVisible()){
                int childHeight=child.getPreferredSize().height;
                height=stacked?height+childHeight:Math.max(height,childHeight);count++;
            }
            if(stacked&&count>1)height+=16*(count-1);
            return new Dimension(width,Math.max(stacked?0:390,height));
        }
        public void layoutContainer(Container parent){
            int width=parent.getWidth(),contentWidth=Math.max(0,width-16);Component[] children=parent.getComponents();boolean stacked=stacked(width);
            if(lastStacked==null||lastStacked!=stacked){lastStacked=stacked;SwingUtilities.invokeLater(parent::revalidate);}
            if(stacked){
                int y=0;
                for(Component child:children)if(child.isVisible()){
                    int height=Math.max(1,child.getPreferredSize().height);
                    child.setBounds(0,y,width,height);y+=height+16;
                }
                return;
            }
            int left=(int)Math.round(contentWidth*fraction);
            if(fraction>0.7)left=Math.min(left,Math.max(0,contentWidth-232));
            if(children.length>0)children[0].setBounds(0,0,left,parent.getHeight());
            if(children.length>1)children[1].setBounds(left+16,0,contentWidth-left,parent.getHeight());
        }
        private boolean stacked(int width){return width<(fraction>0.7?EXAM_COLUMNS_MIN_WIDTH:780);}
    }
    public void finishAnimations(){if(examQuestion!=null)examQuestion.finish();MotionPanel.finishAll(getContentPane());navigation.finish();}
    /** Replays appearance only; socket, candidate and authoritative exam deadline are untouched. */
    public void replayAnimations(){if(examQuestion!=null)examQuestion.finish();MotionPanel.replayAll(getContentPane());navigation.replayPill();}

    private static JLabel message(String text,boolean error){JLabel label=paragraph(Theme.html(text),12,error?Theme.BAD:Theme.MUTED);label.setAlignmentX(Component.LEFT_ALIGNMENT);return label;}
    private static JPanel fieldBlock(String title,JComponent field){JPanel panel=Theme.column();panel.setAlignmentX(Component.LEFT_ALIGNMENT);JLabel label=Theme.label(title,12,Theme.INK,true);label.setLabelFor(field);panel.add(label);panel.add(Box.createVerticalStrut(7));field.setAlignmentX(Component.LEFT_ALIGNMENT);panel.add(field);panel.setMaximumSize(new Dimension(Integer.MAX_VALUE,73));return panel;}
    private static JPanel compactFieldBlock(String title,JComponent field){JPanel panel=Theme.column();panel.setAlignmentX(Component.LEFT_ALIGNMENT);JLabel label=Theme.label(title,12,Theme.INK,true);label.setLabelFor(field);panel.add(label);panel.add(Box.createVerticalStrut(5));field.setAlignmentX(Component.LEFT_ALIGNMENT);panel.add(field);panel.setMaximumSize(new Dimension(Integer.MAX_VALUE,62));return panel;}
    private void installExamShortcuts(JComponent target){
        InputMap inputs=target.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap actions=target.getActionMap();
        int[] keys={KeyEvent.VK_A,KeyEvent.VK_B,KeyEvent.VK_C,KeyEvent.VK_D};
        int[] digits={KeyEvent.VK_1,KeyEvent.VK_2,KeyEvent.VK_3,KeyEvent.VK_4};
        for(int i=0;i<4;i++){
            final int index=i;
            String id="exam.select."+i;
            inputs.put(KeyStroke.getKeyStroke(keys[i],0),id);
            inputs.put(KeyStroke.getKeyStroke(digits[i],0),id);
            actions.put(id,new AbstractAction(){
                @Override public void actionPerformed(ActionEvent event){
                    Component focus=KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
                    if(focus instanceof javax.swing.text.JTextComponent)return;
                    if(options!=null&&index<options.length&&options[index]!=null&&options[index].isEnabled()&&screen==Screen.EXAM)
                        options[index].doClick();
                }
            });
        }
    }
    private static JComponent pill(String text,Color fill,Color color){RoundedPanel panel=new RoundedPanel(fill,26,new FlowLayout(FlowLayout.LEFT,10,6));panel.add(Theme.label(text,9,color,true));panel.setMaximumSize(new Dimension(panel.getPreferredSize().width,29));panel.setAlignmentX(Component.LEFT_ALIGNMENT);return panel;}
    private static JPanel twoColumns(double left,double right){JPanel panel=new JPanel(new ColumnsLayout(left/(left+right)));panel.setOpaque(false);return panel;}
    private static void addGrid(JPanel grid,JComponent component,int column,double weight){grid.add(component);}

    private static Dimension initialWindowSize(int preferredWidth,int preferredHeight){return Theme.initialWindowSize(preferredWidth,preferredHeight);}

    private static final class BrandMark extends JComponent {
        BrandMark(){setPreferredSize(new Dimension(41,43));}
        protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);g.setPaint(new GradientPaint(0,0,new Color(0xF8BD57),40,43,new Color(0xEE8420)));g.fillRoundRect(0,0,40,42,23,23);g.setColor(Theme.ACCENT_INK);g.setStroke(new BasicStroke(2.1f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));Path2D path=new Path2D.Double();path.moveTo(13,12);path.lineTo(27,12);path.lineTo(27,30);path.lineTo(13,30);path.closePath();g.draw(path);g.drawLine(17,18,23,18);g.drawLine(17,22,23,22);g.drawLine(17,26,21,26);g.dispose();}
    }
    private static final class OrbitArt extends JComponent {
        OrbitArt(){setAlignmentX(Component.LEFT_ALIGNMENT);setPreferredSize(new Dimension(260,133));setMaximumSize(new Dimension(Integer.MAX_VALUE,150));setMinimumSize(new Dimension(180,90));}
        protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);int cx=getWidth()/2,cy=getHeight()/2;g.translate(cx,cy);g.setColor(new Color(242,155,35,65));g.setStroke(new BasicStroke(1.2f));g.rotate(-0.28);g.drawOval(-112,-38,224,76);g.rotate(0.60);g.drawOval(-102,-50,204,100);g.rotate(-0.32);g.setPaint(new GradientPaint(-35,-40,new Color(0xF8BD57),40,40,new Color(0xEE8420)));g.fillRoundRect(-40,-40,80,80,30,30);g.rotate(-0.10);g.setColor(Theme.ACCENT_INK);g.setStroke(new BasicStroke(4,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.drawLine(-17,0,-4,13);g.drawLine(-4,13,20,-14);g.setColor(Theme.ACCENT);g.fillOval(88,-39,10,10);g.fillOval(-98,26,7,7);g.dispose();}
    }
    private static final class ClockDial extends JComponent {
        private int seconds=30;private double fraction=1;
        ClockDial(){setPreferredSize(new Dimension(160,160));setMaximumSize(new Dimension(Integer.MAX_VALUE,170));setMinimumSize(new Dimension(130,130));}
        void update(int seconds,double fraction){this.seconds=seconds;this.fraction=Math.max(0,Math.min(1,fraction));repaint();}
        protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);int size=Math.min(getWidth(),getHeight())-18,x=(getWidth()-size)/2,y=(getHeight()-size)/2;g.setStroke(new BasicStroke(9,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.setColor(Theme.WELL);g.drawOval(x,y,size,size);g.setColor(seconds<=5?Theme.BAD:Theme.ACCENT);g.draw(new Arc2D.Double(x,y,size,size,90,-360*fraction,Arc2D.OPEN));g.setFont(Theme.font(43,Font.BOLD));String number=String.format("%02d",seconds);FontMetrics fm=g.getFontMetrics();g.setColor(Theme.INK);g.drawString(number,(getWidth()-fm.stringWidth(number))/2,getHeight()/2+11);g.setFont(Theme.font(10,Font.PLAIN));fm=g.getFontMetrics();g.setColor(Theme.MUTED);g.drawString("GIÂY",(getWidth()-fm.stringWidth("GIÂY"))/2,getHeight()/2+32);g.dispose();}
    }
    private static final class OptionButton extends JButton {
        private final String letter;private boolean selected,hover;
        OptionButton(String letter,String text){super("<html>"+Theme.html(text)+"</html>");this.letter=letter;getAccessibleContext().setAccessibleName(letter+". "+text);getAccessibleContext().setAccessibleDescription("Chưa chọn");setFont(Theme.font(14,Font.PLAIN));setForeground(Theme.INK);setHorizontalAlignment(SwingConstants.LEFT);setBorder(new EmptyBorder(13,62,13,18));setContentAreaFilled(false);setBorderPainted(false);setFocusPainted(false);setOpaque(false);setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));addMouseListener(new MouseAdapter(){public void mouseEntered(MouseEvent e){hover=true;repaint();}public void mouseExited(MouseEvent e){hover=false;repaint();}});addFocusListener(new FocusAdapter(){public void focusGained(FocusEvent e){repaint();}public void focusLost(FocusEvent e){repaint();}});}
        @Override public void setBounds(int x,int y,int width,int height){
            boolean changed=width!=getWidth();super.setBounds(x,y,width,height);
            if(changed&&getParent()!=null)SwingUtilities.invokeLater(()->{if(getParent()!=null)getParent().revalidate();});
        }
        @Override public Dimension getPreferredSize(){
            int width=getParent()!=null&&getParent().getWidth()>0?getParent().getWidth():380;
            Insets insets=getInsets();javax.swing.text.View view=(javax.swing.text.View)getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey);
            if(view==null)return new Dimension(width,66);
            view.setSize(Math.max(1,width-insets.left-insets.right),0);
            return new Dimension(width,Math.max(66,(int)Math.ceil(view.getPreferredSpan(javax.swing.text.View.Y_AXIS))+insets.top+insets.bottom));
        }
        void selected(boolean value){selected=value;getAccessibleContext().setAccessibleDescription(value?"Đã chọn":"Chưa chọn");repaint();}
        protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);g.setColor(selected?Theme.PEACH:(hover&&isEnabled()?Theme.BG:Theme.WELL));g.fillRoundRect(0,0,getWidth(),getHeight(),22,22);if(selected||hasFocus()){g.setColor(Theme.ACCENT);g.setStroke(new BasicStroke(selected?1.5f:2f));g.drawRoundRect(1,1,getWidth()-3,getHeight()-3,21,21);}int cy=getHeight()/2;g.setColor(selected?Theme.ACCENT:Theme.CARD);g.fillRoundRect(15,cy-17,34,34,14,14);g.setColor(selected?Theme.ACCENT_INK:(isEnabled()?Theme.INK:Theme.MUTED));g.setFont(Theme.font(13,Font.BOLD));FontMetrics fm=g.getFontMetrics();g.drawString(letter,32-fm.stringWidth(letter)/2,cy+5);g.dispose();super.paintComponent(graphics);}
    }
}
