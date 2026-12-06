package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.server.ServerWindow;
import vn.nhom9.quiz.ui.*;
import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.awt.image.MultiResolutionImage;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Exercises actual on-screen Swing double buffering, which printAll screenshots bypass. */
public final class ServerMotionPaintChecks {
    private static final Path EVIDENCE=Path.of(".build","server-motion-paint");
    // Native-DPI surface phase and glyph AA differ from a direct BufferedImage
    // even at rest. Retain the original 5.5% motion budget; only when the measured
    // same-region-geometry/theme floor requires it, use that floor + 0.2pp, capped at 6.5%.
    private static final double ORIGINAL_MOTION_BUDGET=.055,RASTER_CEILING=.065,ANIMATION_ALLOWANCE=.002;
    private static final Map<String,double[]> stationaryBaselines=new LinkedHashMap<>();
    private static boolean recordOnly,replayOnly;
    private static int passed,failed;
    private static final class BufferedPaintManager extends RepaintManager {
        private boolean recording;
        private int normalRequests,nestedRequests;
        private MotionPanel motion;
        private long fixedMillis=-1;
        void resetClock(){try{if(motion!=null&&fixedMillis>=0)set(motion,"startedNanos",System.nanoTime()-fixedMillis*1_000_000L);}catch(Exception exception){throw new IllegalStateException(exception);}}
        @Override public void paintDirtyRegions(){resetClock();super.paintDirtyRegions();}
        private void record(Component component){if(recording){normalRequests++;if(component instanceof RoundedPanel)nestedRequests++;}}
        @Override public Image getVolatileOffscreenBuffer(Component component,int width,int height){record(component);return super.getVolatileOffscreenBuffer(component,width,height);}
        @Override public Image getOffscreenBuffer(Component component,int width,int height){record(component);return super.getOffscreenBuffer(component,width,height);}
    }
    private ServerMotionPaintChecks() { }

    public static void main(String[] args)throws Exception {
        recordOnly=java.util.Arrays.asList(args).contains("--record-only");
        replayOnly=java.util.Arrays.asList(args).contains("--replay-only");
        Files.createDirectories(EVIDENCE);
        Robot robot=new Robot();
        RepaintManager previousManager=edt(()->RepaintManager.currentManager((Component)null));
        BufferedPaintManager manager=new BufferedPaintManager();
        ServerWindow window=edt(()->{
            Theme.install();Theme.setDark(false);Theme.reducedMotion=true;
            RepaintManager.setCurrentManager(manager);manager.setDoubleBufferingEnabled(true);
            ServerWindow frame=new ServerWindow(0,true,30);
            manager.motion=field(frame,"motion",MotionPanel.class);
            frame.setTitle("ServerMotionPaintChecks — test-owned window");
            frame.setSize(1040,720);frame.setLocation(32,32);frame.setAlwaysOnTop(true);
            frame.setVisible(true);frame.finishAnimations();return frame;
        });
        try {
            // Stop application refresh/caret changes so reference and native frames differ only in rendering.
            Thread.sleep(120);
            edt(()->{window.finishAnimations();field(window,"refresher",Timer.class).stop();window.getRootPane().requestFocusInWindow();Theme.reducedMotion=false;return null;});
            if(replayOnly){
                // Only the previously failing compact replay case and its own new calibration.
                selectSettledPage(window,1);
                calibrate(window,robot,"stationary-small-compact");
                exerciseReplay(window,robot);
            }else{
            calibrateLayouts(window,robot,"stationary-small");
            for(int page:new int[]{1,2,0})naturalPaint(window,robot,page);
            int sequence=0;
            for(int page:new int[]{1,2,0,1}) {
                edt(()->{field(window,"nav",JButton[].class)[page].doClick(0);return null;});
                awaitAnimation(window);
                freeze(window,470);
                compare(window,robot,"page-"+page+"-"+sequence++,false);
                edt(()->{window.finishAnimations();return null;});
            }
            exerciseReplay(window,robot);
            edt(()->{window.finishAnimations();window.setSize(1180,780);return null;});Thread.sleep(100);
            calibrateLayouts(window,robot,"stationary-large-light");
            edt(()->{field(window,"nav",JButton[].class)[0].doClick(0);return null;});awaitAnimation(window);
            freeze(window,460);compare(window,robot,"resize",false);
            edt(()->{window.finishAnimations();Theme.setDark(true);Theme.applyTo(window.getContentPane());return null;});
            calibrateLayouts(window,robot,"stationary-large-dark");
            edt(()->{field(window,"nav",JButton[].class)[1].doClick(0);return null;});awaitAnimation(window);
            freeze(window,500);compare(window,robot,"dark",false);
            edt(()->{
                window.finishAnimations();
                JButton[] nav=field(window,"nav",JButton[].class);
                nav[0].doClick(0);nav[2].doClick(0);nav[1].doClick(0);
                return null;
            });awaitAnimation(window);
            freeze(window,600);compare(window,robot,"rapid",false);
            edt(()->{window.finishAnimations();return null;});compare(window,robot,"settled",true);
            }
        }finally {
            edt(()->{window.setAlwaysOnTop(false);window.dispose();Theme.setDark(false);Theme.reducedMotion=false;RepaintManager.setCurrentManager(previousManager);return null;});
        }
        System.out.println("SERVER BUFFERED PAINT: "+passed+" passed, "+failed+" failed; evidence="+EVIDENCE.toAbsolutePath());
        if(failed>0&&!recordOnly)throw new AssertionError("Server native buffered painting corrupted "+failed+" regions");
    }

