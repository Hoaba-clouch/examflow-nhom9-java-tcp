package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.server.ServerWindow;
import vn.nhom9.quiz.ui.MotionPanel;
import vn.nhom9.quiz.ui.Theme;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.MultiResolutionImage;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Actual-window responsive fixtures. Does not start a TCP listener or access SQL. */
public final class ServerResponsiveChecks {
    private static final Path EVIDENCE=Path.of(".build","server-responsive");
    private static int passed;
    private ServerResponsiveChecks() { }

    public static void main(String[] args)throws Exception {
        Files.createDirectories(EVIDENCE);
        boolean motionOnly=java.util.List.of(args).contains("--motion-only");
        Robot robot=new Robot();
        ServerWindow window=edt(()->{
            Theme.install();Theme.reducedMotion=true;
            ServerWindow frame=new ServerWindow(0,true,30);
            field(frame,"refresher",Timer.class).stop();
            frame.setTitle("ServerResponsiveChecks — test-owned window");
            frame.setAlwaysOnTop(true);frame.setLocation(0,0);frame.setVisible(true);frame.finishAnimations();
            return frame;
        });
        try {
            if(!motionOnly)for(boolean dark:new boolean[]{false,true})for(Dimension size:new Dimension[]{new Dimension(760,500),new Dimension(1040,720),new Dimension(1320,880)})for(int page:new int[]{0,1}) {
                String label=(dark?"dark":"light")+"-"+size.width+"x"+size.height+"-"+(page==1?"results":"sessions");
                edt(()->{
                    Theme.setDark(dark);Theme.applyTo(window.getContentPane());
                    window.setSize(size);field(window,"nav",JButton[].class)[page].doClick(0);
                    window.finishAnimations();window.validate();return null;
                });
                robot.waitForIdle();robot.delay(120);
                edt(()->{window.validate();assertLayout(window,label);return null;});
                JComponent controls=edt(()->field(window,"controlsCard",JComponent.class));
                edt(()->{((JViewport)field(window,"motion",MotionPanel.class).getParent()).setViewPosition(new Point());return null;});
                reveal(window,controls,robot);
                capture(window,robot,label+"-top.png");
                if(size.width==760) {
                    JComponent stats=edt(()->field(window,"statsRow",JComponent.class));
                    reveal(window,(JComponent)stats.getComponent(2),robot);
                    capture(window,robot,label+"-statistics.png");
                }
            }
            navigationMotion(window,robot);
        }finally {
            edt(()->{window.setAlwaysOnTop(false);window.dispose();Theme.setDark(false);Theme.reducedMotion=false;return null;});
        }
        System.out.println("SERVER RESPONSIVE: "+passed+" passed; native evidence="+EVIDENCE.toAbsolutePath());
    }

    private static void navigationMotion(ServerWindow window,Robot robot)throws Exception {
        edt(()->{window.setSize(1040,720);Theme.reducedMotion=true;field(window,"nav",JButton[].class)[0].doClick(0);window.validate();window.finishAnimations();return null;});
        robot.waitForIdle();
        for(int page:new int[]{1,2,0}) {
            edt(()->{Theme.reducedMotion=false;field(window,"nav",JButton[].class)[page].doClick(0);return null;});
            robot.waitForIdle();robot.delay(120);
            check(edt(()->field(window,"motion",MotionPanel.class).isAnimating()),"Page "+page+" retains entrance after responsive viewport layout settles");
            edt(()->{window.finishAnimations();return null;});
        }
    }

