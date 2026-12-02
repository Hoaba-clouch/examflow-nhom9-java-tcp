package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.ui.ActionButton;
import vn.nhom9.quiz.ui.Theme;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.plaf.metal.MetalButtonUI;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Headless pixel checks for the real Metal delegate, native glyphs and disabled models. */
public final class ButtonContrastChecks {
    private static final Path EVIDENCE=Path.of(".build","button-contrast");
    private static int passed,failed;
    private static boolean recordOnly;
    private ButtonContrastChecks() { }

    public static void main(String[] args)throws Exception {
        recordOnly=Arrays.asList(args).contains("--record-only");
        Files.createDirectories(EVIDENCE);
        edt(()->{
            Theme.install();Theme.reducedMotion=false;
            Color nativeDisabled=UIManager.getColor("Button.disabledText");
            System.out.println("LOOK AND FEEL: "+UIManager.getLookAndFeel().getClass().getName());
            for(boolean dark:new boolean[]{false,true}) {
                Theme.setDark(dark);
                for(String kind:new String[]{"primary","secondary","accent"})
                    for(double scale:new double[]{1,1.25,1.5,2})
                        for(float hover:new float[]{0,.5f,1})label(kind,dark,scale,hover);
                labelText("primary",dark,1.25f,0,"Xác nhận đáp án →","client-label");
                labelText("primary",dark,1.25f,0,"<html><b>Khởi động</b> →</html>","html-label");
                for(String kind:new String[]{"primary","secondary","accent"}) {
                    icon(kind,dark,false);icon(kind,dark,true);
                    imageIcon(kind,dark);
                    enabledNativePainting(kind,dark);
                }
            }
            existingThemeSwitch();
            modelAndDefaults(nativeDisabled);
            Theme.setDark(false);
            return null;
        });
        System.out.println("BUTTON CONTRAST: "+passed+" passed, "+failed+" failed; evidence="+EVIDENCE.toAbsolutePath());
        if(failed>0&&!recordOnly)throw new AssertionError(failed+" button contrast checks failed");
    }

    private static void label(String kind,boolean dark,double scale,float hover)throws Exception {
        labelText(kind,dark,scale,hover,"Khởi động","label");
    }

    private static void labelText(String kind,boolean dark,double scale,float hover,String text,String label)throws Exception {
        ActionButton button=button(kind,text);button.setMnemonic('K');button.setEnabled(false);
        set(button,"progress",hover);
        BufferedImage actual=capture(button,scale);
        button.setText("");BufferedImage background=capture(button,scale);
        Pixels pixels=pixels(actual,background);
        String id=(dark?"dark-":"light-")+kind+"-"+label+"-"+Math.round(scale*100)+"-"+Math.round(hover*100);
        check(pixels.contrast>=4.5&&pixels.readablePixels>=10,
                id+" glyph="+hex(pixels.color)+" fill="+hex(pixels.fill)+" contrast="+format(pixels.contrast)
                        +" readable="+pixels.readablePixels+"/"+pixels.changedPixels+"px");
        check(!button.isEnabled()&&!button.getModel().isEnabled(),id+" painting retains disabled model");
        if(scale==1.25&&hover==0||!label.equals("label"))
            ImageIO.write(actual,"png",EVIDENCE.resolve(prefix()+id+".png").toFile());
    }

    private static void icon(String kind,boolean dark,boolean explicit)throws Exception {
        ActionButton button=button(kind,"");button.setIcon(new MarkIcon(false));
        if(explicit)button.setDisabledIcon(new MarkIcon(true));
        button.setEnabled(false);
        BufferedImage actual=capture(button,1.5);
        button.setIcon(null);button.setDisabledIcon(null);BufferedImage background=capture(button,1.5);
        Pixels pixels=pixels(actual,background);
        String id=(dark?"dark-":"light-")+kind+(explicit?"-explicit-icon":"-native-icon");
        check(pixels.contrast>=4.5&&pixels.readablePixels>=20,id+" glyph="+hex(pixels.color)+" fill="+hex(pixels.fill)
                +" contrast="+format(pixels.contrast)+" readable="+pixels.readablePixels+"px");
        check(pixels.changedPixels>60&&pixels.changedPixels<600,id+" retains transparent icon silhouette");
        ImageIO.write(actual,"png",EVIDENCE.resolve(prefix()+id+".png").toFile());
    }