    private static void exerciseReplay(ServerWindow window,Robot robot)throws Exception {
        edt(()->{window.replayAnimations();return null;});awaitAnimation(window);
        freeze(window,560);compare(window,robot,"replay",false);
        BufferedImage moving=reference(window);
        edt(()->{window.finishAnimations();return null;});
        check(mismatch(moving,reference(window),new Rectangle(300,80,moving.getWidth()-300,moving.getHeight()-80))>.008,
                "Replay retains visible card movement at a frozen intermediate time");
    }

    private static void freeze(ServerWindow window,long millis)throws Exception {
        edt(()->{
            MotionPanel motion=field(window,"motion",MotionPanel.class);
            field(motion,"timer",Timer.class).stop();
            BufferedPaintManager manager=(BufferedPaintManager)RepaintManager.currentManager(window);
            manager.fixedMillis=millis;manager.resetClock();
            // The regression concerns cards. Settle unrelated title/nav clocks and
            // entrance wrappers so they cannot cause screenshot timing noise.
            settleOtherTimelines(window.getContentPane());
            // Reflection settles wrapper flags without their public finish/repaint path.
            // Flush ONLY the now-dirty unrelated wrapper/title/nav surfaces here. The
            // subsequent comparison still records a fresh buffered motion + dirty-child repaint.
            manager.paintDirtyRegions();
            return null;
        });
    }

    private static void settleOtherTimelines(Container parent)throws Exception {
        for(Component child:parent.getComponents()) {
            if(child instanceof MotionTitle title)title.finish();
            if(child instanceof NavRail rail)rail.finish();
            if(child instanceof JComponent component&&component.getClientProperty("motion.wrapper")!=null){
                field(child,"timer",Timer.class).stop();set(child,"active",false);set(child,"armed",false);
                component.repaint();
            }
            if(child instanceof Container container)settleOtherTimelines(container);
        }
    }

    private static void naturalPaint(ServerWindow window,Robot robot,int page)throws Exception {
        edt(()->{
            window.finishAnimations();
            BufferedPaintManager manager=(BufferedPaintManager)RepaintManager.currentManager(window);
            manager.fixedMillis=-1;manager.normalRequests=0;manager.nestedRequests=0;manager.recording=true;
            field(window,"nav",JButton[].class)[page].doClick(0);return null;
        });
        awaitAnimation(window);Thread.sleep(280);
        Rectangle screen=edt(()->{
            Container content=window.getContentPane();return new Rectangle(content.getLocationOnScreen(),content.getSize());
        });
        ImageIO.write(nativeCapture(robot,screen),"png",EVIDENCE.resolve((recordOnly?"before-":"after-")+"natural-page-"+page+".png").toFile());
        edt(()->{
            BufferedPaintManager manager=(BufferedPaintManager)RepaintManager.currentManager(window);manager.recording=false;
            check(manager.normalRequests>0,"Natural menu "+page+" uses timer-driven native double buffering");
            check(manager.nestedRequests==0,"Natural menu "+page+" prevents recursive card buffers (requests="+manager.nestedRequests+")");
            check(field(window,"motion",MotionPanel.class).isAnimating(),"Natural menu "+page+" is captured during its live animation");
            window.finishAnimations();return null;
        });
    }

    private static void awaitAnimation(ServerWindow window)throws Exception {
        for(int i=0;i<100;i++) {
            if(edt(()->field(window,"motion",MotionPanel.class).animatedTargetCount()>0))return;
            Thread.sleep(10);
        }
        throw new AssertionError("Server menu animation never started");
    }