    private static void assertLayout(ServerWindow window,String label)throws Exception {
        JComponent controls=field(window,"controlsCard",JComponent.class),stats=field(window,"statsRow",JComponent.class);
        for(String name:new String[]{"port","mode","start","stop"}) {
            JComponent input=field(window,name,JComponent.class);
            Rectangle bounds=SwingUtilities.convertRectangle(input.getParent(),input.getBounds(),controls);
            check(new Rectangle(0,0,controls.getWidth(),controls.getHeight()).contains(bounds)&&input.getHeight()>=46,
                    label+" "+name+" retains its full input height inside the control card: "+bounds);
        }
        Rectangle previous=null;
        for(Component child:stats.getComponents()) {
            Rectangle bounds=child.getBounds();
            check(new Rectangle(0,0,stats.getWidth(),stats.getHeight()).contains(bounds),label+" statistic stays inside its parent: "+bounds);
            if(previous!=null)check(!previous.intersects(bounds),label+" statistics do not overlap");
            previous=bounds;
        }
        JComponent workspace=field(window,"workspaceCard",JComponent.class);
        Rectangle statistics=SwingUtilities.convertRectangle(stats.getParent(),stats.getBounds(),workspace.getParent());
        check(statistics.y+statistics.height<=workspace.getY(),label+" workspace starts after all statistics");
        if(stats.getWidth()<580)check(stats.getHeight()>=328,label+" stacked statistics reserve all three rows");
        else check(stats.getHeight()==(field(window,"currentPage",Integer.class)==1?68:112),label+" wide layout retains its established statistic height");
    }

    private static void reveal(ServerWindow window,JComponent target,Robot robot)throws Exception {
        edt(()->{target.scrollRectToVisible(new Rectangle(0,0,target.getWidth(),target.getHeight()));window.validate();return null;});
        robot.waitForIdle();robot.delay(70);
        check(edt(()->{
            JViewport viewport=(JViewport)SwingUtilities.getAncestorOfClass(JViewport.class,target);
            Rectangle bounds=SwingUtilities.convertRectangle(target.getParent(),target.getBounds(),viewport);
            return target.getHeight()>viewport.getHeight()?bounds.y<=0&&bounds.y+bounds.height>=viewport.getHeight():new Rectangle(0,0,viewport.getWidth(),viewport.getHeight()).contains(bounds);
        }),"Native scroll reaches "+target.getClass().getSimpleName());
    }

    private static void capture(ServerWindow window,Robot robot,String name)throws Exception {
        Rectangle bounds=edt(()->new Rectangle(window.getRootPane().getLocationOnScreen(),window.getRootPane().getSize()));
        Rectangle desktop=GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDefaultConfiguration().getBounds();
        Rectangle visible=bounds.intersection(desktop);
        if(!visible.equals(bounds))System.out.println("NATIVE CAPTURE CLIPPED TO DESKTOP: "+name+" window="+bounds+" desktop="+desktop);
        Toolkit.getDefaultToolkit().sync();
        MultiResolutionImage capture=robot.createMultiResolutionScreenCapture(visible);
        Image largest=capture.getResolutionVariants().stream().max(java.util.Comparator.comparingInt(i->i.getWidth(null)*i.getHeight(null))).orElseThrow();
        BufferedImage image=largest instanceof BufferedImage buffered?buffered:new BufferedImage(largest.getWidth(null),largest.getHeight(null),BufferedImage.TYPE_INT_RGB);
        if(image!=largest){Graphics g=image.getGraphics();g.drawImage(largest,0,0,null);g.dispose();}
        ImageIO.write(image,"png",EVIDENCE.resolve(name).toFile());
    }

    private static void check(boolean valid,String message){if(!valid)throw new AssertionError(message);passed++;System.out.println("PASS SERVER RESPONSIVE: "+message);}
    private static <T>T field(Object object,String name,Class<T> type)throws Exception{Field field=object.getClass().getDeclaredField(name);field.setAccessible(true);return type.cast(field.get(object));}
    private static <T>T edt(Callable<T> action)throws Exception{AtomicReference<T> value=new AtomicReference<>();AtomicReference<Throwable> failure=new AtomicReference<>();SwingUtilities.invokeAndWait(()->{try{value.set(action.call());}catch(Throwable error){failure.set(error);}});if(failure.get()!=null){Throwable error=failure.get();if(error instanceof Exception exception)throw exception;if(error instanceof Error exception)throw exception;throw new RuntimeException(error);}return value.get();}
}
