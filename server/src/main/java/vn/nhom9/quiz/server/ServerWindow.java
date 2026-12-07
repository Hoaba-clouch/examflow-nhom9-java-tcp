package vn.nhom9.quiz.server;

import vn.nhom9.quiz.common.Models.ExamResult;
import vn.nhom9.quiz.ui.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableRowSorter;
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Live monitoring UI. Displayed numbers always come from the running ExamServer. */
public final class ServerWindow extends JFrame {
    private static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter RESULT_TIME=DateTimeFormatter.ofPattern("dd/MM HH:mm:ss");
    private volatile ExamServer server;
    private final int seconds;
    private final JTextField port=Theme.field("5000");
    private final JComboBox<String> mode=new SourceComboBox("SQL Server · dữ liệu thật","DEMO · chỉ trong bộ nhớ");
    private final ActionButton start=ActionButton.primary("Khởi động");
    private final ActionButton stop=ActionButton.secondary("Dừng Server");
    private final JLabel badge=dynamicLabel("CHƯA KHỞI ĐỘNG",11,Theme.MUTED,true);
    private final JLabel sidebarState=dynamicLabel("Đang ngoại tuyến",12,Theme.MUTED,true);
    private final JLabel inlineStatus=dynamicLabel("Chọn chế độ, sau đó khởi động để tiếp nhận thí sinh.",12,Theme.MUTED,false);
    private final JLabel countConnected=dynamicLabel("0",34,Theme.INK,true);
    private final JLabel countActive=dynamicLabel("0",34,Theme.INK,true);
    private final JLabel countCompleted=dynamicLabel("0",34,Theme.INK,true);
    private final JLabel sectionTitle=dynamicLabel("Thí sinh đang kết nối",19,Theme.INK,true);
    private final JLabel sectionNote=dynamicLabel("Danh sách được cập nhật trực tiếp từ Java Server.",12,Theme.MUTED,false);
    private final DefaultTableModel sessionModel=model("Mã sinh viên","Họ và tên","Địa chỉ Client","Trạng thái","Tiến độ");
    private final DefaultTableModel resultModel=model(new Class<?>[]{String.class,String.class,Integer.class,Integer.class,Integer.class,Double.class,Instant.class},"Mã sinh viên","Họ và tên","Đúng","Sai","Bỏ trống","Điểm","Hoàn tất");
    private final JTable sessionTable=table(sessionModel,new int[]{110,170,160,160,90});
    private final JTable resultTable=table(resultModel,new int[]{100,170,55,55,70,65,135});
    private final JTextField resultSearch=Theme.compactField("","Tìm mã SV hoặc họ tên...");
    private final JComboBox<String> scoreFilter=new SourceComboBox("Tất cả điểm","Đạt · từ 5 điểm","Dưới 5 điểm");
    private final JLabel resultCount=dynamicLabel("Hiển thị 0 / 0 kết quả",11,Theme.MUTED,false);
    private final ActionButton exportResults=ActionButton.secondary("Xuất CSV");
    private final ActionButton notice=ActionButton.secondary("Gửi thông báo");
    private final ActionButton bank=ActionButton.secondary("Ngân hàng câu hỏi");
    private final JPanel sessions=new JPanel(new CardLayout());
    private final JPanel results=new JPanel(new CardLayout());
    private final JPanel pages=new JPanel(new CardLayout());
    private final JTextArea log=new JTextArea();
    private final MotionPanel motion=new MotionPanel();
    private final javax.swing.Timer refresher;
    private final JButton[] nav=new JButton[3];
    private final NavRail navigation=new NavRail();
    private final JLabel liveBadge=dynamicLabel("NGOẠI TUYẾN",10,Theme.MUTED,true);
    private final Component headingGap=Box.createVerticalStrut(20),statsGap=Box.createVerticalStrut(16),sectionGap=Box.createVerticalStrut(5);
    private RoundedPanel controlsCard,workspaceCard;
    private JPanel controlBody,statsRow,workspaceHead;
    private boolean busy,disposed;
    private int currentPage;
    private JCheckBox reducedMotionBox;
    private List<ExamResult> currentResults=List.of();
    private final JTextField searchField=resultSearch;
    private boolean exporting;
    private QuestionBankDialog bankDialog;
    private JDialog noticeDialog;

