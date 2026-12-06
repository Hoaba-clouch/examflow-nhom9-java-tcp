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
    private final JPanel sessions=new JPanel(new CardLayout());
    private final JPanel results=new JPanel(new CardLayout());
    private final JPanel pages=new JPanel(new CardLayout());
    private final JTextArea log=new JTextArea();
    private final MotionPanel motion=new MotionPanel();
    private final javax.swing.Timer refresher;
    private final JButton[] nav=new JButton[3];
    private final NavRail navigation=new NavRail();
    private final JLabel liveBadge=dynamicLabel("NGOẠI TUYẾN",10,Theme.MUTED,true);
    private boolean busy,disposed;
    private int currentPage;
    private JCheckBox reducedMotionBox;
    private List<ExamResult> currentResults=List.of();
    private ActionButton detailButton,exportButton;
    private JTextField searchField;

    public ServerWindow(int initialPort,boolean demo,int seconds){
        super("ExamFlow — Máy chủ thi trắc nghiệm TCP | Nhóm 9 | Marlo 1.3.3");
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
        JPanel main=new JPanel(new BorderLayout(0,14));main.setOpaque(false);main.add(MotionPanel.wrap(topbar(),"topbar"),BorderLayout.NORTH);
        JPanel body=new JPanel(new BorderLayout(0,14));body.setOpaque(false);
        JPanel upper=Theme.column();upper.add(heading());upper.add(Box.createVerticalStrut(12));upper.add(controls());upper.add(Box.createVerticalStrut(12));upper.add(stats());
        body.add(upper,BorderLayout.NORTH);body.add(workspace(),BorderLayout.CENTER);body.add(footer(),BorderLayout.SOUTH);
        motion.add(body);JScrollPane bodyScroll=scroll(motion);bodyScroll.setOpaque(false);bodyScroll.getViewport().setOpaque(false);bodyScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        main.add(bodyScroll,BorderLayout.CENTER);root.add(main,BorderLayout.CENTER);setContentPane(root);
        start.addActionListener(e->startServer());stop.addActionListener(e->stopServer(false));stop.setEnabled(false);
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
        inside.add(navigation);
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
        RoundedPanel card=new RoundedPanel(Theme.CARD,22);card.setBorder(new EmptyBorder(14,20,12,20));
        JPanel body=new JPanel(new BorderLayout(0,11));body.setOpaque(false);
        JPanel row=new JPanel(new ResponsiveControlLayout());row.setOpaque(false);
        port.setPreferredSize(new Dimension(90,46));port.setDisabledTextColor(Theme.MUTED);mode.setPreferredSize(new Dimension(205,46));
        row.add(labeled("CỔNG TCP",port));row.add(labeled("NGUỒN DỮ LIỆU",mode));
        start.setPreferredSize(new Dimension(130,46));stop.setPreferredSize(new Dimension(125,46));row.add(labeled(" ",start));row.add(labeled(" ",stop));
        body.add(row,BorderLayout.NORTH);body.add(inlineStatus,BorderLayout.SOUTH);card.add(body);card.setMaximumSize(new Dimension(Integer.MAX_VALUE,Integer.MAX_VALUE));return card;
    }
    private static JPanel labeled(String text,JComponent input){JPanel p=new JPanel(new BorderLayout(0,7));p.setOpaque(false);JLabel label=Theme.label(text,10,Theme.MUTED,true);label.setLabelFor(input);p.add(label,BorderLayout.NORTH);p.add(input);return p;}
    private JComponent stats(){
        JPanel row=new JPanel(new AdaptiveStatsLayout());row.setOpaque(false);row.add(stat(countConnected,"Đang kết nối","Số Client hiện có",Theme.CARD));row.add(stat(countActive,"Đang làm bài",seconds+" giây cho mỗi câu",Theme.CARD));row.add(stat(countCompleted,"Đã hoàn thành","Trong lần chạy Server này",Theme.PEACH));row.setMaximumSize(new Dimension(Integer.MAX_VALUE,420));return row;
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
        public void addLayoutComponent(String name,Component component){}
        public void removeLayoutComponent(Component component){}
        public Dimension minimumLayoutSize(Container parent){return new Dimension(300,100);}
        public Dimension preferredLayoutSize(Container parent){
            Component[] children=parent.getComponents();int width=parent.getWidth()>0?parent.getWidth():900;
            boolean stacked=width<STACK_THRESHOLD;int height=0,count=0;
            for(Component child:children)if(child.isVisible()){int childHeight=child.getPreferredSize().height;height=stacked?height+childHeight:Math.max(height,childHeight);count++;}
            if(stacked&&count>1)height+=GAP*(count-1);
            return new Dimension(width,Math.max(100,height));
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
        RoundedPanel card=new RoundedPanel(Theme.CARD,22);card.setBorder(new EmptyBorder(18,20,16,20));JPanel head=new JPanel(new BorderLayout());head.setOpaque(false);
        JPanel titles=Theme.column();titles.add(sectionTitle);titles.add(Box.createVerticalStrut(5));titles.add(sectionNote);head.add(titles);head.add(liveBadge,BorderLayout.EAST);head.setBorder(new EmptyBorder(0,0,15,0));card.add(head,BorderLayout.NORTH);
        sessions.setOpaque(false);sessions.add(scroll(sessionTable),"TABLE");sessions.add(empty("Chưa có thí sinh kết nối","Khởi động Server, sau đó mở Client và nhập IP/cổng tương ứng."),"EMPTY");
        results.setOpaque(false);results.add(scroll(resultTable),"TABLE");results.add(empty("Kết quả sẽ xuất hiện tại đây","Khi một thí sinh hoàn tất 10 câu, Server sẽ cập nhật bảng điểm."),"EMPTY");
        searchField=Theme.compactField("","Tìm mã SV hoặc họ tên...");searchField.setPreferredSize(new Dimension(230,40));searchField.setMaximumSize(new Dimension(250,40));
        searchField.setToolTipText("Lọc theo Mã sinh viên hoặc Họ tên");
        searchField.getAccessibleContext().setAccessibleName("Tìm kiếm Mã sinh viên hoặc Họ tên");
        searchField.getDocument().addDocumentListener(new DocumentListener(){
            public void insertUpdate(DocumentEvent e){applyFilter();}
            public void removeUpdate(DocumentEvent e){applyFilter();}
            public void changedUpdate(DocumentEvent e){applyFilter();}
        });
        detailButton=ActionButton.secondary("Xem chi tiết");detailButton.setFont(Theme.font(11,Font.BOLD));detailButton.setPreferredSize(new Dimension(130,40));detailButton.setEnabled(false);detailButton.addActionListener(e->openSelectedResult());
        exportButton=ActionButton.secondary("Xuất CSV");exportButton.setFont(Theme.font(11,Font.BOLD));exportButton.setPreferredSize(new Dimension(115,40));exportButton.setEnabled(false);exportButton.addActionListener(e->exportResultsCsv());
        resultTable.getSelectionModel().addListSelectionListener(e->{if(!e.getValueIsAdjusting())updateResultButtons();});
        resultTable.addMouseListener(new MouseAdapter(){@Override public void mouseClicked(MouseEvent e){if(e.getClickCount()==2&&resultTable.getSelectedRow()>=0)openSelectedResult();}});
        JPanel resultActions=new JPanel(new BorderLayout(10,0));resultActions.setOpaque(false);
        JPanel filterGroup=Theme.row(8);filterGroup.add(Theme.label("Lọc nhanh:",11,Theme.MUTED,true));filterGroup.add(searchField);
        JPanel resultButtons=Theme.row(8);resultButtons.add(detailButton);resultButtons.add(exportButton);
        resultActions.add(filterGroup,BorderLayout.WEST);resultActions.add(resultButtons,BorderLayout.EAST);
        JPanel resultsPage=new JPanel(new BorderLayout(0,10));resultsPage.setOpaque(false);resultsPage.add(results,BorderLayout.CENTER);resultsPage.add(resultActions,BorderLayout.SOUTH);
        log.setEditable(false);log.setFont(new Font("Consolas",Font.PLAIN,12));log.setBackground(Theme.WELL);log.setForeground(Theme.INK);log.setLineWrap(true);log.setWrapStyleWord(true);log.setBorder(new EmptyBorder(14,14,14,14));
        JPanel logPage=new JPanel(new BorderLayout(0,10));logPage.setOpaque(false);logPage.add(scroll(log));ActionButton clear=ActionButton.secondary("Xóa nhật ký hiển thị");clear.setFont(Theme.font(11,Font.BOLD));clear.setPreferredSize(new Dimension(200,36));clear.addActionListener(e->log.setText(""));JPanel logActions=Theme.row(0);logActions.add(clear);logActions.add(Theme.label("  Không xóa dữ liệu bài thi.",11,Theme.MUTED,false));logPage.add(logActions,BorderLayout.SOUTH);
        pages.setOpaque(false);pages.add(sessions,"SESSIONS");pages.add(resultsPage,"RESULTS");pages.add(logPage,"LOG");card.add(pages);card.setMinimumSize(new Dimension(400,210));return card;
    }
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
        String[] titles={"Thí sinh đang kết nối","Kết quả đã hoàn thành","Nhật ký hoạt động"};String[] notes={"Danh sách được cập nhật trực tiếp từ Java Server.","Bảng điểm của lần chạy hiện tại; dữ liệu SQL vẫn được lưu trong CSDL.","Sự kiện kết nối và bài thi; không hiển thị mật khẩu SQL."};sectionTitle.setText(titles[selected]);sectionNote.setText(notes[selected]);
        navigation.select(selected);
        refresh();
    }
    public void startServer(){
        if(disposed||busy||(server!=null&&server.isRunning()))return;
        int selectedPort;
        try{selectedPort=Integer.parseInt(port.getText().strip());if(selectedPort<1||selectedPort>65535)throw new NumberFormatException();}
        catch(NumberFormatException error){status("Cổng TCP phải là số từ 1 đến 65535.",true);port.requestFocusInWindow();return;}
        boolean selectedDemo=mode.getSelectedIndex()==1;setBusy(true);status("Đang mở cổng TCP…",false);
        new SwingWorker<ExamServer,Void>(){
            protected ExamServer doInBackground()throws Exception{ExamServer candidate=new ExamServer(selectedPort,selectedDemo,seconds,ServerWindow.this::appendLog);try{candidate.start();return candidate;}catch(Exception error){candidate.close();throw error;}}
            protected void done(){try{ExamServer started=get();if(disposed){closeAsync(started);return;}server=started;badge.setText(selectedDemo?"DEMO · ĐANG HOẠT ĐỘNG":"SQL SERVER · ĐANG HOẠT ĐỘNG");badge.setForeground(Theme.GOOD);sidebarState.setText("Đang lắng nghe · "+server.port());sidebarState.setForeground(Theme.GOOD);status("Đã mở cổng "+server.port()+(selectedDemo?" · DEMO chỉ lưu trong bộ nhớ.":" · Chờ Client gửi cấu hình SQL."),false);}catch(Exception error){if(disposed)return;server=null;badge.setText("CHƯA KHỞI ĐỘNG");badge.setForeground(Theme.BAD);status("Không mở được Server. Kiểm tra cổng có đang được ứng dụng khác dùng không.",true);Throwable cause=error.getCause()==null?error:error.getCause();appendLog("Khởi động thất bại: "+cause.getClass().getSimpleName());}finally{if(disposed)busy=false;else{setBusy(false);refresh();}}}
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
    private void setBusy(boolean value){busy=value;boolean running=server!=null&&server.isRunning();port.setEnabled(!value&&!running);mode.setEnabled(!value&&!running);start.setEnabled(!value&&!running);stop.setEnabled(!value&&running);}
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
        if(currentPage==1)sectionNote.setText(current!=null&&current.isDemo()?"DEMO: bảng điểm chỉ nằm trong bộ nhớ của lần chạy này.":"Bảng điểm của lần chạy hiện tại; dữ liệu SQL được lưu trong CSDL.");
        countConnected.setText(Integer.toString(current==null?0:current.connectedCount()));countActive.setText(Integer.toString(current==null?0:current.activeCount()));countCompleted.setText(Integer.toString(current==null?0:current.completedCount()));
        List<String[]> connected=current==null?List.of():current.sessions();
        updateSessions(connected);List<ExamResult> finished=current==null?List.of():current.results();updateResults(finished);
        ((CardLayout)sessions.getLayout()).show(sessions,connected.isEmpty()?"EMPTY":"TABLE");((CardLayout)results.getLayout()).show(results,finished.isEmpty()?"EMPTY":"TABLE");
    }
    private void updateSessions(List<String[]> rows){
        Object[][] values=new Object[rows.size()][5];for(int i=0;i<rows.size();i++){String[] r=rows.get(i);values[i]=new Object[]{r[0],r[1],r[2],stateName(r[3]),r[4]};}
        replaceIfChanged(sessionModel,values);
    }
    private void updateResults(List<ExamResult> rows){
        currentResults=List.copyOf(rows);
        Object[][] values=new Object[rows.size()][7];for(int i=0;i<rows.size();i++){ExamResult r=rows.get(i);values[i]=new Object[]{r.student().id(),r.student().fullName(),r.correct(),r.incorrect(),r.skipped(),r.score(),Instant.ofEpochMilli(r.finishedAt())};}
        replaceIfChanged(resultModel,values);
        updateResultButtons();
    }
    private void applyFilter(){
        String query=searchField==null?"":searchField.getText().strip();
        RowFilter<DefaultTableModel,Integer> filter=query.isEmpty()?null:RowFilter.regexFilter("(?iu)"+Pattern.quote(query),0,1);
        if(resultTable.getRowSorter() instanceof TableRowSorter<?> sorter){
            @SuppressWarnings("unchecked") TableRowSorter<DefaultTableModel> typed=(TableRowSorter<DefaultTableModel>)sorter;
            typed.setRowFilter(filter);
        }
        updateResultButtons();
    }
    private void updateResultButtons(){
        if(exportButton!=null)exportButton.setEnabled(!currentResults.isEmpty());
        if(detailButton!=null){
            int viewRow=resultTable.getSelectedRow();
            detailButton.setEnabled(viewRow>=0&&findResultForRow(resultTable.convertRowIndexToModel(viewRow))!=null);
        }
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
    private void exportResultsCsv(){
        if(currentResults.isEmpty()){status("Chưa có kết quả để xuất CSV.",true);return;}
        JFileChooser chooser=new JFileChooser();
        chooser.setDialogTitle("Xuất bảng điểm ExamFlow (CSV)");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV (*.csv)","csv"));
        String stamp=LocalDateTime.now(ZoneId.of("Asia/Bangkok")).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        chooser.setSelectedFile(new java.io.File("ExamFlow-KetQua-"+stamp+".csv"));
        if(chooser.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION)return;
        Path path=chooser.getSelectedFile().toPath();
        if(!path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".csv"))
            path=path.resolveSibling(path.getFileName()+".csv");
        try{
            byte[] content=("\uFEFF"+formatResultsCsv(currentResults)).getBytes(StandardCharsets.UTF_8);
            Files.write(path,content);
            status("Đã xuất "+currentResults.size()+" kết quả ra "+path.getFileName(),false);
        }catch(IOException error){
            status("Không thể ghi file CSV: "+error.getMessage(),true);
        }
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
    @Override public void dispose(){if(disposed)return;disposed=true;MarloModal.dismiss(this);ThemeReveal.finish(this);refresher.stop();finishAnimations();closeAsync(server);super.dispose();}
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
