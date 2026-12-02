package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.server.ServerWindow;
import vn.nhom9.quiz.ui.SourceComboBox;
import vn.nhom9.quiz.ui.Theme;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** UI-only fixtures: no TCP exam, JDBC connection or real student data is involved. */
public final class ServerControlStyleChecks {
    private static final Path EVIDENCE=Path.of(".build","server-controls");
    private static int passed;
    private ServerControlStyleChecks() { }

    public static void main(String[] args)throws Exception {
        boolean logicOnly=java.util.Arrays.asList(args).contains("--logic-only");
        boolean nativeOnly=java.util.Arrays.asList(args).contains("--native-only");
        Files.createDirectories(EVIDENCE);
        ServerWindow window=edt(()->{
            Theme.install();Theme.setDark(false);Theme.reducedMotion=true;
            ServerWindow frame=new ServerWindow(0,true,30);
            frame.setTitle("ServerControlStyleChecks — test-owned window");
            frame.setSize(1200,800);frame.setLocation(40,30);
            field(frame,"refresher",Timer.class).stop();frame.finishAnimations();
            return frame;
        });
        try {
            edt(()->{fixtures(window);if(!nativeOnly){assertTable(window);assertCombo(window);}return null;});
            for(boolean dark:new boolean[]{false,true}) {
                edt(()->{Theme.setDark(dark);Theme.applyTo(window.getContentPane());if(!nativeOnly)assertRenderers(window,dark);return null;});
                if(!logicOnly)nativeChecks(window,new Robot(),dark);
            }
        }finally {
            edt(()->{window.setAlwaysOnTop(false);window.dispose();Theme.setDark(false);Theme.reducedMotion=false;return null;});
        }
        System.out.println("SERVER CONTROL STYLE: "+passed+" passed; "+(logicOnly?"logic-only; native screenshots not run":"native evidence="+EVIDENCE.toAbsolutePath()));
    }

    private static void fixtures(ServerWindow window)throws Exception {
        field(window,"nav",JButton[].class)[1].doClick(0);window.finishAnimations();
        DefaultTableModel model=field(window,"resultModel",DefaultTableModel.class);
        model.addRow(new Object[]{"QA-001","QA · Kiểm tra hiển thị",2,7,1,2.0,Instant.parse("2026-01-31T10:00:00Z")});
        model.addRow(new Object[]{"QA-002","QA · Kết quả thử nghiệm",10,0,0,10.0,Instant.parse("2026-02-01T10:00:00Z")});
        model.addRow(new Object[]{"QA-003","<html>QA · Văn bản nguyên dạng",8,1,1,8.0,Instant.parse("2026-02-02T10:00:00Z")});
        field(window,"resultTable",JTable.class).getRowSorter().setSortKeys(java.util.List.of(new RowSorter.SortKey(6,SortOrder.ASCENDING)));
        JPanel results=field(window,"results",JPanel.class);((CardLayout)results.getLayout()).show(results,"TABLE");
    }