    public ServerWindow(int initialPort,boolean demo,int seconds){
        super("ExamFlow — Máy chủ thi trắc nghiệm TCP | Nhóm 9 | Marlo 1.4.2");
        this.seconds=seconds;
        liveBadge.setIcon(new Icon(){
            public int getIconWidth(){return 8;}
            public int getIconHeight(){return 8;}
            public void paintIcon(Component component,Graphics graphics,int x,int y){
                Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);
                g.setColor(component.getForeground());g.fillOval(x+1,y+1,6,6);g.dispose();
            }
        });
        liveBadge.setIconTextGap(5);
        port.setText(Integer.toString(initialPort));mode.setSelectedIndex(demo?1:0);
        Dimension initial=Theme.initialWindowSize(1320,880);
        setMinimumSize(new Dimension(Math.min(760,initial.width),Math.min(500,initial.height)));
        setSize(initial);setLocationRelativeTo(null);
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter(){@Override public void windowClosing(WindowEvent e){requestClose();}@Override public void windowOpened(WindowEvent e){SwingUtilities.invokeLater(ServerWindow.this::replayAnimations);}});
        JPanel root=new JPanel(new BorderLayout(20,0));root.setBackground(Theme.BG);root.setBorder(new EmptyBorder(18,18,18,22));
        JScrollPane sidebarScroll=new JScrollPane(MotionPanel.wrap(sidebar(),"sidebar"));
        sidebarScroll.setPreferredSize(new Dimension(256,400));sidebarScroll.setBorder(null);sidebarScroll.setOpaque(false);
        sidebarScroll.getViewport().setOpaque(false);sidebarScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        sidebarScroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED);sidebarScroll.getVerticalScrollBar().setUnitIncrement(20);
        root.add(sidebarScroll,BorderLayout.WEST);
        JPanel main=new JPanel(new BorderLayout(0,17));main.setOpaque(false);main.add(MotionPanel.wrap(topbar(),"topbar"),BorderLayout.NORTH);
        JPanel body=new JPanel(new BorderLayout(0,19));body.setOpaque(false);
        JPanel upper=Theme.column();upper.add(heading());upper.add(headingGap);upper.add(controls());upper.add(statsGap);upper.add(stats());
        body.add(upper,BorderLayout.NORTH);body.add(workspace(),BorderLayout.CENTER);body.add(footer(),BorderLayout.SOUTH);
        motion.add(body);JScrollPane bodyScroll=scroll(motion);bodyScroll.setOpaque(false);bodyScroll.getViewport().setOpaque(false);bodyScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        main.add(bodyScroll,BorderLayout.CENTER);root.add(main,BorderLayout.CENTER);setContentPane(root);
        start.addActionListener(e->startServer());stop.addActionListener(e->stopServer(false));stop.setEnabled(false);
        notice.addActionListener(e->composeNotice());notice.setEnabled(false);
        bank.addActionListener(e->openBank());bank.setEnabled(false);
        refresher=new javax.swing.Timer(750,e->refresh());refresher.start();
        selectPage(0);reserveLabelSpace(root);Theme.applyTo(root);motion.reveal();
    }
    private JComponent sidebar(){
        JPanel side=Theme.column();
        RoundedPanel shell=new RoundedPanel(Theme.CARD,28);shell.setBorder(new EmptyBorder(14,14,12,14));
        JPanel inside=Theme.column();
        JPanel brand=new JPanel(new BorderLayout(10,0));brand.setOpaque(false);brand.setMaximumSize(new Dimension(Integer.MAX_VALUE,52));
        JComponent mark=new JComponent(){protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);g.setPaint(new GradientPaint(0,0,new Color(0xF8BD57),42,42,new Color(0xEE8420)));g.fillRoundRect(0,0,42,42,24,24);g.setColor(Theme.ACCENT_INK);g.setStroke(new BasicStroke(2.5f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.drawLine(12,15,29,15);g.drawLine(12,22,25,22);g.drawLine(12,29,21,29);g.dispose();}};
        mark.setPreferredSize(new Dimension(42,42));brand.add(mark,BorderLayout.WEST);JPanel words=Theme.column();words.add(Theme.label("examflow",21,Theme.INK,true));words.add(Theme.label("Không gian điều hành kỳ thi",11,Theme.MUTED,false));brand.add(words);inside.add(brand);
        inside.add(Box.createVerticalStrut(20));inside.add(Theme.label("BẢNG ĐIỀU KHIỂN",10,Theme.MUTED,true));inside.add(Box.createVerticalStrut(10));
        String[] names={"Thí sinh trực tuyến","Kết quả bài thi","Nhật ký hoạt động"};
        String[] icons={"users","result","activity"};
        for(int i=0;i<names.length;i++){
            final int selected=i;
            nav[i]=navigation.addAction(names[i],icons[i],()->selectPage(selected));
        }
        inside.add(navigation);inside.add(Box.createVerticalStrut(10));
        bank.setFont(Theme.font(12,Font.BOLD));bank.setMaximumSize(new Dimension(Integer.MAX_VALUE,38));bank.setPreferredSize(new Dimension(196,38));bank.setToolTipText("Khởi động Server để quản lý ngân hàng theo nguồn dữ liệu.");inside.add(bank);
        inside.add(Box.createVerticalGlue());inside.add(Box.createVerticalStrut(10));
        RoundedPanel note=new RoundedPanel(Theme.WELL,24);note.setBorder(new EmptyBorder(12,14,12,14));JPanel notes=Theme.column();notes.add(Theme.label("NHÓM 09 · ĐỀ TÀI 02",10,Theme.MUTED,true));notes.add(Box.createVerticalStrut(6));notes.add(Theme.label("Java Server",17,Theme.INK,true));notes.add(Box.createVerticalStrut(3));notes.add(Theme.label("TCP / Đa luồng / JDBC",11,Theme.MUTED,false));note.add(notes);note.setMaximumSize(new Dimension(Integer.MAX_VALUE,92));inside.add(note);inside.add(Box.createVerticalStrut(10));
        ActionButton help=ActionButton.secondary("Hướng dẫn vận hành");help.setFont(Theme.font(12,Font.BOLD));help.setMaximumSize(new Dimension(Integer.MAX_VALUE,38));help.setPreferredSize(new Dimension(196,38));help.addActionListener(e->help());inside.add(help);shell.add(inside);side.add(shell);side.add(Box.createVerticalStrut(10));
        RoundedPanel statusCard=new RoundedPanel(Theme.CARD,26);statusCard.setBorder(new EmptyBorder(12,16,12,16));JPanel status=Theme.column();status.add(Theme.label("TRẠNG THÁI MÁY CHỦ",9,Theme.MUTED,true));status.add(Box.createVerticalStrut(5));status.add(sidebarState);statusCard.add(status);statusCard.setMaximumSize(new Dimension(Integer.MAX_VALUE,70));side.add(statusCard);
        side.setPreferredSize(new Dimension(244,side.getPreferredSize().height));return side;
    }
    private JComponent topbar(){
        JLabel context=Theme.label("KHÔNG GIAN QUẢN LÝ  /  MÁY CHỦ",11,Theme.MUTED,true);
        JPanel bar=new JPanel(new BorderLayout()){
            @Override public void doLayout(){
                Component actions=((BorderLayout)getLayout()).getLayoutComponent(BorderLayout.EAST);
                if(actions instanceof Container panel&&panel.getComponentCount()>0)panel.getComponent(0).setVisible(getWidth()>=620);
                if(actions!=null)context.setVisible(getWidth()>=context.getPreferredSize().width+actions.getPreferredSize().width+18);
                super.doLayout();
            }
        };bar.setOpaque(false);bar.setBorder(new EmptyBorder(3,2,4,0));bar.add(context,BorderLayout.WEST);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,8,0));actions.setOpaque(false);
        ActionButton replay=ActionButton.secondary("Xem hiệu ứng");replay.setName("replay-motion");replay.setFont(Theme.font(11,Font.BOLD));replay.setBorder(new EmptyBorder(7,11,7,11));replay.setPreferredSize(new Dimension(112,34));replay.setToolTipText("Phát lại chuyển động xuất hiện — không dừng Server");replay.addActionListener(e->{Theme.reducedMotion=false;reducedMotionBox.setSelected(false);replayAnimations();});actions.add(replay);
        actions.add(ThemeReveal.createToggle(this));
        JCheckBox reduce=Theme.checkbox("Giảm chuyển động",Theme.reducedMotion);reducedMotionBox=reduce;reduce.setFont(Theme.font(11,Font.PLAIN));reduce.setForeground(Theme.MUTED);reduce.addActionListener(e->{Theme.reducedMotion=reduce.isSelected();if(Theme.reducedMotion){finishAnimations();ThemeReveal.finish(this);}});actions.add(reduce);
        RoundedPanel pill=new RoundedPanel(Theme.CARD,30);pill.setBorder(new EmptyBorder(10,14,10,14));pill.add(badge);actions.add(pill);bar.add(actions,BorderLayout.EAST);return bar;
    }
    private JComponent heading(){
        JPanel heading=Theme.column();heading.add(Theme.label("MỘT NƠI ĐỂ THEO DÕI MỌI CHUYỂN ĐỘNG",10,Theme.MUTED,true));heading.add(Box.createVerticalStrut(4));
        heading.add(new MotionTitle("Phòng điều hành kỳ thi.",Theme.semiboldFont(32),Theme.INK));heading.add(Box.createVerticalStrut(4));
        heading.add(Theme.label("Kết nối thí sinh, theo dõi tiến độ và ghi nhận từng kết quả.",13,Theme.MUTED,false));return heading;
    }
    private JComponent controls(){
        RoundedPanel card=new RoundedPanel(Theme.CARD,22){
            @Override public Dimension getPreferredSize(){
                Dimension size=super.getPreferredSize();
                int available=getParent()!=null&&getParent().getWidth()>0?getParent().getWidth():getWidth();
                Insets insets=getInsets();int rowWidth=Math.max(0,available-insets.left-insets.right);
                int compactHeight=currentPage==1?110:122;
                // A wrapped row needs its natural two-row height. Keep the established wide layout compact.
                if(available>0&&rowWidth<ResponsiveControlLayout.STACK_THRESHOLD){
                    Component row=controlBody==null?null:((BorderLayout)controlBody.getLayout()).getLayoutComponent(BorderLayout.NORTH);
                    int rowHeight=0;if(row instanceof Container container)for(Component child:container.getComponents())rowHeight=Math.max(rowHeight,child.getPreferredSize().height);
                    int gap=controlBody==null?0:((BorderLayout)controlBody.getLayout()).getVgap();
                    size.height=Math.max(compactHeight,insets.top+insets.bottom+rowHeight*2+ResponsiveControlLayout.GAP+gap+inlineStatus.getPreferredSize().height);
                }else size.height=compactHeight;
                return size;
            }
            @Override public Dimension getMinimumSize(){return new Dimension(0,getPreferredSize().height);}
            @Override public Dimension getMaximumSize(){return new Dimension(Integer.MAX_VALUE,getPreferredSize().height);}
        };controlsCard=card;card.setBorder(new EmptyBorder(14,20,12,20));
        JPanel body=new JPanel(new BorderLayout(0,11));controlBody=body;body.setOpaque(false);
        JPanel row=new JPanel(new ResponsiveControlLayout());row.setOpaque(false);
        port.setPreferredSize(new Dimension(90,46));port.setDisabledTextColor(Theme.MUTED);mode.setPreferredSize(new Dimension(205,46));
        row.add(labeled("CỔNG TCP",port));row.add(labeled("NGUỒN DỮ LIỆU",mode));
        start.setPreferredSize(new Dimension(130,46));stop.setPreferredSize(new Dimension(125,46));row.add(labeled(" ",start));row.add(labeled(" ",stop));
        body.add(row,BorderLayout.NORTH);body.add(inlineStatus,BorderLayout.SOUTH);card.add(body);card.setMaximumSize(new Dimension(Integer.MAX_VALUE,Integer.MAX_VALUE));return card;
    }
    private static JPanel labeled(String text,JComponent input){JPanel p=new JPanel(new BorderLayout(0,7));p.setOpaque(false);JLabel label=Theme.label(text,10,Theme.MUTED,true);label.setLabelFor(input);p.add(label,BorderLayout.NORTH);p.add(input);return p;}
    private JComponent stats(){
        JPanel row=new JPanel(new AdaptiveStatsLayout()){
            @Override public Dimension getMinimumSize(){return new Dimension(0,getPreferredSize().height);}
            @Override public Dimension getMaximumSize(){return new Dimension(Integer.MAX_VALUE,getPreferredSize().height);}
        };statsRow=row;row.setOpaque(false);row.add(stat(countConnected,"Đang kết nối","Số Client hiện có",Theme.CARD));row.add(stat(countActive,"Đang làm bài",seconds+" giây cho mỗi câu",Theme.CARD));row.add(stat(countCompleted,"Đã hoàn thành","Trong lần chạy Server này",Theme.PEACH));return row;
    }
    private static final class ResponsiveControlLayout implements LayoutManager {
        private static final int GAP=12,STACK_THRESHOLD=640;
        public void addLayoutComponent(String name,Component component){}
        public void removeLayoutComponent(Component component){}
        public Dimension minimumLayoutSize(Container parent){return new Dimension(420,150);}
        public Dimension preferredLayoutSize(Container parent){
            Component[] children=parent.getComponents();int width=parent.getWidth()>0?parent.getWidth():STACK_THRESHOLD;
            int columns=width<STACK_THRESHOLD?2:Math.max(1,children.length);int rows=(children.length+columns-1)/columns;
            int rowHeight=0,requiredWidth=0;
            for(int i=0;i<children.length;i++){
                Dimension preferred=children[i].getPreferredSize();rowHeight=Math.max(rowHeight,preferred.height);
                if(columns==children.length)requiredWidth+=preferred.width;
                else if(i<columns)requiredWidth+=preferred.width;
            }
            if(columns==children.length)requiredWidth+=GAP*Math.max(0,columns-1);
            else requiredWidth=Math.max(requiredWidth,420);
            return new Dimension(parent.getWidth()>0?parent.getWidth():requiredWidth,rows*rowHeight+GAP*Math.max(0,rows-1));
        }
        public void layoutContainer(Container parent){
            Component[] children=parent.getComponents();if(children.length==0)return;
            int columns=parent.getWidth()<STACK_THRESHOLD?2:children.length,rows=(children.length+columns-1)/columns;
            int width=Math.max(0,parent.getWidth()-GAP*(columns-1));
            int height=Math.max(0,parent.getHeight()-GAP*(rows-1)),rowHeight=height/rows;
            if(columns==4&&children.length==4){
                double[] weights={0.18,0.39,0.23,0.20};
                int x=0;
                for(int i=0;i<4;i++){
                    int cellWidth=i==3?parent.getWidth()-x:(int)Math.round(width*weights[i]);
                    children[i].setBounds(x,0,cellWidth,rowHeight);
                    x+=cellWidth+GAP;
                }
                return;
            }
            int cellWidth=width/columns;
            for(int i=0;i<children.length;i++){
                int row=i/columns,column=i%columns;
                children[i].setBounds(column*(cellWidth+GAP),row*(rowHeight+GAP),column==columns-1?parent.getWidth()-column*(cellWidth+GAP):cellWidth,rowHeight);
            }
        }
    }
    private static final class AdaptiveStatsLayout implements LayoutManager {
        private static final int GAP=14,STACK_THRESHOLD=580;
        private int wideHeight=112;
        void setCompact(boolean compact){wideHeight=compact?68:112;}
        public void addLayoutComponent(String name,Component component){}
        public void removeLayoutComponent(Component component){}
        public Dimension minimumLayoutSize(Container parent){return new Dimension(300,100);}
        public Dimension preferredLayoutSize(Container parent){
            Component[] children=parent.getComponents();int width=parent.getParent()!=null&&parent.getParent().getWidth()>0?parent.getParent().getWidth():parent.getWidth()>0?parent.getWidth():900;
            boolean stacked=width<STACK_THRESHOLD;int height=0,count=0;
            for(Component child:children)if(child.isVisible()){int childHeight=Math.max(100,child.getPreferredSize().height);height=stacked?height+childHeight:Math.max(height,childHeight);count++;}
            if(stacked&&count>1)height+=GAP*(count-1);
            return new Dimension(width,stacked?height:wideHeight);
        }
        public void layoutContainer(Container parent){
            Component[] children=parent.getComponents();int width=parent.getWidth();boolean stacked=width<STACK_THRESHOLD;
            if(stacked){
                int y=0;
                for(Component child:children)if(child.isVisible()){
                    int height=Math.max(100,child.getPreferredSize().height);child.setBounds(0,y,width,height);y+=height+GAP;
                }
                return;
            }
            int gap=GAP*(children.length-1),cellWidth=Math.max(0,width-gap)/Math.max(1,children.length),height=parent.getHeight();
            for(int i=0;i<children.length;i++)children[i].setBounds(i*(cellWidth+GAP),0,i==children.length-1?width-i*(cellWidth+GAP):cellWidth,height);
        }
    }
    private static JComponent stat(JLabel value,String title,String subtitle,Color fill){RoundedPanel card=new RoundedPanel(fill,22);card.setBorder(new EmptyBorder(13,16,13,14));JPanel body=new JPanel(new BorderLayout(0,3));body.setOpaque(false);body.add(value,BorderLayout.WEST);JPanel words=Theme.column();words.setBorder(new EmptyBorder(5,12,0,0));words.add(Theme.label(title,13,Theme.INK,true));words.add(Box.createVerticalStrut(4));words.add(Theme.label(subtitle,10,Theme.MUTED,false));body.add(words);card.add(body);return card;}
    private JComponent workspace(){
        RoundedPanel card=new RoundedPanel(Theme.CARD,22);workspaceCard=card;card.setBorder(new EmptyBorder(18,20,16,20));JPanel head=new JPanel(new BorderLayout());workspaceHead=head;head.setOpaque(false);
        JPanel titles=Theme.column();titles.add(sectionTitle);titles.add(sectionGap);titles.add(sectionNote);head.add(titles);head.add(liveBadge,BorderLayout.EAST);head.setBorder(new EmptyBorder(0,0,15,0));card.add(head,BorderLayout.NORTH);
        sessions.setOpaque(false);sessions.add(scroll(sessionTable),"TABLE");sessions.add(empty("Chưa có thí sinh kết nối","Khởi động Server, sau đó mở Client và nhập IP/cổng tương ứng."),"EMPTY");
        results.setOpaque(false);results.add(scroll(resultTable),"TABLE");results.add(empty("Kết quả sẽ xuất hiện tại đây","Khi một thí sinh hoàn tất 10 câu, Server sẽ cập nhật bảng điểm."),"EMPTY");
        results.add(empty("Không có kết quả phù hợp","Thử thay đổi từ khóa hoặc bộ lọc điểm."),"FILTER_EMPTY");
        resultTable.addMouseListener(new MouseAdapter(){@Override public void mouseClicked(MouseEvent e){if(e.getClickCount()==2&&resultTable.getSelectedRow()>=0)openSelectedResult();}});
        JPanel sessionPage=new JPanel(new BorderLayout(0,10));sessionPage.setOpaque(false);sessionPage.add(sessions);
        JPanel sessionActions=Theme.row(10);notice.setFont(Theme.font(11,Font.BOLD));notice.setPreferredSize(new Dimension(158,36));sessionActions.add(notice);sessionActions.add(Theme.label("Gửi đến mọi Client đang kết nối.",11,Theme.MUTED,false));sessionPage.add(sessionActions,BorderLayout.SOUTH);
        log.setEditable(false);log.setFont(new Font("Consolas",Font.PLAIN,12));log.setBackground(Theme.WELL);log.setForeground(Theme.INK);log.setLineWrap(true);log.setWrapStyleWord(true);log.setBorder(new EmptyBorder(14,14,14,14));
        JPanel logPage=new JPanel(new BorderLayout(0,10));logPage.setOpaque(false);logPage.add(scroll(log));ActionButton clear=ActionButton.secondary("Xóa nhật ký hiển thị");clear.setFont(Theme.font(11,Font.BOLD));clear.setPreferredSize(new Dimension(200,36));clear.addActionListener(e->log.setText(""));JPanel logActions=Theme.row(0);logActions.add(clear);logActions.add(Theme.label("  Không xóa dữ liệu bài thi.",11,Theme.MUTED,false));logPage.add(logActions,BorderLayout.SOUTH);
        pages.setOpaque(false);pages.add(sessionPage,"SESSIONS");pages.add(resultsPage(),"RESULTS");pages.add(logPage,"LOG");card.add(pages);card.setMinimumSize(new Dimension(400,210));return card;
    }
    private JComponent resultsPage(){
        JPanel page=new JPanel(new BorderLayout(0,6));page.setOpaque(false);
        JPanel tools=new JPanel(new BorderLayout(10,0));tools.setOpaque(false);
        resultSearch.setName("result-search");resultSearch.setToolTipText("Tìm mã sinh viên hoặc họ tên; không phân biệt dấu và chữ hoa.");resultSearch.getAccessibleContext().setAccessibleName("Tìm mã sinh viên hoặc họ tên");resultSearch.setPreferredSize(new Dimension(230,40));
        JLabel find=Theme.label("Tìm thí sinh",11,Theme.MUTED,true);find.setLabelFor(resultSearch);JPanel query=new JPanel(new BorderLayout(9,0));query.setOpaque(false);query.add(find,BorderLayout.WEST);query.add(resultSearch);tools.add(query);
        JPanel actions=new JPanel(new BorderLayout(10,0));actions.setOpaque(false);scoreFilter.setName("result-score-filter");scoreFilter.setFont(Theme.font(11,Font.PLAIN));scoreFilter.setPreferredSize(new Dimension(162,40));scoreFilter.getAccessibleContext().setAccessibleName("Lọc điểm kết quả");actions.add(scoreFilter);
        exportResults.setName("export-results");exportResults.setFont(Theme.font(11,Font.BOLD));exportResults.setPreferredSize(new Dimension(112,40));actions.add(exportResults,BorderLayout.EAST);tools.add(actions,BorderLayout.EAST);page.add(tools,BorderLayout.NORTH);page.add(results);page.add(resultCount,BorderLayout.SOUTH);
        resultTable.setRowHeight(40);resultTable.getTableHeader().setPreferredSize(new Dimension(600,34));
        resultSearch.getDocument().addDocumentListener(new DocumentListener(){public void insertUpdate(DocumentEvent e){filterResults();}public void removeUpdate(DocumentEvent e){filterResults();}public void changedUpdate(DocumentEvent e){filterResults();}});
        scoreFilter.addActionListener(e->filterResults());exportResults.addActionListener(e->exportResults());
        resultTable.getRowSorter().addRowSorterListener(e->updateResultCount());filterResults();return page;
    }
    @SuppressWarnings("unchecked") private void filterResults(){
        TableRowSorter<DefaultTableModel> sorter=(TableRowSorter<DefaultTableModel>)resultTable.getRowSorter();
        sorter.setRowFilter(ResultsFilter.create(resultSearch.getText(),ResultsFilter.Score.values()[Math.max(0,scoreFilter.getSelectedIndex())]));updateResultCount();
    }
    private void updateResultCount(){
        int visible=resultTable.getRowCount(),total=resultModel.getRowCount();resultCount.setText("Hiển thị "+visible+" / "+total+" kết quả");
        exportResults.setEnabled(!exporting&&visible>0);((CardLayout)results.getLayout()).show(results,total==0?"EMPTY":visible==0?"FILTER_EMPTY":"TABLE");
    }
    private void exportResults(){
        if(exporting)return;List<ResultCsv.Row> snapshot=ResultCsv.snapshot(resultTable);
        if(snapshot.isEmpty()){status("Không có kết quả đang hiển thị để xuất.",false);return;}
        JFileChooser chooser=new JFileChooser();chooser.setDialogTitle("Xuất "+snapshot.size()+" kết quả đang hiển thị");chooser.setFileFilter(new FileNameExtensionFilter("CSV UTF-8 (*.csv)","csv"));chooser.setAcceptAllFileFilterUsed(false);chooser.setSelectedFile(new java.io.File("ket-qua-"+LocalDate.now()+".csv"));
        if(chooser.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION)return;
        Path selected=chooser.getSelectedFile().toPath().toAbsolutePath();if(!selected.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv"))selected=selected.resolveSibling(selected.getFileName()+".csv");
        if(Files.exists(selected)&&!MarloModal.confirm(this,"Ghi đè tệp CSV?","Tệp đã tồn tại. Ghi đè bằng "+snapshot.size()+" kết quả đang hiển thị?","Ghi đè","Hủy"))return;
        final Path target=selected;exporting=true;updateResultCount();status("Đang xuất "+snapshot.size()+" kết quả…",false);
        new SwingWorker<Void,Void>(){
            protected Void doInBackground()throws Exception{ResultCsv.writeAtomic(target,snapshot);return null;}
            protected void done(){exporting=false;if(disposed)return;try{get();status("Đã xuất "+snapshot.size()+" kết quả theo thứ tự đang hiển thị · "+target.getFileName(),false);}catch(Exception error){status("Không thể ghi CSV. Kiểm tra quyền thư mục và tệp có đang mở không.",true);appendLog("Xuất CSV thất bại: "+rootCause(error).getClass().getSimpleName());}updateResultCount();}
        }.execute();
    }
    private void composeNotice(){
        ExamServer target=server;if(target==null||!target.isRunning()){status("Khởi động Server trước khi gửi thông báo.",true);return;}
        if(noticeDialog!=null&&noticeDialog.isDisplayable()){noticeDialog.toFront();return;}
        JDialog dialog=new JDialog(this,"Thông báo đến Client",Dialog.ModalityType.DOCUMENT_MODAL);noticeDialog=dialog;
        dialog.setName("server-notice-dialog");dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        RoundedPanel card=new RoundedPanel(Theme.CARD,26);card.setBorder(new EmptyBorder(24,26,22,26));JPanel body=new JPanel(new BorderLayout(0,16));body.setOpaque(false);
        JPanel heading=Theme.column();heading.add(Theme.label("Thông báo từ phòng điều hành",22,Theme.INK,true));heading.add(Box.createVerticalStrut(7));heading.add(Theme.label("Gửi đến mọi Client hiện kết nối · Không thay đổi thời gian bài thi.",12,Theme.MUTED,false));body.add(heading,BorderLayout.NORTH);
        JTextArea text=new JTextArea(6,38);text.setName("notice-text");text.setFont(Theme.font(14,Font.PLAIN));text.setLineWrap(true);text.setWrapStyleWord(true);text.setBackground(Theme.WELL);text.setForeground(Theme.INK);text.setBorder(new EmptyBorder(12,14,12,14));text.getAccessibleContext().setAccessibleName("Nội dung thông báo tối đa 1000 ký tự");body.add(scroll(text));
        JLabel remaining=Theme.label("0 / 1000 ký tự",11,Theme.MUTED,false);remaining.setName("notice-validation");ActionButton send=ActionButton.primary("Gửi thông báo"),cancel=ActionButton.secondary("Hủy");send.setName("notice-send");send.setEnabled(false);final boolean[] sending={false};
        JPanel bottom=Theme.column();bottom.add(remaining);bottom.add(Box.createVerticalStrut(13));JPanel actions=Theme.row(10);actions.add(send);actions.add(cancel);bottom.add(actions);body.add(bottom,BorderLayout.SOUTH);card.add(body);JPanel outer=new JPanel(new BorderLayout());outer.setBackground(Theme.BG);outer.setBorder(new EmptyBorder(12,12,12,12));outer.add(card);dialog.setContentPane(outer);
        Runnable close=()->{if(!sending[0])dialog.dispose();};cancel.addActionListener(e->close.run());dialog.addWindowListener(new WindowAdapter(){@Override public void windowClosing(WindowEvent e){close.run();}@Override public void windowClosed(WindowEvent e){if(noticeDialog==dialog)noticeDialog=null;}});
        text.getDocument().addDocumentListener(new DocumentListener(){private void update(){String value=noticeText(text.getText());boolean valid=validNotice(value);remaining.setText(value.length()+" / 1000 ký tự"+(value.isEmpty()?" · Nhập nội dung để gửi.":!valid?" · Nội dung quá dài hoặc có ký tự điều khiển.":""));remaining.setForeground(!value.isEmpty()&&!valid?Theme.BAD:Theme.MUTED);send.setEnabled(!sending[0]&&valid);}public void insertUpdate(DocumentEvent e){update();}public void removeUpdate(DocumentEvent e){update();}public void changedUpdate(DocumentEvent e){update();}});
        send.addActionListener(e->{String value=noticeText(text.getText());if(sending[0]||!validNotice(value))return;sending[0]=true;send.setEnabled(false);cancel.setEnabled(false);text.setEditable(false);remaining.setText("Đang gửi thông báo…");new SwingWorker<Integer,Void>(){protected Integer doInBackground(){return target.broadcast(value);}protected void done(){sending[0]=false;try{int count=get();dialog.dispose();if(!disposed)status("Đã xếp hàng thông báo đến "+count+" Client đang kết nối.",false);}catch(Exception error){if(disposed)return;text.setEditable(true);cancel.setEnabled(true);send.setEnabled(true);remaining.setForeground(Theme.BAD);remaining.setText("Chưa gửi được. Kiểm tra Server và thử lại.");}}}.execute();});
        dialog.getRootPane().setDefaultButton(send);dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE,0),"close");dialog.getRootPane().getActionMap().put("close",new AbstractAction(){public void actionPerformed(ActionEvent e){close.run();}});
        Theme.applyTo(outer);dialog.pack();dialog.setMinimumSize(new Dimension(580,370));dialog.setLocationRelativeTo(this);SwingUtilities.invokeLater(text::requestFocusInWindow);dialog.setVisible(true);
    }
    private static String noticeText(String text){return text.replace("\r\n","\n").replace('\r','\n').strip();}
    private static boolean validNotice(String text){return !text.isBlank()&&text.length()<=1000&&text.codePoints().noneMatch(c->Character.isISOControl(c)&&c!='\n');}
    private void openBank(){
        ExamServer current=server;if(current==null){status("Khởi động Server trước khi quản lý ngân hàng câu hỏi.",true);return;}
        if(bankDialog==null||!bankDialog.isDisplayable())bankDialog=new QuestionBankDialog(this,current.isDemo(),current.questionBank());
        bankDialog.setVisible(true);bankDialog.toFront();
    }
    private static Throwable rootCause(Throwable error){while(error.getCause()!=null)error=error.getCause();return error;}
    private static JComponent footer(){JPanel p=new JPanel(new BorderLayout());p.setOpaque(false);p.add(Theme.label("EXAMFLOW  /  NHÓM 09",9,Theme.MUTED,true));p.add(Theme.label("10 câu hỏi · Chấm điểm tại Server · Ghi từng câu trả lời",10,Theme.MUTED,false),BorderLayout.EAST);return p;}
    private static JPanel empty(String title,String subtitle){JPanel p=new JPanel(new GridBagLayout());p.setOpaque(false);JPanel words=Theme.column();JLabel mark=Theme.label("—",28,new Color(0xC2C4CA),false);mark.setAlignmentX(Component.CENTER_ALIGNMENT);words.add(mark);words.add(Box.createVerticalStrut(4));words.add(Theme.label(title,17,Theme.INK,true));words.add(Box.createVerticalStrut(5));words.add(Theme.label(subtitle,11,Theme.MUTED,false));p.add(words);return p;}
    private static JScrollPane scroll(JComponent component){JScrollPane pane=new JScrollPane(component);if(component instanceof JTable table){pane.setColumnHeaderView(table.getTableHeader());pane.getColumnHeader().setOpaque(false);}pane.setBorder(new EmptyBorder(0,0,0,0));pane.setViewportBorder(null);pane.setOpaque(false);pane.setBackground(Theme.CARD);pane.getViewport().setBackground(Theme.CARD);pane.getVerticalScrollBar().setUnitIncrement(22);return pane;}
    private static DefaultTableModel model(String...columns){return model(null,columns);}
    private static DefaultTableModel model(Class<?>[] types,String...columns){return new DefaultTableModel(columns,0){@Override public boolean isCellEditable(int row,int column){return false;}@Override public Class<?> getColumnClass(int column){return types==null?Object.class:types[column];}};}
    private static JTable table(DefaultTableModel model,int[] widths){
        JTable table=new JTable(model);table.setRowHeight(46);table.setFont(Theme.mediumFont(12.5f));table.setForeground(Theme.INK);table.setBackground(Theme.CARD);table.setShowGrid(false);table.setIntercellSpacing(new Dimension(0,0));table.setSelectionBackground(Theme.PEACH);table.setSelectionForeground(Theme.INK);table.setFillsViewportHeight(true);table.setAutoCreateRowSorter(true);table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JTableHeader header=new JTableHeader(table.getColumnModel()) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);g.setColor(Theme.WELL);
                g.fillRoundRect(0,0,getWidth(),getHeight(),16,16);g.setColor(Theme.LINE);
                g.drawLine(10,getHeight()-1,getWidth()-11,getHeight()-1);g.dispose();super.paintComponent(graphics);
            }
        };
        header.setOpaque(false);header.setPreferredSize(new Dimension(600,40));header.setFont(Theme.semiboldFont(11.5f));header.setBackground(Theme.WELL);header.setForeground(Theme.MUTED);header.setReorderingAllowed(false);
        header.setDefaultRenderer(new DefaultTableCellRenderer() {
            {putClientProperty("html.disable",Boolean.TRUE);setOpaque(false);}
            @Override public Component getTableCellRendererComponent(JTable t,Object value,boolean selected,boolean focused,int row,int column) {
                super.getTableCellRendererComponent(t,value,false,false,row,column);setOpaque(false);setFont(header.getFont());setForeground(Theme.MUTED);
                setHorizontalAlignment(centeredColumn(t,column)?CENTER:LEFT);setBorder(new EmptyBorder(0,12,0,12));setIcon(null);
                if(t.getRowSorter()!=null&&!t.getRowSorter().getSortKeys().isEmpty()) {
                    RowSorter.SortKey key=t.getRowSorter().getSortKeys().get(0);
                    if(key.getColumn()==t.convertColumnIndexToModel(column)&&key.getSortOrder()!=SortOrder.UNSORTED)setIcon(sortIcon(key.getSortOrder()));
                }
                setHorizontalTextPosition(LEFT);setIconTextGap(5);return this;
            }
        });table.setTableHeader(header);
        DefaultTableCellRenderer renderer=new DefaultTableCellRenderer(){
            private boolean score,focus,selection;
            {putClientProperty("html.disable",Boolean.TRUE);setOpaque(false);}
            @Override public Component getTableCellRendererComponent(JTable t,Object value,boolean selected,boolean focused,int row,int column){Object displayed=value instanceof Double number?String.format(Locale.ROOT,"%.1f",number):value instanceof Instant time?time.atZone(ZoneId.of("Asia/Bangkok")).format(RESULT_TIME):value;super.getTableCellRendererComponent(t,displayed,selected,focused,row,column);score=value instanceof Double;focus=focused;selection=selected;setOpaque(false);setFont(score?Theme.semiboldFont(14):Theme.mediumFont(value instanceof Number?13:12.5f));setHorizontalAlignment(centeredColumn(t,column)?CENTER:LEFT);setBorder(new EmptyBorder(0,12,0,12));setBackground(selected?Theme.PEACH:row%2==0?Theme.CARD:Theme.blend(Theme.CARD,Theme.WELL,.45f));setForeground(Theme.INK);setToolTipText(displayed==null?null:"<html>"+Theme.html(displayed.toString())+"</html>");return this;}
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);g.setColor(getBackground());g.fillRect(0,0,getWidth(),getHeight());
                if(score){int width=Math.min(50,getWidth()-8);g.setColor(selection?Theme.blend(Theme.PEACH,Theme.CARD,.3f):Theme.ACCENT_SOFT);g.fillRoundRect((getWidth()-width)/2,(getHeight()-27)/2,width,27,14,14);}
                if(focus){g.setColor(Theme.ACCENT);g.drawRoundRect(3,3,getWidth()-7,getHeight()-7,8,8);}g.dispose();super.paintComponent(graphics);
            }
        };
        table.setDefaultRenderer(Object.class,renderer);table.setDefaultRenderer(Number.class,renderer);table.setDefaultRenderer(Double.class,renderer);
        for(int i=0;i<widths.length;i++){table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);table.getColumnModel().getColumn(i).setMinWidth(i==1?100:55);}return table;
    }
    private static boolean centeredColumn(JTable table,int column){Class<?> type=table.getModel().getColumnClass(table.convertColumnIndexToModel(column));return Number.class.isAssignableFrom(type)||type==Instant.class||(table.getColumnCount()==5&&table.convertColumnIndexToModel(column)==4);}
    private static Icon sortIcon(SortOrder order){return new Icon(){public int getIconWidth(){return 8;}public int getIconHeight(){return 10;}public void paintIcon(Component component,Graphics graphics,int x,int y){Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);g.setColor(Theme.ACCENT_TEXT);g.setStroke(new BasicStroke(1.4f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));int direction=order==SortOrder.ASCENDING?-1:1;g.drawLine(x+1,y+5-direction*2,x+4,y+5+direction*2);g.drawLine(x+4,y+5+direction*2,x+7,y+5-direction*2);g.dispose();}};}
    private void selectPage(int selected){
        int direction=selected>=currentPage?1:-1;
        motion.transition(()->applyPage(selected),direction);
    }
    private void applyPage(int selected){
        currentPage=selected;((CardLayout)pages.getLayout()).show(pages,new String[]{"SESSIONS","RESULTS","LOG"}[selected]);
        compactResults(selected==1);
        String[] titles={"Thí sinh đang kết nối","Kết quả đã hoàn thành","Nhật ký hoạt động"};String[] notes={"Danh sách được cập nhật trực tiếp từ Java Server.","Bảng điểm của lần chạy hiện tại; dữ liệu SQL vẫn được lưu trong CSDL.","Sự kiện kết nối và bài thi; không hiển thị mật khẩu SQL."};sectionTitle.setText(titles[selected]);sectionNote.setText(notes[selected]);
        navigation.select(selected);
        refresh();
    }
    private void compactResults(boolean compact){
        // The results toolbar must leave complete result rows visible even at the supported minimum size.
        setGap(headingGap,compact?12:20);setGap(statsGap,compact?10:16);
        controlsCard.setBorder(new EmptyBorder(compact?11:18,20,compact?11:16,20));((BorderLayout)controlBody.getLayout()).setVgap(compact?8:11);
        ((AdaptiveStatsLayout)statsRow.getLayout()).setCompact(compact);statsRow.revalidate();
        sectionNote.setVisible(!compact);sectionGap.setVisible(!compact);workspaceHead.setBorder(new EmptyBorder(0,0,compact?8:15,0));workspaceCard.setBorder(new EmptyBorder(compact?12:18,20,compact?12:16,20));
        resultCount.setToolTipText(sectionNote.getText());getContentPane().revalidate();
    }
    private static void setGap(Component gap,int height){gap.setMinimumSize(new Dimension(0,height));gap.setPreferredSize(new Dimension(0,height));gap.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));}
    public void startServer(){
        if(disposed||busy||(server!=null&&server.isRunning()))return;
        int selectedPort;
        try{selectedPort=Integer.parseInt(port.getText().strip());if(selectedPort<1||selectedPort>65535)throw new NumberFormatException();}
        catch(NumberFormatException error){status("Cổng TCP phải là số từ 1 đến 65535.",true);port.requestFocusInWindow();return;}
        boolean selectedDemo=mode.getSelectedIndex()==1;setBusy(true);status("Đang mở cổng TCP…",false);
        new SwingWorker<ExamServer,Void>(){
            protected ExamServer doInBackground()throws Exception{ExamServer candidate=new ExamServer(selectedPort,selectedDemo,seconds,ServerWindow.this::appendLog);try{candidate.start();return candidate;}catch(Exception error){candidate.close();throw error;}}
            protected void done(){try{ExamServer started=get();if(disposed){closeAsync(started);return;}if(bankDialog!=null){bankDialog.dispose();bankDialog=null;}server=started;badge.setText(selectedDemo?"DEMO · ĐANG HOẠT ĐỘNG":"SQL SERVER · ĐANG HOẠT ĐỘNG");badge.setForeground(Theme.GOOD);sidebarState.setText("Đang lắng nghe · "+server.port());sidebarState.setForeground(Theme.GOOD);status("Đã mở cổng "+server.port()+(selectedDemo?" · DEMO chỉ lưu trong bộ nhớ.":" · Chờ Client gửi cấu hình SQL."),false);}catch(Exception error){if(disposed)return;server=null;badge.setText("CHƯA KHỞI ĐỘNG");badge.setForeground(Theme.BAD);status("Không mở được Server. Kiểm tra cổng có đang được ứng dụng khác dùng không.",true);Throwable cause=error.getCause()==null?error:error.getCause();appendLog("Khởi động thất bại: "+cause.getClass().getSimpleName());}finally{if(disposed)busy=false;else{setBusy(false);refresh();}}}
        }.execute();
    }
    private void stopServer(boolean closeWindow){
        if(busy)return;
        ExamServer current=server;
        if(current==null){if(closeWindow)dispose();return;}
        if(!current.isRunning()){if(closeWindow)dispose();return;}
        if(current.activeCount()>0&&!MarloModal.confirm(this,"Dừng Server","Có "+current.activeCount()+" thí sinh đang thi. Dừng Server sẽ đánh dấu các lượt này gián đoạn. Tiếp tục?","Dừng Server","Tiếp tục thi"))return;
        setBusy(true);status("Đang lưu trạng thái và đóng các kết nối…",false);
        new SwingWorker<Void,Void>(){protected Void doInBackground(){current.close();return null;}protected void done(){setBusy(false);badge.setText("ĐÃ DỪNG SERVER");badge.setForeground(Theme.MUTED);sidebarState.setText("Đang ngoại tuyến");sidebarState.setForeground(Theme.MUTED);status("Server đã dừng. Có thể xem lại bảng điểm của lần chạy vừa rồi.",false);refresh();if(closeWindow)dispose();}}.execute();
    }
    private void requestClose(){if(busy){status("Đang xử lý thay đổi trạng thái Server; chờ hoàn tất rồi đóng cửa sổ.",true);return;}stopServer(true);}
    private void setBusy(boolean value){busy=value;boolean running=server!=null&&server.isRunning();port.setEnabled(!value&&!running);mode.setEnabled(!value&&!running);start.setEnabled(!value&&!running);stop.setEnabled(!value&&running);notice.setEnabled(!value&&running);bank.setEnabled(!value&&server!=null);}
    private void status(String text,boolean error){inlineStatus.setText(text);inlineStatus.setForeground(error?Theme.BAD:Theme.MUTED);}
    private void appendLog(String text){
        if(!SwingUtilities.isEventDispatchThread()){SwingUtilities.invokeLater(()->appendLog(text));return;}
        if(disposed)return;
        log.append("["+LocalTime.now(ZoneId.of("Asia/Bangkok")).format(CLOCK)+"] "+text+"\n");
        try{int extra=log.getLineCount()-600;if(extra>0)log.getDocument().remove(0,log.getLineStartOffset(extra));}catch(javax.swing.text.BadLocationException ignored){}
        log.setCaretPosition(log.getDocument().getLength());
    }
    private void refresh(){
        ExamServer current=server;
        boolean running=current!=null&&current.isRunning();liveBadge.setText(running?"LIVE":"NGOẠI TUYẾN");liveBadge.setForeground(running?Theme.GOOD:Theme.MUTED);
        notice.setEnabled(!busy&&running);bank.setEnabled(!busy&&current!=null);
        if(currentPage==1){sectionNote.setText(current!=null&&current.isDemo()?"DEMO: bảng điểm chỉ nằm trong bộ nhớ của lần chạy này.":"Bảng điểm của lần chạy hiện tại; dữ liệu SQL được lưu trong CSDL.");resultCount.setToolTipText(sectionNote.getText());}
        countConnected.setText(Integer.toString(current==null?0:current.connectedCount()));countActive.setText(Integer.toString(current==null?0:current.activeCount()));countCompleted.setText(Integer.toString(current==null?0:current.completedCount()));
        List<String[]> connected=current==null?List.of():current.sessions();
        updateSessions(connected);List<ExamResult> finished=current==null?List.of():current.results();updateResults(finished);
        ((CardLayout)sessions.getLayout()).show(sessions,connected.isEmpty()?"EMPTY":"TABLE");updateResultCount();
    }
    private void updateSessions(List<String[]> rows){
        Object[][] values=new Object[rows.size()][5];for(int i=0;i<rows.size();i++){String[] r=rows.get(i);values[i]=new Object[]{r[0],r[1],r[2],stateName(r[3]),r[4]};}
        replaceIfChanged(sessionModel,values);
    }
    private void updateResults(List<ExamResult> rows){
        currentResults=List.copyOf(rows);
        Object[][] values=new Object[rows.size()][7];for(int i=0;i<rows.size();i++){ExamResult r=rows.get(i);values[i]=new Object[]{r.student().id(),r.student().fullName(),r.correct(),r.incorrect(),r.skipped(),r.score(),Instant.ofEpochMilli(r.finishedAt())};}
        replaceIfChanged(resultModel,values);
        updateResultCount();
    }
    private ExamResult findResultForRow(int modelRow){
        if(modelRow<0||modelRow>=resultModel.getRowCount())return null;
        Object idValue=resultModel.getValueAt(modelRow,0);
        Object timeValue=resultModel.getValueAt(modelRow,6);
        long finishedMillis=timeValue instanceof Instant instant?instant.toEpochMilli():-1L;
        for(ExamResult result:currentResults){
            if(result.student().id().equals(idValue)&&result.finishedAt()==finishedMillis)return result;
        }
        return modelRow<currentResults.size()?currentResults.get(modelRow):null;
    }
    private void openSelectedResult(){
        int viewRow=resultTable.getSelectedRow();
        if(viewRow<0){status("Chọn một kết quả trong bảng để xem chi tiết.",true);return;}
        ExamResult selected=findResultForRow(resultTable.convertRowIndexToModel(viewRow));
        if(selected==null){status("Không tìm thấy dữ liệu chi tiết cho dòng đã chọn.",true);return;}
        MarloModal.information(this,"Chi tiết bài thi — "+selected.student().id(),
                selected.student().fullName()+" · "+String.format(Locale.US,"%.1f",selected.score())+"/10 · "+selected.storageMode(),
                formatResultDetail(selected));
    }
    static String formatResultDetail(ExamResult result){
        StringBuilder sb=new StringBuilder();
        sb.append("Mã lượt: ").append(result.attemptId()).append('\n');
        sb.append("Thí sinh: ").append(result.student().fullName()).append(" (").append(result.student().id()).append(" · ").append(result.student().phone()).append(")\n");
        sb.append("Kết quả: ").append(result.correct()).append(" đúng · ").append(result.incorrect()).append(" sai · ").append(result.skipped()).append(" bỏ trống · Điểm ").append(String.format(Locale.US,"%.1f",result.score())).append("/10\n\n");
        if(result.reviews().isEmpty()){
            sb.append("Không có dữ liệu chi tiết câu hỏi.");
            return sb.toString();
        }
        for(vn.nhom9.quiz.common.Models.Review review:result.reviews()){
            String chosen=review.selected().isEmpty()?"Bỏ trống":review.selected();
            String verdict=review.correct()?"Đúng":(review.timedOut()?"Hết giờ":(review.selected().isEmpty()?"Bỏ trống":"Sai"));
            sb.append(String.format("Câu %02d [%s]: %s%n",review.number(),verdict,review.questionText()));
            sb.append("   Đã chọn: ").append(chosen).append(" | Đáp án đúng: ").append(review.correctAnswer()).append('\n');
        }
        return sb.toString().stripTrailing();
    }
    static String formatResultsCsv(List<ExamResult> rows){
        DateTimeFormatter fmt=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        ZoneId zone=ZoneId.of("Asia/Bangkok");
        StringBuilder sb=new StringBuilder("MaLuot,MaSV,HoTen,SDT,Dung,Sai,BoTrong,TongCau,Diem,CheDo,BatDau,KetThuc\r\n");
        for(ExamResult r:rows){
            sb.append(csvCell(r.attemptId())).append(',')
              .append(csvCell(r.student().id())).append(',')
              .append(csvCell(r.student().fullName())).append(',')
              .append(csvCell(r.student().phone())).append(',')
              .append(r.correct()).append(',')
              .append(r.incorrect()).append(',')
              .append(r.skipped()).append(',')
              .append(r.total()).append(',')
              .append(String.format(Locale.US,"%.1f",r.score())).append(',')
              .append(csvCell(r.storageMode())).append(',')
              .append(csvCell(Instant.ofEpochMilli(r.startedAt()).atZone(zone).format(fmt))).append(',')
              .append(csvCell(Instant.ofEpochMilli(r.finishedAt()).atZone(zone).format(fmt))).append("\r\n");
        }
        return sb.toString();
    }
    private static String csvCell(String value){
        if(value==null)return "";
        boolean quote=value.contains(",")||value.contains("\"")||value.contains("\n")||value.contains("\r");
        return quote?"\""+value.replace("\"","\"\"")+"\"":value;
    }
    private static void replaceIfChanged(DefaultTableModel model,Object[][] rows){
        boolean same=rows.length==model.getRowCount();if(same){outer:for(int i=0;i<rows.length;i++)for(int j=0;j<rows[i].length;j++)if(!java.util.Objects.equals(rows[i][j],model.getValueAt(i,j))){same=false;break outer;}}
        if(same)return;model.setRowCount(0);for(Object[] row:rows)model.addRow(row);
    }
    private static String stateName(String state){return switch(state){case "CONNECTED"->"Chờ cấu hình";case "DATABASE_READY"->"CSDL sẵn sàng";case "STUDENT_READY"->"Sẵn sàng thi";case "IN_PROGRESS"->"Đang làm bài";case "COMPLETED"->"Đã hoàn thành";case "INTERRUPTED"->"Gián đoạn";default->state;};}
    private void help(){MarloModal.information(this,"Hướng dẫn vận hành","Thiết lập máy chủ và theo dõi kỳ thi.","1. Chọn cổng TCP và chế độ, rồi khởi động Server.\n2. Client nhập địa chỉ máy này và cổng đã mở.\n3. Ở chế độ SQL Server, mỗi Client gửi cấu hình SQL riêng.\n4. Xem thí sinh, kết quả và nhật ký bằng menu bên trái.\n\nDEMO chỉ dùng bộ nhớ. Chế độ SQL chỉ xác nhận kết nối khi Client cấu hình thành công.\nChạy qua LAN cần cho phép cổng TCP của Java Server trong Firewall.");}
    private static JLabel dynamicLabel(String text,int size,Color color,boolean bold){JLabel label=new JLabel(text){@Override public Dimension getPreferredSize(){Dimension d=super.getPreferredSize();return new Dimension(d.width+6,d.height);}};label.setFont(Theme.font(size,bold?Font.BOLD:Font.PLAIN));label.setForeground(color);label.putClientProperty("dynamic",Boolean.TRUE);return label;}
    private static void reserveLabelSpace(Container root){for(Component child:root.getComponents()){if(child instanceof JLabel label){boolean dynamic=Boolean.TRUE.equals(label.getClientProperty("dynamic"));if(!dynamic){label.setBorder(BorderFactory.createCompoundBorder(label.getBorder(),new EmptyBorder(0,0,0,6)));Dimension preferred=label.getPreferredSize();label.setPreferredSize(new Dimension(preferred.width+6,preferred.height));if(root.getLayout() instanceof BoxLayout)label.setMaximumSize(new Dimension(Integer.MAX_VALUE,preferred.height));}}if(child instanceof Container container)reserveLabelSpace(container);}}
    public void replayAnimations(){MotionPanel.replayAll(getContentPane());navigation.replayPill();}
    public void finishAnimations(){MotionPanel.finishAll(getContentPane());navigation.finish();}
    private static void closeAsync(ExamServer current){if(current!=null)new SwingWorker<Void,Void>(){protected Void doInBackground(){current.close();return null;}}.execute();}
    @Override public void dispose(){if(disposed)return;disposed=true;if(bankDialog!=null)bankDialog.dispose();if(noticeDialog!=null)noticeDialog.dispose();MarloModal.dismiss(this);ThemeReveal.finish(this);refresher.stop();finishAnimations();closeAsync(server);super.dispose();}
    public static void main(String[] args)throws Exception{
        int port=5000,seconds=30,width=1320,height=880;boolean demo=false,dark=false,sizeSpecified=false;String screenshot=null;
        for(int i=0;i<args.length;i++)switch(args[i]){case "--port"->port=Integer.parseInt(args[++i]);case "--seconds"->seconds=Integer.parseInt(args[++i]);case "--demo"->demo=true;case "--dark"->dark=true;case "--screenshot"->screenshot=args[++i];case "--size"->{String[] size=args[++i].split("x");width=Integer.parseInt(size[0]);height=Integer.parseInt(size[1]);sizeSpecified=true;}default->throw new IllegalArgumentException("Tham số không hợp lệ: "+args[i]);}
        final int chosenPort=port,chosenSeconds=seconds,chosenWidth=width,chosenHeight=height;final boolean chosenDemo=demo,darkTheme=dark,resize=sizeSpecified;final String path=screenshot;
        SwingUtilities.invokeAndWait(()->{
            Theme.install();Theme.setDark(darkTheme);ServerWindow window=new ServerWindow(chosenPort,chosenDemo,chosenSeconds);if(resize)window.setSize(chosenWidth,chosenHeight);
            if(path==null){window.setVisible(true);SwingUtilities.invokeLater(window::startServer);return;}
            try{
                window.badge.setText("XEM TRƯỚC · NGOẠI TUYẾN");window.finishAnimations();window.status("Bản xem trước giao diện · Server chưa được khởi động.",false);window.getContentPane().setSize(window.getSize());
                for(int pass=0;pass<4;pass++)layout(window.getContentPane());
                BufferedImage image=new BufferedImage(window.getWidth(),window.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();window.getContentPane().printAll(g);g.dispose();Path target=Paths.get(path).toAbsolutePath();Files.createDirectories(target.getParent());ImageIO.write(image,"png",target.toFile());System.out.println("Screenshot: "+target);
            }catch(Exception error){throw new RuntimeException(error);}finally{window.dispose();}
        });
    }
    private static void layout(Container c){c.invalidate();c.doLayout();for(Component child:c.getComponents())if(child instanceof Container container)layout(container);}
}
