package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.ui.NavRail;
import vn.nhom9.quiz.ui.Theme;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Verifies actual painted liquid-pill frames and navigation lifecycle. */
public final class NavRailChecks {
    private static int passed;
    public static void main(String[] args)throws Exception{
        AtomicReference<NavRail> ref=new AtomicReference<>();
        JFrame frame=edt(()->{Theme.install();Theme.reducedMotion=false;NavRail rail=new NavRail();
            rail.addAction("Thí sinh trực tuyến","users",()->{});rail.addAction("Kết quả bài thi","result",()->{});rail.addAction("Nhật ký hoạt động","activity",()->{});
            JPanel shell=new JPanel(new BorderLayout());shell.setBackground(Theme.CARD);shell.add(rail,BorderLayout.NORTH);
            JFrame f=new JFrame("NavRailChecks — test-owned");f.setContentPane(shell);f.setSize(260,240);f.setLocation(-5000,-5000);rail.select(0);f.setVisible(true);ref.set(rail);return f;});
        NavRail rail=ref.get();Path dir=Path.of(".build","motion-evidence","navbar");Files.createDirectories(dir);
        try{
            edt(()->{rail.select(2);return null;});
            Thread.sleep(140);
            Rectangle2D middle=edt(rail::getIndicatorBounds);
            check(middle.getHeight()>NavRail.ITEM_HEIGHT+20,"The shared pill stretches between rows while its leading edge arrives first");
            check(middle.getY()<2*(NavRail.ITEM_HEIGHT+NavRail.GAP),"Trailing edge remains in motion instead of snapping to the selected row");
            ImageIO.write(edt(()->capture(rail)),"png",dir.resolve("stretch-middle.png").toFile());
            Thread.sleep(560);
            Rectangle2D last=edt(rail::getIndicatorBounds);
            check(Math.abs(last.getY()-92)<.01&&Math.abs(last.getHeight()-44)<.01&&!edt(rail::isAnimating),"The550ms tween settles on the exact44px row with2px gap");
            ImageIO.write(edt(()->capture(rail)),"png",dir.resolve("stretch-final.png").toFile());
            edt(()->{rail.select(0);return null;});Thread.sleep(90);edt(()->{rail.select(1);return null;});Thread.sleep(650);
            check(edt(rail::getSelectedIndex)==1&&Math.abs(edt(rail::getIndicatorBounds).getY()-46)<.01,"Rapid selection continues from the live shape and finishes at the newest target");
            edt(()->{Theme.reducedMotion=true;rail.select(2);return null;});
            check(!edt(rail::isAnimating)&&Math.abs(edt(rail::getIndicatorBounds).getY()-92)<.01,"Reduced motion immediately paints the selected row");
            edt(()->{Theme.reducedMotion=false;rail.replayPill();return null;});
            check(edt(rail::isAnimating),"The explicit replay button can restart the sidebar entrance");
            edt(()->{frame.dispose();return null;});
            check(!edt(rail::isAnimating),"Disposal stops the navbar timer");
            System.out.println("NAVBAR CHECKS PASSED: "+passed);
        }finally{edt(()->{frame.dispose();Theme.reducedMotion=false;return null;});}
    }
    private static BufferedImage capture(JComponent c){BufferedImage image=new BufferedImage(c.getWidth(),c.getHeight(),BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();g.setColor(Theme.CARD);g.fillRect(0,0,c.getWidth(),c.getHeight());c.printAll(g);g.dispose();return image;}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);System.out.println("PASS NAV "+(++passed)+": "+message);}
    private static <T>T edt(Callable<T> call)throws Exception{AtomicReference<T>result=new AtomicReference<>();AtomicReference<Exception>error=new AtomicReference<>();SwingUtilities.invokeAndWait(()->{try{result.set(call.call());}catch(Exception e){error.set(e);}});if(error.get()!=null)throw error.get();return result.get();}
}
