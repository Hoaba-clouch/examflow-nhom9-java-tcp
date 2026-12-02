package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.ui.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.ColorModel;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.*;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Compares actual animated glyph pixels with the same widgets at rest, at native device resolutions. */
public final class RenderQualityChecks {
    private static final Path EVIDENCE=Path.of(".build","render-quality");
    private static final Color PAPER=new Color(0xF5F5F6),INK=new Color(0x161718);
    private static int passed,failed;
    private static boolean recordOnly;
    private RenderQualityChecks() { }

    public static void main(String[] args)throws Exception {
        recordOnly=java.util.Arrays.asList(args).contains("--record-only");
        Files.createDirectories(EVIDENCE);
        edt(()->{Theme.install();Theme.setDark(false);Theme.reducedMotion=false;return null;});
        for(double scale:new double[]{1,1.25,1.5,2}) {
            cardGlyphs(scale,false);
            cardGlyphs(scale,true);
            titleGlyphs(scale);
            buttonGlyphs(scale);
            themeSnapshot(scale);
        }
        edt(()->{Theme.reducedMotion=false;return null;});
        System.out.println("RENDER QUALITY: "+passed+" passed, "+failed+" failed; evidence="+EVIDENCE.toAbsolutePath());
        if(failed>0&&!recordOnly)throw new AssertionError(failed+" text-quality checks failed");
    }

    private static void cardGlyphs(double scale,boolean nativeHints)throws Exception {
        Pair pair=edt(()->{
            MotionPanel motion=new ShowingMotionPanel();
            JPanel page=new JPanel(null);page.setOpaque(false);
            RoundedPanel card=new RoundedPanel(PAPER,22,null);card.setBounds(32,32,520,130);
            JLabel label=new JLabel("Chữ rõ nét — Nguyễn Văn An 0123");
            label.setForeground(INK);label.setFont(Theme.semiboldFont(21));label.setBounds(20,30,478,50);
            card.add(label);page.add(card);motion.add(page);motion.setSize(600,230);layout(motion);
            motion.finish();BufferedImage still=capture(motion,scale,nativeHints);
            motion.replay();invoke(motion,"startIfReady");
            ((Timer)get(motion,"timer")).stop();
            set(motion,"startedNanos",System.nanoTime()-120_000_000L);
            BufferedImage moving=capture(motion,scale,nativeHints);motion.finish();
            return new Pair(still,moving);
        });
        compareGlyphs(nativeHints?"card-native-hints":"card",scale,pair);
    }

    private static void titleGlyphs(double scale)throws Exception {
        Pair pair=edt(()->{
            MotionTitle title=new MotionTitle("Đ",Theme.semiboldFont(34),INK);title.setSize(200,90);
            title.finish();BufferedImage still=capture(title,scale);
            Method begin=MotionTitle.class.getDeclaredMethod("begin",long.class,int.class);begin.setAccessible(true);
            begin.invoke(title,System.nanoTime()-350_000_000L,0);
            BufferedImage moving=capture(title,scale);title.finish();return new Pair(still,moving);
        });
        compareGlyphs("title",scale,pair);
    }

    private static void buttonGlyphs(double scale)throws Exception {
        Pair pair=edt(()->{
            ActionButton button=ActionButton.secondary("Bắt đầu làm bài");button.setSize(300,48);
            BufferedImage still=capture(button,scale);
            set(button,"clickScale",.97f);
            BufferedImage moving=capture(button,scale);set(button,"clickScale",1f);
            return new Pair(still,moving);
        });
        compareGlyphs("button",scale,pair);
    }