    private static void assertTable(ServerWindow window)throws Exception {
        JTable table=field(window,"resultTable",JTable.class);
        check(!table.getShowHorizontalLines()&&!table.getShowVerticalLines(),"Results keep a quiet table surface without grid lines");
        check(table.getModel().getColumnClass(5)==Double.class&&table.getModel().getColumnClass(6)==Instant.class,
                "Score and completion columns retain typed values");
        table.getRowSorter().toggleSortOrder(5);
        check(table.getValueAt(0,5).equals(2.0)&&table.getValueAt(2,5).equals(10.0),"Score pills sort numerically, including 10.0");
        table.getRowSorter().toggleSortOrder(6);
        check(table.getValueAt(0,6).equals(Instant.parse("2026-01-31T10:00:00Z")),"Completion dates sort chronologically across month boundaries");
        table.setRowSelectionInterval(1,1);
        check(table.getSelectedRow()==1,"Native row selection survives sorting");
        check(table.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT).get(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN,0))!=null,
                "Table retains native keyboard navigation");
        table.clearSelection();
        check(table.getTableHeader().getDefaultRenderer().getTableCellRendererComponent(table,"Hoàn tất",false,false,-1,6) instanceof JLabel label&&label.getIcon()!=null,
                "The sorted header keeps a visible sort indicator");
    }

    @SuppressWarnings("unchecked")
    private static void assertCombo(ServerWindow window)throws Exception {
        JComboBox<?> combo=field(window,"mode",JComboBox.class);
        check(combo instanceof SourceComboBox&&combo.getPreferredSize().height==46,"Source selector uses the rounded input size");
        check(combo.getItemCount()==2&&combo.getSelectedIndex()==1,"SQL and DEMO source choices retain their model and selected value");
        check(combo.getActionMap().get("selectNext")!=null&&combo.getActionMap().get("hidePopup")!=null,
                "Source selector retains native popup and keyboard actions");
        combo.setEnabled(false);
        JLabel label=(JLabel)((ListCellRenderer)combo.getRenderer()).getListCellRendererComponent(new JList<>(),combo.getSelectedItem(),-1,false,false);
        check(!combo.isEnabled()&&label.getForeground().getRGB()==Theme.MUTED.getRGB(),"Disabled source text uses the readable muted theme role");
        combo.setEnabled(true);
        Object nativeDelegate=UIManager.get("ComboBoxUI");
        SourceComboBox independent=new SourceComboBox("QA source");independent.updateUI();
        check(java.util.Objects.equals(nativeDelegate,UIManager.get("ComboBoxUI")),"Custom combo construction does not alter the global look and feel");
    }

    private static void assertRenderers(ServerWindow window,boolean dark)throws Exception {
        JTable table=field(window,"resultTable",JTable.class);String mode=dark?"Dark":"Light";
        for(int column=2;column<7;column++) {
            JLabel cell=(JLabel)table.prepareRenderer(table.getCellRenderer(0,column),0,column);
            check(cell.getHorizontalAlignment()==SwingConstants.CENTER,mode+" count, score and date column "+column+" has consistent centered alignment");
        }
        JLabel score=(JLabel)table.prepareRenderer(table.getCellRenderer(0,5),0,5);
        check(score.getText().equals("2.0")&&score.getFont().getSize2D()>=14,mode+" score keeps one decimal and a distinct native-size font");
        JLabel date=(JLabel)table.prepareRenderer(table.getCellRenderer(0,6),0,6);
        check(date.getText().equals("31/01 17:00:00"),mode+" completion time keeps the Bangkok display format");
        JLabel literal=(JLabel)table.prepareRenderer(table.getCellRenderer(2,1),2,1);
        check(Boolean.TRUE.equals(literal.getClientProperty("html.disable"))&&literal.getText().startsWith("<html>"),mode+" student content remains literal text");
        JComboBox<?> combo=field(window,"mode",JComboBox.class);
        Component arrow=java.util.Arrays.stream(combo.getComponents()).filter(component->"source-chevron".equals(component.getName())).findFirst().orElseThrow();
        check(arrow instanceof JButton button&&!button.isContentAreaFilled()&&!button.isBorderPainted(),mode+" chevron has no rectangular Metal button chrome");
        table.getTableHeader().setSize(730,40);table.getTableHeader().doLayout();
        BufferedImage header=new BufferedImage(730,40,BufferedImage.TYPE_INT_RGB);Graphics2D g=header.createGraphics();
        g.setColor(Theme.CARD);g.fillRect(0,0,730,40);table.getTableHeader().paint(g);g.dispose();
        int boundary=0;
        for(int column=0;column<table.getColumnCount()-1;column++) {
            boundary+=table.getColumnModel().getColumn(column).getWidth();
            if(boundary>8&&boundary<722)check(distance(new Color(header.getRGB(boundary,3)),Theme.WELL)<12,
                    mode+" header boundary "+column+" has no bright vertical bevel");
        }
    }

    private static void nativeChecks(ServerWindow window,Robot robot,boolean dark)throws Exception {
        String mode=dark?"dark":"light";
        edt(()->{window.setAlwaysOnTop(true);window.setVisible(true);window.toFront();window.finishAnimations();field(window,"mode",JComboBox.class).requestFocusInWindow();return null;});
        robot.waitForIdle();robot.delay(160);
        check(edt(()->KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow()==window),mode+" native tests own the active window");
        capture(window,robot,mode+"-results.png");
        edt(()->{JComboBox<?> combo=field(window,"mode",JComboBox.class);combo.setSelectedIndex(0);combo.requestFocusInWindow();combo.showPopup();return null;});
        robot.waitForIdle();robot.delay(100);
        check(edt(()->field(window,"mode",JComboBox.class).isPopupVisible()),mode+" source popup opens through its native delegate");
        capture(window,robot,mode+"-source-popup.png");
        key(robot,KeyEvent.VK_DOWN);key(robot,KeyEvent.VK_ENTER);
        check(edt(()->{JComboBox<?> combo=field(window,"mode",JComboBox.class);return !combo.isPopupVisible()&&combo.getSelectedIndex()==1;}),
                mode+" Down and Enter choose DEMO and close the popup");
        edt(()->{field(window,"mode",JComboBox.class).showPopup();return null;});robot.waitForIdle();key(robot,KeyEvent.VK_ESCAPE);
        check(edt(()->!field(window,"mode",JComboBox.class).isPopupVisible()),mode+" Escape closes the source popup");
        edt(()->{field(window,"mode",JComboBox.class).setEnabled(false);return null;});robot.waitForIdle();robot.delay(60);
        capture(window,robot,mode+"-source-disabled.png");
        edt(()->{field(window,"mode",JComboBox.class).setEnabled(true);return null;});
    }

    private static void key(Robot robot,int code) {robot.keyPress(code);robot.keyRelease(code);robot.waitForIdle();robot.delay(60);}
    private static void capture(ServerWindow window,Robot robot,String name)throws Exception {
        Rectangle bounds=edt(()->new Rectangle(window.getContentPane().getLocationOnScreen(),window.getContentPane().getSize()));
        var capture=robot.createMultiResolutionScreenCapture(bounds);
        Image largest=capture.getResolutionVariants().stream().max(java.util.Comparator.comparingLong(image->(long)image.getWidth(null)*image.getHeight(null))).orElseThrow();
        BufferedImage image=largest instanceof BufferedImage buffered?buffered:new BufferedImage(largest.getWidth(null),largest.getHeight(null),BufferedImage.TYPE_INT_RGB);
        if(image!=largest){Graphics graphics=image.getGraphics();graphics.drawImage(largest,0,0,null);graphics.dispose();}
        ImageIO.write(image,"png",EVIDENCE.resolve(name).toFile());
    }
    private static int distance(Color a,Color b) {return Math.abs(a.getRed()-b.getRed())+Math.abs(a.getGreen()-b.getGreen())+Math.abs(a.getBlue()-b.getBlue());}
    private static void check(boolean okay,String message) {if(!okay)throw new AssertionError(message);passed++;System.out.println("PASS SERVER CONTROLS: "+message);}
    private static <T>T field(Object target,String name,Class<T> type)throws Exception {Field field=target.getClass().getDeclaredField(name);field.setAccessible(true);return type.cast(field.get(target));}
    private static <T>T edt(Callable<T> action)throws Exception {
        AtomicReference<T> value=new AtomicReference<>();AtomicReference<Throwable> failure=new AtomicReference<>();
        SwingUtilities.invokeAndWait(()->{try{value.set(action.call());}catch(Throwable error){failure.set(error);}});
        if(failure.get() instanceof Exception error)throw error;if(failure.get() instanceof Error error)throw error;return value.get();
    }
}