    private static void enabledNativePainting(String kind,boolean dark)throws Exception {
        ActionButton actual=button(kind,"Xác nhận đáp án →"),nativeMetal=button(kind,"Xác nhận đáp án →");
        actual.setMnemonic('X');nativeMetal.setMnemonic('X');
        actual.setIcon(new MarkIcon(false));nativeMetal.setIcon(new MarkIcon(false));
        nativeMetal.setUI(new MetalButtonUI());
        for(double scale:new double[]{1,1.25,1.5,2})for(float hover:new float[]{0,.5f,1}) {
            set(actual,"progress",hover);set(nativeMetal,"progress",hover);
            set(actual,"clickScale",.97f);set(nativeMetal,"clickScale",.97f);
            BufferedImage a=capture(actual,scale),b=capture(nativeMetal,scale);
            check(equal(a,b),"enabled "+kind+" "+(dark?"dark":"light")+" "+Math.round(scale*100)+"% hover="+hover
                    +" keeps exact native Metal label/icon/mnemonic pixels during click artwork");
        }
    }

    private static void imageIcon(String kind,boolean dark)throws Exception {
        BufferedImage asset=new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics=asset.createGraphics();new MarkIcon(false).paintIcon(null,graphics,0,0);graphics.dispose();
        ActionButton button=button(kind,"");button.setIcon(new ImageIcon(asset));button.setEnabled(false);
        BufferedImage actual=capture(button,1.25);button.setIcon(null);button.setDisabledIcon(null);
        Pixels pixels=pixels(actual,capture(button,1.25));
        check(pixels.contrast>=4.5&&pixels.readablePixels>=20,(dark?"dark-":"light-")+kind
                +" generated ImageIcon remains readable at 125% contrast="+format(pixels.contrast));
    }

    private static void existingThemeSwitch()throws Exception {
        for(String kind:new String[]{"primary","secondary","accent"})for(boolean html:new boolean[]{false,true}) {
            ActionButton button=button(kind,html?"<html><b>Khởi động</b> →</html>":"Xác nhận đáp án →");button.setEnabled(false);
            String text=button.getText();
            for(boolean dark:new boolean[]{false,true,false}) {
                Theme.setDark(dark);Theme.applyTo(button);button.setText(text);
                BufferedImage actual=capture(button,1.25);button.setText("");
                Pixels pixels=pixels(actual,capture(button,1.25));
                check(pixels.contrast>=4.5&&pixels.readablePixels>=10,"existing "+kind+(html?" HTML":" plain")+" after "
                        +(dark?"dark":"light")+" theme switch stays readable="+format(pixels.contrast));
            }
        }
    }

    private static void modelAndDefaults(Color nativeDisabled)throws Exception {
        ActionButton button=button("primary","Khởi động");Font font=button.getFont();Dimension size=button.getPreferredSize();
        int[] actions={0};button.addActionListener(e->actions[0]++);button.setEnabled(false);button.doClick(0);
        long now=System.currentTimeMillis();
        button.dispatchEvent(new MouseEvent(button,MouseEvent.MOUSE_PRESSED,now,0,100,22,1,false,MouseEvent.BUTTON1));
        button.dispatchEvent(new MouseEvent(button,MouseEvent.MOUSE_RELEASED,now+1,0,100,22,1,false,MouseEvent.BUTTON1));
        check(actions[0]==0&&!button.getModel().isEnabled(),"disabled programmatic and synthetic mouse clicks dispatch no action");
        button.updateUI();Theme.setDark(false);
        BufferedImage actual=capture(button,1);button.setText("");Pixels pixels=pixels(actual,capture(button,1));
        check(pixels.contrast>=4.5,"updateUI retains local disabled label contrast="+format(pixels.contrast));
        check(font.equals(button.getFont())&&size.equals(button.getPreferredSize()),"painting and UI refresh retain native font and button geometry");
        button.setEnabled(true);button.doClick(0);check(actions[0]==1,"re-enabled button dispatches exactly one normal action");
        check(Objects.equals(nativeDisabled,UIManager.getColor("Button.disabledText")),"button changes leave global Button.disabledText unchanged");
        check(new JButton("native").getUI().getClass()==MetalButtonUI.class,"ordinary Swing buttons retain their normal Metal delegate");
    }