    private static void themeSnapshot(double scale)throws Exception {
        SnapshotPair pair=edt(()->{
            JRootPane root=new JRootPane(){
                @Override public GraphicsConfiguration getGraphicsConfiguration(){return new ScaledConfiguration(scale);}
            };
            JPanel content=new JPanel(null);content.setBackground(PAPER);
            JLabel label=new JLabel("Đổi sáng tối vẫn rõ nét: Nguyễn Văn An");
            label.setForeground(INK);label.setFont(Theme.semiboldFont(20));label.setBounds(20,20,510,60);content.add(label);
            root.setContentPane(content);root.setSize(561,141);layout(root);
            Method capture=ThemeReveal.class.getDeclaredMethod("capture",JRootPane.class);capture.setAccessible(true);
            BufferedImage image=(BufferedImage)capture.invoke(null,root);
            BufferedImage nativeImage=capture(root,scale);
            BufferedImage replay=new BufferedImage(nativeImage.getWidth(),nativeImage.getHeight(),BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics=replay.createGraphics();graphics.setColor(PAPER);graphics.fillRect(0,0,replay.getWidth(),replay.getHeight());
            graphics.scale(scale,scale);Theme.quality(graphics);MotionRendering.drawImage(graphics,image,root.getWidth(),root.getHeight());graphics.dispose();
            return new SnapshotPair(image,nativeImage,replay);
        });
        boolean size=pair.snapshot.getWidth()==pair.nativeImage.getWidth()&&pair.snapshot.getHeight()==pair.nativeImage.getHeight();
        // Ignore the ceil-padding outside the logical component; inspect only the real label's pixels.
        GlyphPatch expected=patch(labelRegion(pair.nativeImage,scale)),actual=patch(labelRegion(pair.snapshot,scale));
        Difference difference=difference(expected,actual);
        Difference replayDifference=difference(expected,patch(labelRegion(pair.replay,scale)));
        check(size&&difference.ratio>=.995&&replayDifference.ratio>=.995,"Theme snapshot and replay at "+percent(scale)+" keep native device pixels and glyphs ("
                +pair.snapshot.getWidth()+"x"+pair.snapshot.getHeight()+", glyph match="+String.format(java.util.Locale.ROOT,"%.4f",difference.ratio)
                +", replay="+String.format(java.util.Locale.ROOT,"%.4f",replayDifference.ratio)+")");
        if(scale==1.25) {
            ImageIO.write(pair.nativeImage,"png",EVIDENCE.resolve(prefix()+"theme-native-125.png").toFile());
            ImageIO.write(pair.snapshot,"png",EVIDENCE.resolve(prefix()+"theme-snapshot-125.png").toFile());
        }
    }

    private static void compareGlyphs(String subject,double scale,Pair pair)throws Exception {
        GlyphPatch still=patch(pair.still),moving=patch(pair.moving);
        Difference difference=difference(still,moving);
        check(still!=null&&moving!=null&&difference.ratio>=.995,
                subject+" text at "+percent(scale)+" retains its native-size glyph pixels during motion (match="
                        +String.format(java.util.Locale.ROOT,"%.4f",difference.ratio)+")");
        if(scale==1.25||scale==1.5) {
            String id=prefix()+subject+"-"+Math.round(scale*100);
            ImageIO.write(pair.still,"png",EVIDENCE.resolve(id+"-still.png").toFile());
            ImageIO.write(pair.moving,"png",EVIDENCE.resolve(id+"-moving.png").toFile());
            if(still!=null&&moving!=null)comparison(still.image,moving.image,EVIDENCE.resolve(id+"-comparison.png"));
        }
    }
    private static String prefix(){return recordOnly?"before-":"after-";}
    private static String percent(double scale){return Math.round(scale*100)+"%";}
    private static BufferedImage labelRegion(BufferedImage image,double scale){
        return image.getSubimage((int)(20*scale),(int)(20*scale),(int)Math.ceil(510*scale),(int)Math.ceil(60*scale));
    }

    private static BufferedImage capture(JComponent component,double scale) {
        return capture(component,scale,false);
    }
    private static BufferedImage capture(JComponent component,double scale,boolean nativeHints) {
        BufferedImage image=new BufferedImage((int)Math.ceil(component.getWidth()*scale),(int)Math.ceil(component.getHeight()*scale),BufferedImage.TYPE_INT_RGB);
        Graphics2D g=image.createGraphics();g.setColor(PAPER);g.fillRect(0,0,image.getWidth(),image.getHeight());
        g.scale(scale,scale);
        if(nativeHints) {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
        }else Theme.quality(g);
        component.printAll(g);g.dispose();return image;
    }
    private static GlyphPatch patch(BufferedImage image) {
        int x0=image.getWidth(),y0=image.getHeight(),x1=-1,y1=-1;
        for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++) {
            int rgb=image.getRGB(x,y);
            // The test fixtures contain only dark glyphs on a flat pale surface.
            if(((rgb>>16)&255)<130&&((rgb>>8)&255)<130&&(rgb&255)<130) {
                x0=Math.min(x0,x);y0=Math.min(y0,y);x1=Math.max(x1,x);y1=Math.max(y1,y);
            }
        }
        if(x1<0)return null;
        x0=Math.max(0,x0-3);y0=Math.max(0,y0-3);x1=Math.min(image.getWidth()-1,x1+3);y1=Math.min(image.getHeight()-1,y1+3);
        return new GlyphPatch(image.getSubimage(x0,y0,x1-x0+1,y1-y0+1),x0,y0);
    }
    private static Difference difference(GlyphPatch expected,GlyphPatch actual) {
        if(expected==null||actual==null)return new Difference(0);
        if(expected.image.getWidth()!=actual.image.getWidth()||expected.image.getHeight()!=actual.image.getHeight())return new Difference(0);
        int match=0,total=expected.image.getWidth()*expected.image.getHeight();
        for(int y=0;y<expected.image.getHeight();y++)for(int x=0;x<expected.image.getWidth();x++) {
            int a=expected.image.getRGB(x,y),b=actual.image.getRGB(x,y);
            if(Math.abs((a&255)-(b&255))<=1&&Math.abs(((a>>8)&255)-((b>>8)&255))<=1&&Math.abs(((a>>16)&255)-((b>>16)&255))<=1)match++;
        }
        return new Difference(match/(double)total);
    }
    private static void comparison(BufferedImage still,BufferedImage moving,Path path)throws Exception {
        int magnify=3,width=Math.max(still.getWidth(),moving.getWidth())*magnify+16,height=(Math.max(still.getHeight(),moving.getHeight())*magnify+32)*2;
        BufferedImage image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);Graphics2D g=image.createGraphics();
        g.setColor(PAPER);g.fillRect(0,0,width,height);g.setColor(INK);g.setFont(new Font("Segoe UI",Font.PLAIN,13));
        g.drawString("At rest / native device pixels",8,17);g.drawImage(still,8,26,still.getWidth()*magnify,still.getHeight()*magnify,null);
        int y=height/2;g.drawString("During motion / same magnification",8,y+17);g.drawImage(moving,8,y+26,moving.getWidth()*magnify,moving.getHeight()*magnify,null);
        g.dispose();ImageIO.write(image,"png",path.toFile());
    }
    private static void layout(Container c){c.doLayout();for(Component child:c.getComponents())if(child instanceof Container nested)layout(nested);}
    private static void check(boolean condition,String message){if(condition)passed++;else failed++;System.out.println((condition?"PASS":"FAIL")+" QUALITY: "+message);}
    private static Object get(Object o,String name)throws Exception{Field f=findField(o.getClass(),name);f.setAccessible(true);return f.get(o);}
    private static void set(Object o,String name,Object value)throws Exception{Field f=findField(o.getClass(),name);f.setAccessible(true);f.set(o,value);}
    private static Field findField(Class<?> type,String name)throws Exception{for(Class<?> c=type;c!=null;c=c.getSuperclass())try{return c.getDeclaredField(name);}catch(NoSuchFieldException ignored){}throw new NoSuchFieldException(name);}
    private static void invoke(Object o,String name)throws Exception{Method m=MotionPanel.class.getDeclaredMethod(name);m.setAccessible(true);m.invoke(o);}
    private static <T>T edt(Callable<T> action)throws Exception{AtomicReference<T> value=new AtomicReference<>();AtomicReference<Exception> error=new AtomicReference<>();SwingUtilities.invokeAndWait(()->{try{value.set(action.call());}catch(Exception e){error.set(e);}});if(error.get()!=null)throw error.get();return value.get();}
    private record Pair(BufferedImage still,BufferedImage moving){}
    private record SnapshotPair(BufferedImage snapshot,BufferedImage nativeImage,BufferedImage replay){}
    private record GlyphPatch(BufferedImage image,int x,int y){}
    private record Difference(double ratio){}
    private static final class ShowingMotionPanel extends MotionPanel{@Override public boolean isShowing(){return true;}}
    private static final class ScaledConfiguration extends GraphicsConfiguration {
        private final double scale;
        ScaledConfiguration(double scale){this.scale=scale;}
        @Override public GraphicsDevice getDevice(){return GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();}
        @Override public ColorModel getColorModel(){return ColorModel.getRGBdefault();}
        @Override public ColorModel getColorModel(int transparency){return ColorModel.getRGBdefault();}
        @Override public AffineTransform getDefaultTransform(){return AffineTransform.getScaleInstance(scale,scale);}
        @Override public AffineTransform getNormalizingTransform(){return new AffineTransform();}
        @Override public Rectangle getBounds(){return new Rectangle(0,0,1920,1080);}
    }
}