    private static void calibrate(ServerWindow window,Robot robot,String label)throws Exception {
        edt(()->{window.finishAnimations();((BufferedPaintManager)RepaintManager.currentManager(window)).fixedMillis=-1;return null;});
        compare(window,robot,label,true,true);
    }
    private static void calibrateLayouts(ServerWindow window,Robot robot,String label)throws Exception {
        int original=edt(()->field(window,"currentPage",Integer.class));
        selectSettledPage(window,0);calibrate(window,robot,label+"-normal");
        selectSettledPage(window,1);calibrate(window,robot,label+"-compact");
        selectSettledPage(window,original);
    }
    private static void selectSettledPage(ServerWindow window,int page)throws Exception {
        edt(()->{
            boolean reduced=Theme.reducedMotion;Theme.reducedMotion=true;
            try{field(window,"nav",JButton[].class)[page].doClick(0);window.finishAnimations();window.validate();}
            finally{Theme.reducedMotion=reduced;}
            return null;
        });
    }
    private static void compare(ServerWindow window,Robot robot,String label,boolean settled)throws Exception {
        compare(window,robot,label,settled,false);
    }
    private static double[] compare(ServerWindow window,Robot robot,String label,boolean settled,boolean calibration)throws Exception {
        // Capture a normal buffered repaint FIRST. A disabled-buffer reference would otherwise hide the bug.
        Rectangle screen=edt(()->{
            JComponent content=(JComponent)window.getContentPane();
            BufferedPaintManager manager=(BufferedPaintManager)RepaintManager.currentManager(content);
            manager.setDoubleBufferingEnabled(true);manager.normalRequests=0;manager.nestedRequests=0;manager.recording=true;
            window.toFront();
            MotionPanel motion=field(window,"motion",MotionPanel.class);
            motion.repaint();manager.paintDirtyRegions();
            // Reproduce Swing's dirty-child path rather than only paint/printAll.
            JButton dirty=field(window,"start",JButton.class);
            dirty.repaint();manager.paintDirtyRegions();
            manager.resetClock();motion.paintImmediately(0,0,motion.getWidth(),motion.getHeight());
            manager.recording=false;
            Point origin=content.getLocationOnScreen();return new Rectangle(origin.x,origin.y,content.getWidth(),content.getHeight());
        });
        Toolkit.getDefaultToolkit().sync();
        robot.waitForIdle();robot.delay(80);
        BufferedImage nativeImage=nativeCapture(robot,screen);
        BufferedImage reference=reference(window);
        BufferedPaintManager manager=edt(()->(BufferedPaintManager)RepaintManager.currentManager(window));
        check(manager.normalRequests>0,label+" exercises native Swing double buffering");
        check(manager.nestedRequests==0,label+" prevents recursive card buffers (requests="+manager.nestedRequests+")");
        if(!settled)check(edt(()->field(window,"motion",MotionPanel.class).isAnimating()),label+" retains its running motion timeline");
        String prefix=recordOnly?"before-":replayOnly?"replay-check-":"after-";
        ImageIO.write(nativeImage,"png",EVIDENCE.resolve(prefix+label+"-screen.png").toFile());
        ImageIO.write(reference,"png",EVIDENCE.resolve(prefix+label+"-reference.png").toFile());
        double sx=nativeImage.getWidth()/(double)screen.width,sy=nativeImage.getHeight()/(double)screen.height;
        Rectangle controls=edt(()->bounds(window,ancestor(field(window,"start",JButton.class),RoundedPanel.class)));
        Rectangle stats=edt(()->bounds(window,ancestor(field(window,"countCompleted",JLabel.class),RoundedPanel.class)));
        // Compact results changes both crop height/glyph density and native pixel origin.
        // A window-size-only calibration would incorrectly compare 110px cards with 122px ones.
        String geometry=screen.width+"x"+screen.height+"@"+sx+","+sy+":"+Theme.isDark()
                +":controls="+regionKey(controls)+":stat="+regionKey(stats);
        double[] stationaryBaseline=stationaryBaselines.get(geometry);
        if(calibration)System.out.println("CALIBRATION SERVER PAINT: "+label+" "+geometry);
        else if(stationaryBaseline==null)throw new AssertionError("Missing stationary baseline for actual control/stat regions "+geometry);
        double[] differences=new double[2];int region=0;
        for(Rectangle area:new Rectangle[]{controls,stats}) {
            // Leave motion's few-pixel displacement and rounded outlines out of the metric.
            Rectangle crop=new Rectangle((int)((area.x+10)*sx),(int)((area.y+12)*sy),
                    Math.max(1,(int)((area.width-20)*sx)),Math.max(1,(int)((area.height-24)*sy)));
            double mismatch=mismatch(reference,nativeImage,crop);
            differences[region]=mismatch;
            double limit=calibration?RASTER_CEILING:Math.max(ORIGINAL_MOTION_BUDGET,
                    Math.min(RASTER_CEILING,stationaryBaseline[region]+ANIMATION_ALLOWANCE));
            check(mismatch<=limit,label+(calibration?" bounds stationary raster difference for ":" keeps ")+(area==controls?"controls":"completed statistic")
                    +(calibration?"":" separate from workspace")+" (different pixels="+String.format(java.util.Locale.ROOT,"%.4f",mismatch)
                    +", limit="+String.format(java.util.Locale.ROOT,"%.4f",limit)+")");
            region++;
        }
        if(calibration)stationaryBaselines.put(geometry,differences.clone());
        if(settled)check(edt(()->!field(window,"motion",MotionPanel.class).isAnimating()),"All server menu transitions settle and release their timeline");
        return differences;
    }
    private static String regionKey(Rectangle area){return area.x+","+area.y+","+area.width+","+area.height;}
    private static BufferedImage nativeCapture(Robot robot,Rectangle bounds) {
        MultiResolutionImage capture=robot.createMultiResolutionScreenCapture(bounds);
        Image largest=capture.getResolutionVariants().stream().max(java.util.Comparator.comparingInt(image->image.getWidth(null)*image.getHeight(null))).orElseThrow();
        if(largest instanceof BufferedImage image)return image;
        BufferedImage image=new BufferedImage(largest.getWidth(null),largest.getHeight(null),BufferedImage.TYPE_INT_RGB);
        Graphics g=image.getGraphics();g.drawImage(largest,0,0,null);g.dispose();return image;
    }
    private static BufferedImage reference(ServerWindow window)throws Exception {
        return edt(()->{
            JComponent content=(JComponent)window.getContentPane();
            RepaintManager manager=RepaintManager.currentManager(content);
            boolean enabled=manager.isDoubleBufferingEnabled();manager.setDoubleBufferingEnabled(false);
            try {
                double sx=window.getGraphicsConfiguration().getDefaultTransform().getScaleX();
                double sy=window.getGraphicsConfiguration().getDefaultTransform().getScaleY();
                BufferedImage image=new BufferedImage((int)Math.ceil(content.getWidth()*sx),(int)Math.ceil(content.getHeight()*sy),BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics=image.createGraphics();graphics.scale(sx,sy);
                try{((BufferedPaintManager)manager).resetClock();content.paint(graphics);}finally{graphics.dispose();}return image;
            }finally{manager.setDoubleBufferingEnabled(enabled);}
        });
    }
    private static double mismatch(BufferedImage a,BufferedImage b,Rectangle rectangle) {
        Rectangle r=rectangle.intersection(new Rectangle(0,0,Math.min(a.getWidth(),b.getWidth()),Math.min(a.getHeight(),b.getHeight())));
        int wrong=0,total=0;
        for(int y=r.y;y<r.y+r.height;y++)for(int x=r.x;x<r.x+r.width;x++) {
            int p=a.getRGB(x,y),q=b.getRGB(x,y);total++;
            int delta=Math.abs((p&255)-(q&255))+Math.abs(((p>>8)&255)-((q>>8)&255))+Math.abs(((p>>16)&255)-((q>>16)&255));
            if(delta>65)wrong++;
        }
        return total==0?1:wrong/(double)total;
    }
    private static Rectangle bounds(ServerWindow frame,Component component){return SwingUtilities.convertRectangle(component.getParent(),component.getBounds(),frame.getContentPane());}
    private static Component ancestor(Component component,Class<?> type){for(Component c=component;c!=null;c=c.getParent())if(type.isInstance(c))return c;throw new IllegalStateException("Missing "+type);}
    private static void check(boolean okay,String message){if(okay)passed++;else failed++;System.out.println((okay?"PASS":"FAIL")+" SERVER PAINT: "+message);}
    private static Field member(Object target,String name)throws Exception{for(Class<?> type=target.getClass();type!=null;type=type.getSuperclass())try{Field field=type.getDeclaredField(name);field.setAccessible(true);return field;}catch(NoSuchFieldException ignored){}throw new NoSuchFieldException(name);}
    private static <T>T field(Object target,String name,Class<T> type)throws Exception{return type.cast(member(target,name).get(target));}
    private static void set(Object target,String name,Object value)throws Exception{member(target,name).set(target,value);}
    private static <T>T edt(Callable<T> action)throws Exception{AtomicReference<T> value=new AtomicReference<>();AtomicReference<Exception> failure=new AtomicReference<>();SwingUtilities.invokeAndWait(()->{try{value.set(action.call());}catch(Exception e){failure.set(e);}});if(failure.get()!=null)throw failure.get();return value.get();}
}
