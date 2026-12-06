package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.server.QuestionBankDialog;
import vn.nhom9.quiz.server.QuestionBankStore;
import vn.nhom9.quiz.server.ServerWindow;
import vn.nhom9.quiz.ui.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicReference;

/** Test-owned native editor only. Uses a DEMO bank, never SQL or user application processes. */
public final class BankModalChecks {
    private static final Path EVIDENCE=Path.of(".build","bank-modal-evidence");
    private static int passed;
    private static final class PaintManager extends RepaintManager {
        int nested;
        private void record(Component c){if(c instanceof RoundedPanel)nested++;}
        @Override public Image getOffscreenBuffer(Component c,int w,int h){record(c);return super.getOffscreenBuffer(c,w,h);}
        @Override public Image getVolatileOffscreenBuffer(Component c,int w,int h){record(c);return super.getVolatileOffscreenBuffer(c,w,h);}
    }
    public static void main(String[] args)throws Exception {
        if(List.of(args).contains("--alpha-only")){alphaCheck();System.out.println("BANK MODAL ALPHA: "+passed+" passed; offscreen only");return;}
        if(List.of(args).contains("--minimum-only")||List.of(args).contains("--minimum-finish")){minimumSmoke(List.of(args).contains("--minimum-finish"));System.out.println("BANK MODAL MINIMUM: "+passed+" passed; native QA only, no SQL");return;}
        Files.createDirectories(EVIDENCE);Robot robot=new Robot();
        RepaintManager old=edt(()->RepaintManager.currentManager((Component)null));PaintManager paints=new PaintManager();
        ServerWindow owner=edt(()->{Theme.install();Theme.setDark(false);Theme.reducedMotion=true;RepaintManager.setCurrentManager(paints);paints.setDoubleBufferingEnabled(true);ServerWindow frame=new ServerWindow(0,true,30);frame.setTitle("BankModalChecks — QA, no SQL/TCP exam");frame.setSize(1240,800);frame.setLocation(12,12);field(frame,"refresher",Timer.class).stop();frame.setAlwaysOnTop(true);frame.setVisible(true);frame.finishAnimations();Theme.reducedMotion=false;return frame;});
        try {
            for(boolean dark:List.of(false,true))checkTheme(owner,robot,dark,paints);
            reducedAndDisposal(owner);
        }finally{edt(()->{owner.setAlwaysOnTop(false);owner.dispose();Theme.setDark(false);Theme.reducedMotion=false;RepaintManager.setCurrentManager(old);return null;});}
        check(edt(()->!owner.isDisplayable()),"Only the QA owner is disposed at completion");
        System.out.println("BANK MODAL CHECKS: "+passed+" passed; native DEMO UI, no SQL persistence; evidence="+EVIDENCE.toAbsolutePath());
    }
    private static void alphaCheck()throws Exception {
        edt(()->{
            Theme.install();Theme.setDark(false);JFrame owner=new JFrame("BankModalAlpha — hidden QA");owner.setSize(500,400);owner.doLayout();owner.getRootPane().doLayout();
            JDialog dialog=new JDialog(owner);JPanel card=new JPanel();MarloDialogShell shell=new MarloDialogShell(dialog,owner,card,new Dimension(200,140),()->{});
            try{
                card.setBounds(30,30,200,140);BufferedImage snapshot=MotionRendering.capture(card,BufferedImage.TYPE_INT_RGB,g->{g.setColor(Theme.PANEL);g.fillRect(0,0,200,140);});
                set(shell,"snapshot",snapshot);set(shell,"scale",1d);set(shell,"opacity",.5d);set(shell,"openingStarted",true);
                BufferedImage actual=new BufferedImage(300,220,BufferedImage.TYPE_INT_RGB);Graphics2D g=actual.createGraphics();g.setColor(Color.BLACK);g.fillRect(0,0,300,220);
                Object backdrop=field(shell,"backdrop",Object.class);Method paint=backdrop.getClass().getDeclaredMethod("paintChildren",Graphics.class);paint.setAccessible(true);paint.invoke(backdrop,g);g.dispose();
                BufferedImage reference=new BufferedImage(1,1,BufferedImage.TYPE_INT_RGB);Graphics2D expected=reference.createGraphics();expected.setColor(Color.BLACK);expected.fillRect(0,0,1,1);expected.setComposite(AlphaComposite.SrcOver.derive(.5f));expected.setColor(Theme.PANEL);expected.fillRect(0,0,1,1);expected.dispose();
                Color pixel=new Color(actual.getRGB(80,90)),single=new Color(reference.getRGB(0,0));
                check(Math.abs(pixel.getRed()-single.getRed())<=1&&Math.abs(pixel.getGreen()-single.getGreen())<=1&&Math.abs(pixel.getBlue()-single.getBlue())<=1,
                        "Native snapshot at opacity0.5 composites exactly once (actual="+pixel+", expected="+single+")");
            }finally{shell.dispose();dialog.dispose();owner.dispose();}
            return null;
        });
    }
    private static void minimumSmoke(boolean finishOnly)throws Exception {
        Files.createDirectories(EVIDENCE);Robot robot=new Robot();
        JFrame owner=edt(()->{Theme.install();Theme.reducedMotion=false;JFrame frame=new JFrame("BankMinimum — QA only");frame.setContentPane(new JPanel());frame.setSize(1040,720);frame.setLocation(16,16);frame.setAlwaysOnTop(true);frame.setVisible(true);return frame;});
        try{
            for(boolean dark:List.of(false,true)){
                String mode=dark?"dark":"light";
                QuestionBankDialog bank=edt(()->{Theme.setDark(dark);QuestionBankDialog dialog=new QuestionBankDialog(owner,true,new QuestionBankStore());dialog.setAlwaysOnTop(true);dialog.setVisible(true);return dialog;});
                MarloDialogShell shell=edt(()->field(bank,"shell",MarloDialogShell.class));
                try{
                    await(()->!shell.isAnimating()&&!field(bank,"busy",Boolean.class));
                    if(!finishOnly||dark){
                        check(edt(()->{JComponent card=field(shell,"card",JComponent.class);return card.getX()>=19&&card.getY()>=19&&card.getX()+card.getWidth()<=bank.getWidth()-19&&card.getY()+card.getHeight()<=bank.getHeight()-19;}),mode+" 1040x720 card fits in owner overlay");
                        check(edt(()->{JButton close=named(bank,"bank-close",JButton.class),save=named(bank,"bank-save",JButton.class);Rectangle a=SwingUtilities.convertRectangle(close.getParent(),close.getBounds(),bank.getContentPane()),b=SwingUtilities.convertRectangle(save.getParent(),save.getBounds(),bank.getContentPane());return a.y>=0&&a.y+a.height<=bank.getHeight()&&b.y>=0&&b.y+b.height<=bank.getHeight()&&save.isEnabled();}),mode+" 1040x720 save and close remain reachable");
                    }
                    JTextArea wording=edt(()->named(bank,"bank-question",JTextArea.class));click(robot,wording);
                    await(()->KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner()==wording);
                    robot.keyPress(java.awt.event.KeyEvent.VK_Q);robot.keyRelease(java.awt.event.KeyEvent.VK_Q);robot.waitForIdle();
                    check(edt(()->wording.getText().equalsIgnoreCase("q")),mode+" real mouse focus and keyboard typing reach the native editor after opening");
                    edt(()->{named(bank,"bank-topic",JComboBox.class).getEditor().setItem("QA modal "+mode);wording.append(" · Câu hỏi DEMO kiểm thử tương tác.");for(char letter='A';letter<='D';letter++)named(bank,"bank-option-"+letter,JTextArea.class).setText("Phương án "+letter);return null;});
                    click(robot,edt(()->named(bank,"bank-save",JButton.class)));
                    await(()->!field(bank,"busy",Boolean.class)&&field(bank,"store",QuestionBankStore.class).list().size()==31);
                    check(edt(()->field(bank,"editingId",Integer.class)>0&&!field(bank,"dirty",Boolean.class)),mode+" real mouse save adds one DEMO question and clears draft state");
                    capture(bank,robot,mode+"-minimum-open.png");
                    Rectangle closingBounds=edt(()->new Rectangle(bank.getLocationOnScreen(),bank.getSize()));
                    edt(()->{named(bank,"bank-close",JButton.class).doClick(0);return null;});if(!finishOnly||dark)check(edt(()->bank.isDisplayable()&&shell.isClosing()),mode+" minimum exit has a real live closing phase");
                    capture(closingBounds,robot,mode+"-minimum-closing.png");await(()->!bank.isDisplayable()&&owner.isEnabled());
                }finally{edt(()->{bank.dispose();return null;});}
            }
        }finally{edt(()->{owner.dispose();Theme.setDark(false);Theme.reducedMotion=false;return null;});}
    }
    private static void checkTheme(ServerWindow owner,Robot robot,boolean dark,PaintManager paints)throws Exception {
        String mode=dark?"dark":"light";
        edt(()->{Theme.setDark(dark);Theme.applyTo(owner.getContentPane());return null;});
        QuestionBankDialog bank=edt(()->{QuestionBankDialog dialog=new QuestionBankDialog(owner,true,new QuestionBankStore());dialog.setAlwaysOnTop(true);dialog.setVisible(true);return dialog;});
        MarloDialogShell shell=edt(()->field(bank,"shell",MarloDialogShell.class));
        try {
            await(()->!owner.isEnabled()&&field(shell,"openingStarted",Boolean.class));
            check(edt(()->bank.isUndecorated()&&!owner.isEnabled()),mode+" bank has no native title bar and blocks owner interaction");
            boolean intermediate=false;int pictures=0;
            for(int i=0;i<9;i++){
                double p=edt(shell::progress);intermediate|=p>0&&p<.999;
                if(edt(shell::isAnimating)){capture(bank,robot,mode+"-opening-"+pictures+++".png");}else break;
            }
            check(intermediate,mode+" opening has a real intermediate opacity before the 500ms settle");
            await(()->!shell.isAnimating()&&!field(bank,"busy",Boolean.class));
            check(edt(()->named(bank,"bank-table",JTable.class).getRowCount()==30&&named(bank,"bank-save",JButton.class).isEnabled()),mode+" asynchronous DEMO bank loads and editor remains usable");
            check(edt(()->{JComponent card=field(shell,"card",JComponent.class);return card.getX()>=19&&card.getY()>=19&&card.getX()+card.getWidth()<=bank.getWidth()-19&&card.getY()+card.getHeight()<=bank.getHeight()-19;}),mode+" rounded card fits entirely within owner overlay");
            capture(bank,robot,mode+"-bank-open.png");
            // Capture the actual native-sized editor surface using the same guarded paint path.
            edt(()->{JComponent card=field(shell,"card",JComponent.class);int before=paints.nested;BufferedImage nativeImage=MotionRendering.capture(card,BufferedImage.TYPE_INT_RGB,g->MotionRendering.paintLive(card,g));double scale=card.getGraphicsConfiguration().getDefaultTransform().getScaleX();check(nativeImage.getWidth()==(int)Math.ceil(card.getWidth()*scale),mode+" card capture uses its real monitor DPI");check(paints.nested==before,mode+" native editor capture requests no nested Swing card buffers");return null;});
            edt(()->{named(bank,"bank-close",JButton.class).doClick(0);return null;});
            check(edt(()->bank.isDisplayable()&&shell.isClosing()&&!owner.isEnabled()),mode+" close waits for exit animation while owner stays blocked");
            capture(bank,robot,mode+"-bank-closing.png");
            await(()->!bank.isDisplayable()&&owner.isEnabled());
            await(()->field(bank,"io",ExecutorService.class).isTerminated());
            check(edt(()->!field(shell,"animator",Timer.class).isRunning()&&field(bank,"closed",Boolean.class)),mode+" close stops timeline and serial admin worker releases resources");
        }finally{edt(()->{bank.dispose();return null;});}
        sqlChild(owner,robot,dark);
    }
    private static void sqlChild(ServerWindow owner,Robot robot,boolean dark)throws Exception {
        Theme.reducedMotion=true;
        QuestionBankDialog bank=edt(()->{QuestionBankDialog dialog=new QuestionBankDialog(owner,false,new QuestionBankStore());dialog.setAlwaysOnTop(true);dialog.setVisible(true);return dialog;});
        try {
            SwingUtilities.invokeLater(()->{try{invoke(bank,"configureSql");}catch(Exception e){throw new RuntimeException(e);}});
            AtomicReference<JDialog> child=new AtomicReference<>();
            await(()->{for(Window window:bank.getOwnedWindows())if(window instanceof JDialog dialog&&"bank-sql-dialog".equals(dialog.getName())&&dialog.isShowing()){child.set(dialog);return true;}return false;});
            JDialog sql=child.get();
            check(edt(()->sql.isUndecorated()&&!bank.isEnabled()&&!owner.isEnabled()),(dark?"dark":"light")+" SQL child uses the same shell and blocks only the active owner chain");
            edt(()->{named(sql,"bank-sql-password",JPasswordField.class).setText("QA-placeholder");named(sql,"bank-sql-windows-auth",JCheckBox.class).doClick(0);return null;});
            check(edt(()->named(sql,"bank-sql-password",JPasswordField.class).getPassword().length==0&&!named(sql,"bank-sql-password",JPasswordField.class).isEnabled()),"SQL child retains Windows-auth password cleanup without connecting");
            capture(sql,robot,(dark?"dark":"light")+"-sql-child.png");
            edt(()->{sql.getRootPane().getActionMap().get("marlo.editor.close").actionPerformed(null);return null;});
            await(()->!sql.isDisplayable()&&bank.isEnabled());
            check(!edt(owner::isEnabled),"Closing SQL child restores bank interaction while Server remains blocked");
        }finally{edt(()->{bank.dispose();Theme.reducedMotion=false;return null;});}
    }
    private static void reducedAndDisposal(ServerWindow owner)throws Exception {
        QuestionBankDialog reduced=edt(()->{Theme.reducedMotion=true;QuestionBankDialog d=new QuestionBankDialog(owner,true,new QuestionBankStore());d.setVisible(true);return d;});
        await(()->field(reduced,"shell",MarloDialogShell.class).progress()==1d);
        check(edt(()->!field(reduced,"shell",MarloDialogShell.class).isAnimating()),"Reduced motion opens immediately with no running timeline");
        edt(()->{reduced.getRootPane().getActionMap().get("bank.close").actionPerformed(null);return null;});
        check(edt(()->!reduced.isDisplayable()&&owner.isEnabled()),"Escape action closes reduced-motion bank and restores owner immediately");
        QuestionBankDialog direct=edt(()->{Theme.reducedMotion=false;QuestionBankDialog d=new QuestionBankDialog(owner,true,new QuestionBankStore());d.setVisible(true);d.dispose();return d;});
        await(()->field(direct,"io",ExecutorService.class).isTerminated());
        check(edt(()->!direct.isDisplayable()&&owner.isEnabled()&&!field(field(direct,"shell",MarloDialogShell.class),"animator",Timer.class).isRunning()),"Direct disposal during opening cancels callbacks and preserves owner state");
    }
    private static void capture(Window window,Robot robot,String name)throws Exception {
        Rectangle bounds=edt(()->new Rectangle(window.getLocationOnScreen(),window.getSize()));
        capture(bounds,robot,name);
    }
    private static void click(Robot robot,Component component)throws Exception{Point point=edt(()->{Point location=component.getLocationOnScreen();return new Point(location.x+component.getWidth()/2,location.y+component.getHeight()/2);});robot.mouseMove(point.x,point.y);robot.mousePress(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);robot.mouseRelease(java.awt.event.InputEvent.BUTTON1_DOWN_MASK);robot.waitForIdle();}
    private static void capture(Rectangle bounds,Robot robot,String name)throws Exception {
        Image image=robot.createMultiResolutionScreenCapture(bounds).getResolutionVariants().stream().max(java.util.Comparator.comparingLong(value->(long)value.getWidth(null)*value.getHeight(null))).orElseThrow();
        BufferedImage pixels=image instanceof BufferedImage data?data:new BufferedImage(image.getWidth(null),image.getHeight(null),BufferedImage.TYPE_INT_RGB);
        if(image!=pixels){Graphics g=pixels.getGraphics();g.drawImage(image,0,0,null);g.dispose();}ImageIO.write(pixels,"png",EVIDENCE.resolve(name).toFile());
    }
    private static void await(Callable<Boolean> ready)throws Exception{for(int i=0;i<250;i++){if(edt(ready))return;Thread.sleep(12);}throw new AssertionError("Timed out waiting for QA bank state");}
    private static void check(boolean good,String text){if(!good)throw new AssertionError(text);passed++;System.out.println("PASS BANK MODAL: "+text);}
    private static void invoke(Object target,String name)throws Exception{Method m=target.getClass().getDeclaredMethod(name);m.setAccessible(true);m.invoke(target);}
    private static <T>T field(Object target,String name,Class<T> type)throws Exception{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return type.cast(f.get(target));}
    private static void set(Object target,String name,Object value)throws Exception{Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);f.set(target,value);}
    private static <T extends Component>T named(Container root,String name,Class<T> type){for(Component c:root.getComponents()){if(name.equals(c.getName())&&type.isInstance(c))return type.cast(c);if(c instanceof Container container){T match=named(container,name,type);if(match!=null)return match;}}return null;}
    private static <T>T edt(Callable<T> action)throws Exception{AtomicReference<T> value=new AtomicReference<>();AtomicReference<Throwable> error=new AtomicReference<>();SwingUtilities.invokeAndWait(()->{try{value.set(action.call());}catch(Throwable t){error.set(t);}});if(error.get() instanceof Exception e)throw e;if(error.get() instanceof Error e)throw e;return value.get();}
}