    private static ActionButton button(String kind,String text) {
        ActionButton button=switch(kind){case "primary"->ActionButton.primary(text);case "secondary"->ActionButton.secondary(text);default->ActionButton.accent(text);};
        button.setSize(300,48);return button;
    }

    private static BufferedImage capture(ActionButton button,double scale) {
        BufferedImage image=new BufferedImage((int)Math.ceil(button.getWidth()*scale),(int)Math.ceil(button.getHeight()*scale),BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics=image.createGraphics();graphics.setColor(Theme.CARD);graphics.fillRect(0,0,image.getWidth(),image.getHeight());
        graphics.scale(scale,scale);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        button.printAll(graphics);graphics.dispose();return image;
    }

    private static Pixels pixels(BufferedImage actual,BufferedImage background) {
        Color fill=new Color(background.getRGB(background.getWidth()/2,background.getHeight()/2));
        Map<Integer,Integer> counts=new HashMap<>();int changed=0,readable=0;
        for(int y=0;y<actual.getHeight();y++)for(int x=0;x<actual.getWidth();x++) {
            int color=actual.getRGB(x,y);
            if(color==background.getRGB(x,y))continue;
            changed++;counts.merge(color,1,Integer::sum);
            if(contrast(new Color(color),fill)>=4.5)readable++;
        }
        // Inspect real glyph pixels, never the component's foreground property.
        Color strongest=fill;double ratio=1;
        for(Map.Entry<Integer,Integer> entry:counts.entrySet())if(entry.getValue()>=4) {
            Color color=new Color(entry.getKey());double candidate=contrast(color,fill);
            if(candidate>ratio){ratio=candidate;strongest=color;}
        }
        return new Pixels(strongest,fill,ratio,changed,readable);
    }

    private static double contrast(Color a,Color b) {double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    private static double luminance(Color c) {return .2126*linear(c.getRed())+.7152*linear(c.getGreen())+.0722*linear(c.getBlue());}
    private static double linear(int value){double channel=value/255d;return channel<=.04045?channel/12.92:Math.pow((channel+.055)/1.055,2.4);}
    private static String hex(Color c){return String.format(Locale.ROOT,"#%02X%02X%02X",c.getRed(),c.getGreen(),c.getBlue());}
    private static String format(double value){return String.format(Locale.ROOT,"%.2f:1",value);}
    private static String prefix(){return recordOnly?"before-":"after-";}
    private static boolean equal(BufferedImage a,BufferedImage b){return Arrays.equals(a.getRGB(0,0,a.getWidth(),a.getHeight(),null,0,a.getWidth()),b.getRGB(0,0,b.getWidth(),b.getHeight(),null,0,b.getWidth()));}
    private static void set(ActionButton button,String name,float value)throws Exception{Field field=ActionButton.class.getDeclaredField(name);field.setAccessible(true);field.setFloat(button,value);}
    private static void check(boolean success,String message){if(success)passed++;else failed++;System.out.println((success?"PASS":"FAIL")+" BUTTON: "+message);}
    private static <T>T edt(Callable<T> action)throws Exception {
        AtomicReference<T> value=new AtomicReference<>();AtomicReference<Throwable> error=new AtomicReference<>();
        SwingUtilities.invokeAndWait(()->{try{value.set(action.call());}catch(Throwable e){error.set(e);}});
        if(error.get()!=null)throw new RuntimeException(error.get());return value.get();
    }
    private record Pixels(Color color,Color fill,double contrast,int changedPixels,int readablePixels) { }
    private static final class MarkIcon implements Icon {
        private final boolean circle;MarkIcon(boolean circle){this.circle=circle;}
        public int getIconWidth(){return 16;}public int getIconHeight(){return 16;}
        public void paintIcon(Component component,Graphics graphics,int x,int y) {
            graphics.setColor(Color.WHITE);
            if(circle)graphics.fillOval(x+3,y+3,10,10);
            else graphics.fillPolygon(new int[]{x+3,x+3,x+13},new int[]{y+2,y+14,y+8},3);
        }
    }
}
