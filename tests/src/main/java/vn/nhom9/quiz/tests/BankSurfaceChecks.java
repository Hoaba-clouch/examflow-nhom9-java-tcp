package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.server.QuestionBankDialog;
import vn.nhom9.quiz.server.QuestionBankStore;
import vn.nhom9.quiz.ui.Theme;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Inspect actual native pixels after opening and saving; a null Border property is insufficient. */
public final class BankSurfaceChecks {
    private BankSurfaceChecks() { }
    public static void main(String[] args)throws Exception {
        Path evidence=Path.of(".build","bank-surface");Files.createDirectories(evidence);int passed=0;
        List<Boolean> themes=List.of(args).contains("--light-only")?List.of(false):
                List.of(args).contains("--dark-only")?List.of(true):List.of(false,true);
        for(boolean dark:themes){
            JFrame owner=edt(()->{Theme.install();Theme.setDark(dark);Theme.reducedMotion=false;
                JFrame frame=new JFrame("BankSurfaceChecks — QA DEMO, no SQL");frame.setContentPane(new JPanel());
                frame.setSize(1040,720);frame.setLocation(16,16);frame.setAlwaysOnTop(true);frame.setVisible(true);return frame;});
            QuestionBankStore store=new QuestionBankStore();
            QuestionBankDialog bank=edt(()->{QuestionBankDialog dialog=new QuestionBankDialog(owner,true,store);
                dialog.setAlwaysOnTop(true);dialog.setVisible(true);return dialog;});
            try {
                Robot robot=new Robot();robot.waitForIdle();robot.delay(750);
                edt(()->{named(bank,"bank-topic",JComboBox.class).getEditor().setItem("QA surface");
                    named(bank,"bank-question",JTextArea.class).setText("Câu hỏi kiểm thử bề mặt sau khi lưu.");
                    for(char key='A';key<='D';key++)named(bank,"bank-option-"+key,JTextArea.class).setText("Phương án "+key);
                    named(bank,"bank-save",JButton.class).doClick(0);return null;});
                for(int i=0;i<150&&store.list().size()!=31;i++)Thread.sleep(15);
                if(store.list().size()!=31)throw new AssertionError("QA DEMO save did not complete");
                robot.waitForIdle();robot.delay(100);
                Rectangle window=edt(()->new Rectangle(bank.getLocationOnScreen(),bank.getSize()));
                BufferedImage image=(BufferedImage)robot.createMultiResolutionScreenCapture(window).getResolutionVariants()
                        .stream().max(java.util.Comparator.comparingLong(value->(long)value.getWidth(null)*value.getHeight(null))).orElseThrow();
                Rectangle split=edt(()->{JSplitPane component=split(bank);
                    return SwingUtilities.convertRectangle(component.getParent(),component.getBounds(),bank.getContentPane());});
                double sx=image.getWidth()/(double)window.width,sy=image.getHeight()/(double)window.height;
                int x=(int)Math.round(split.x*sx),y=(int)Math.round(split.y*sy);
                int width=(int)Math.round(split.width*sx),height=(int)Math.round(split.height*sy),bad=0,sampled=0;
                for(int py=y;py<y+height;py++)for(int px=x;px<x+width;px++)
                    if(py-y<2||y+height-1-py<2||px-x<2||x+width-1-px<2){
                        Color pixel=new Color(image.getRGB(px,py));sampled++;
                        if(Math.min(distance(pixel,Theme.PANEL),distance(pixel,Theme.CARD))>80)bad++;
                    }
                String mode=dark?"dark":"light";ImageIO.write(image,"png",evidence.resolve("packaged-"+mode+".png").toFile());
                if(bad!=0)throw new AssertionError(mode+" has "+bad+" unexpected native perimeter pixels / "+sampled);
                passed++;System.out.println("PASS BANK SURFACE: "+mode+" after DEMO save; unexpected perimeter="+bad+" / "+sampled);
            }finally{edt(()->{bank.dispose();owner.dispose();Theme.reducedMotion=false;return null;});}
        }
        System.out.println("BANK SURFACE CHECKS: "+passed+" passed; native QA only, no SQL; evidence="+evidence.toAbsolutePath());
    }
    private static int distance(Color a,Color b){return Math.max(Math.abs(a.getRed()-b.getRed()),
            Math.max(Math.abs(a.getGreen()-b.getGreen()),Math.abs(a.getBlue()-b.getBlue())));}
    private static JSplitPane split(Container root){for(Component c:root.getComponents()){
        if(c instanceof JSplitPane pane)return pane;if(c instanceof Container child){JSplitPane found=split(child);if(found!=null)return found;}}
        return null;}
    private static <T extends Component>T named(Container root,String name,Class<T> type){for(Component c:root.getComponents()){
        if(name.equals(c.getName())&&type.isInstance(c))return type.cast(c);
        if(c instanceof Container child){T found=named(child,name,type);if(found!=null)return found;}}return null;}
    private static <T>T edt(Callable<T> action)throws Exception {AtomicReference<T> result=new AtomicReference<>();
        AtomicReference<Throwable> failure=new AtomicReference<>();SwingUtilities.invokeAndWait(()->{try{result.set(action.call());}catch(Throwable t){failure.set(t);}});
        if(failure.get() instanceof Exception e)throw e;if(failure.get() instanceof Error e)throw e;return result.get();}
}
