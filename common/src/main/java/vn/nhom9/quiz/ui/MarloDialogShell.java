package vn.nhom9.quiz.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Area;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/** Marlo shell for an interactive editor. Only artwork scales; text stays at native device DPI. */
public final class MarloDialogShell {
    private static final int RADIUS=26, SHADOW_PADDING=100;
    private final JDialog dialog;
    private final Window owner;
    private final JComponent ownerRoot,card;
    private final Dimension requested;
    private final Runnable requestClose;
    private final Component launchFocus;
    private final Backdrop backdrop=new Backdrop();
    private final Timer animator=new Timer(16,event->tick());
    private final ComponentAdapter ownerChanges;
    private final WindowAdapter ownerLifetime;
    private final boolean transparent;
    private boolean prepared,disposed,closing,openingStarted,openingQueued,positioning,ownerWasEnabled;
    private long started;
    private double scale=.86,opacity,scrim,closeScale,closeOpacity,closeScrim,originX,originY;
    private BufferedImage snapshot,ownerImage,shadow;
    private int shadowWidth,shadowHeight;
    private boolean shadowDark;
    private Component initialFocus;
    private Runnable afterClose;

    public MarloDialogShell(JDialog dialog,Window owner,JComponent card,Dimension preferred,Runnable requestClose){
        if(!SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Create dialog shells on EDT");
        this.dialog=dialog;this.owner=owner;this.card=card;this.requested=new Dimension(preferred);this.requestClose=requestClose;
        ownerRoot=owner instanceof RootPaneContainer pane?pane.getRootPane():null;
        launchFocus=KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
        dialog.setUndecorated(true);dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        boolean translucent=false;
        GraphicsConfiguration gc=owner.getGraphicsConfiguration();
        if(gc!=null&&gc.getDevice().isWindowTranslucencySupported(GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT)){
            try{dialog.setBackground(new Color(0,0,0,0));translucent=true;}catch(UnsupportedOperationException|IllegalComponentStateException ignored){}
        }
        transparent=translucent;card.setOpaque(false);card.setDoubleBuffered(false);card.setName("marlo-editor-card");
        backdrop.add(card);dialog.setContentPane(backdrop);dialog.getRootPane().setOpaque(false);dialog.getLayeredPane().setOpaque(false);
        dialog.setFocusCycleRoot(true);dialog.setFocusTraversalPolicy(new LayoutFocusTraversalPolicy());
        JPanel blocker=new JPanel();blocker.setOpaque(false);blocker.addMouseListener(new MouseAdapter(){});blocker.addMouseMotionListener(new MouseMotionAdapter(){});
        dialog.setGlassPane(blocker);blocker.setVisible(true);
        dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE,0),"marlo.editor.close");
        dialog.getRootPane().getActionMap().put("marlo.editor.close",new AbstractAction(){public void actionPerformed(ActionEvent event){requestClose.run();}});
        ownerChanges=new ComponentAdapter(){
            public void componentMoved(ComponentEvent event){reposition();}
            public void componentResized(ComponentEvent event){reposition();}
            public void componentHidden(ComponentEvent event){dialog.dispose();}
        };
        ownerLifetime=new WindowAdapter(){public void windowClosed(WindowEvent event){dialog.dispose();}};
        dialog.addWindowListener(new WindowAdapter(){
            public void windowOpened(WindowEvent event){prepare();backdrop.repaint();}
            public void windowClosing(WindowEvent event){requestClose.run();}
            public void windowClosed(WindowEvent event){dispose();}
        });
        animator.setCoalesce(true);
        reposition();
    }

    public void focusOnOpen(Component component){initialFocus=component;}
    public boolean isAnimating(){return !disposed&&(closing||!openingStarted||animator.isRunning());}
    public boolean isClosing(){return closing;}
    public double progress(){sample(System.nanoTime());return disposed?0:clamp(opacity);}

    private void prepare(){
        if(prepared||disposed)return;prepared=true;
        ownerWasEnabled=owner.isEnabled();owner.setEnabled(false);
        owner.addComponentListener(ownerChanges);if(ownerRoot!=null)ownerRoot.addComponentListener(ownerChanges);owner.addWindowListener(ownerLifetime);
        reposition();
        if(Theme.reducedMotion){openingStarted=true;scale=opacity=scrim=1;positionCard();dialog.getGlassPane().setVisible(false);focus();}
    }

    private void reposition(){
        if(disposed||positioning)return;
        if(prepared&&!owner.isShowing()){dialog.dispose();return;}
        positioning=true;
        try{
            Component root=ownerRoot==null?owner:ownerRoot;
            Point point=root.isShowing()?root.getLocationOnScreen():owner.getLocation();
            int width=Math.max(1,root.getWidth()),height=Math.max(1,root.getHeight());
            dialog.setMinimumSize(new Dimension(1,1));dialog.setBounds(point.x,point.y,width,height);backdrop.setSize(width,height);
            card.setSize(Math.max(1,Math.min(requested.width,width-40)),Math.max(1,Math.min(requested.height,height-40)));
            layout(card);originX=width/2d;originY=height/2d;
            if(launchFocus!=null&&launchFocus.isShowing()&&SwingUtilities.isDescendingFrom(launchFocus,root)){
                Point anchor=SwingUtilities.convertPoint(launchFocus,launchFocus.getWidth()/2,launchFocus.getHeight()/2,root);originX=anchor.x;originY=anchor.y;
            }
            positionCard();ensureShadow();
            if(!transparent&&ownerRoot!=null)ownerImage=MotionRendering.capture(ownerRoot,BufferedImage.TYPE_INT_RGB,graphics->{graphics.setColor(Theme.BG);graphics.fillRect(0,0,ownerRoot.getWidth(),ownerRoot.getHeight());MotionRendering.paintLive(ownerRoot,graphics);});
            if(openingStarted&&(closing||animator.isRunning()))captureCard();backdrop.repaint();
        }catch(IllegalComponentStateException ignored){dialog.dispose();}finally{positioning=false;}
    }

    private static void layout(Container root){root.doLayout();for(Component child:root.getComponents())if(child instanceof Container container)layout(container);}
    private void positionCard(){
        double centerX=originX+(backdrop.getWidth()/2d-originX)*scale,centerY=originY+(backdrop.getHeight()/2d-originY)*scale;
        card.setLocation((int)Math.round(centerX-card.getWidth()/2d),(int)Math.round(centerY-card.getHeight()/2d));
    }
    private void captureCard(){snapshot=MotionRendering.capture(card,BufferedImage.TYPE_INT_RGB,graphics->{graphics.setColor(Theme.PANEL);graphics.fillRect(0,0,card.getWidth(),card.getHeight());MotionRendering.paintLive(card,graphics);});}
    private void ensureShadow(){if(shadow==null||shadowWidth!=card.getWidth()||shadowHeight!=card.getHeight()||shadowDark!=Theme.isDark()){
        shadowWidth=card.getWidth();shadowHeight=card.getHeight();shadowDark=Theme.isDark();shadow=MarloModal.createShadow(shadowWidth,shadowHeight,shadowDark);
    }}
    private void startAfterPaint(){
        if(!prepared||disposed||closing||openingStarted||openingQueued||!dialog.isShowing())return;openingQueued=true;
        SwingUtilities.invokeLater(()->{
            openingQueued=false;if(disposed||closing||openingStarted||!dialog.isShowing())return;
            captureCard();openingStarted=true;started=System.nanoTime();
            if(Theme.reducedMotion){scale=opacity=scrim=1;snapshot=null;positionCard();dialog.getGlassPane().setVisible(false);focus();}else animator.start();
            backdrop.repaint();
        });
    }
    private void sample(long now){
        if(disposed||!openingStarted)return;
        double elapsed=(now-started)/1_000_000d;
        if(closing){
            double t=clamp(elapsed/MarloModal.CLOSE_DURATION_MILLIS),e=t*t*t;
            scale=closeScale+(.94-closeScale)*e;opacity=closeOpacity*(1-e);double fade=clamp(elapsed/220d);scrim=closeScrim*(1-fade)*(1-fade);
        }else if(animator.isRunning()){
            double t=clamp(elapsed/MarloModal.OPEN_DURATION_MILLIS),u=t-1,e=1+2.5*u*u*u+1.5*u*u;
            scale=.86+.14*e;opacity=clamp(e);double fade=clamp(elapsed/300d);scrim=1-(1-fade)*(1-fade);
        }
    }
    private void tick(){
        if(disposed){animator.stop();return;}long now=System.nanoTime();sample(now);
        if(closing&&(Theme.reducedMotion||(now-started)/1_000_000d>=MarloModal.CLOSE_DURATION_MILLIS)){finishClose();return;}
        if(!closing&&(Theme.reducedMotion||(now-started)/1_000_000d>=MarloModal.OPEN_DURATION_MILLIS)){
            scale=opacity=scrim=1;snapshot=null;animator.stop();dialog.getGlassPane().setVisible(false);focus();
        }
        positionCard();backdrop.repaint();
    }
    private void focus(){if(initialFocus!=null&&initialFocus.isShowing()&&initialFocus.isEnabled())SwingUtilities.invokeLater(initialFocus::requestFocusInWindow);}
    public void close(Runnable afterClose){
        if(disposed||closing)return;
        if(!prepared||!dialog.isShowing()||Theme.reducedMotion){afterClose.run();return;}
        sample(System.nanoTime());this.afterClose=afterClose;closeScale=scale;closeOpacity=opacity;closeScrim=scrim;captureCard();
        closing=true;openingStarted=true;started=System.nanoTime();dialog.getGlassPane().setVisible(true);animator.restart();backdrop.repaint();
    }
    private void finishClose(){Runnable action=afterClose;afterClose=null;animator.stop();if(action!=null)action.run();else dialog.dispose();}
    /** Immediate resource/focus restoration for direct disposal or owner shutdown. */
    public void dispose(){
        if(disposed)return;disposed=true;animator.stop();snapshot=ownerImage=shadow=null;afterClose=null;opacity=scrim=0;
        owner.removeComponentListener(ownerChanges);if(ownerRoot!=null)ownerRoot.removeComponentListener(ownerChanges);owner.removeWindowListener(ownerLifetime);
        if(prepared&&owner.isDisplayable())owner.setEnabled(ownerWasEnabled);
        if(prepared&&ownerWasEnabled&&owner.isShowing()&&launchFocus!=null&&launchFocus.isShowing()&&launchFocus.isEnabled())SwingUtilities.invokeLater(launchFocus::requestFocusInWindow);
    }
    private static double clamp(double value){return Math.max(0,Math.min(1,value));}
    private Shape shape(){double width=card.getWidth()*scale,height=card.getHeight()*scale;return new RoundRectangle2D.Double(card.getX()+(card.getWidth()-width)/2d,card.getY()+(card.getHeight()-height)/2d,width,height,RADIUS*2*scale,RADIUS*2*scale);}

    private final class Backdrop extends JPanel {
        Backdrop(){super(null);setName("marlo-editor-backdrop");setOpaque(false);setDoubleBuffered(false);addMouseListener(new MouseAdapter(){public void mouseClicked(MouseEvent event){if(SwingUtilities.isLeftMouseButton(event)&&!shape().contains(event.getPoint())&&!isAnimating())requestClose.run();}});}
        @Override protected void paintComponent(Graphics graphics){
            Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);
            if(transparent){g.setComposite(AlphaComposite.Clear);g.fillRect(0,0,getWidth(),getHeight());g.setComposite(AlphaComposite.SrcOver);}
            if(ownerImage!=null)MotionRendering.drawImage(g,ownerImage,getWidth(),getHeight());
            Color shade=Theme.isDark()?Color.BLACK:new Color(50,24,14);g.setColor(new Color(shade.getRed(),shade.getGreen(),shade.getBlue(),(int)Math.round((Theme.isDark()?128:66)*clamp(scrim))));g.fillRect(0,0,getWidth(),getHeight());
            if(opacity>0){
                g.setComposite(AlphaComposite.SrcOver.derive((float)clamp(opacity)));ensureShadow();Graphics2D shadowG=(Graphics2D)g.create();
                shadowG.translate(card.getX()+card.getWidth()/2d,card.getY()+card.getHeight()/2d);shadowG.scale(scale,scale);shadowG.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                shadowG.drawImage(shadow,-card.getWidth()/2-SHADOW_PADDING,-card.getHeight()/2-SHADOW_PADDING,null);shadowG.dispose();
                Area uncovered=new Area(shape());uncovered.subtract(new Area(new RoundRectangle2D.Double(card.getX(),card.getY(),card.getWidth(),card.getHeight(),RADIUS*2,RADIUS*2)));g.setColor(Theme.PANEL);g.fill(uncovered);
            }
            g.dispose();startAfterPaint();
        }
        @Override protected void paintChildren(Graphics graphics){
            if(disposed||opacity<=0)return;Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);g.setComposite(AlphaComposite.SrcOver.derive((float)clamp(opacity)));g.clip(shape());
            MotionRendering.translate(g,card.getX(),card.getY());g.clip(new RoundRectangle2D.Double(0,0,card.getWidth(),card.getHeight(),RADIUS*2,RADIUS*2));
            if(snapshot==null){g.setColor(Theme.PANEL);g.fillRect(0,0,card.getWidth(),card.getHeight());MotionRendering.paintLive(card,g);}
            else MotionRendering.drawImage(g,snapshot,card.getWidth(),card.getHeight());g.dispose();
            Graphics2D border=(Graphics2D)graphics.create();Theme.quality(border);border.setComposite(AlphaComposite.SrcOver.derive((float)clamp(opacity)));border.setColor(Theme.LINE);border.setStroke(new BasicStroke(1));border.draw(shape());border.dispose();
        }
    }

    public static JButton closeButton(Runnable close){
        JButton button=new JButton(){
            @Override protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);if(getModel().isRollover()||getModel().isPressed()){g.setColor(Theme.WELL);g.fillOval(0,0,getWidth(),getHeight());}if(hasFocus()){g.setColor(Theme.ACCENT);g.setStroke(new BasicStroke(1.5f));g.drawOval(1,1,getWidth()-3,getHeight()-3);}g.setColor(Theme.INK);g.setStroke(new BasicStroke(1.4f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));double x=getWidth()/2d,y=getHeight()/2d;g.draw(new java.awt.geom.Line2D.Double(x-5,y-5,x+5,y+5));g.draw(new java.awt.geom.Line2D.Double(x+5,y-5,x-5,y+5));g.dispose();}
        };
        button.setName("marlo-editor-close");button.getAccessibleContext().setAccessibleName("Đóng");button.setToolTipText("Đóng");button.setPreferredSize(new Dimension(34,34));button.setBorder(new EmptyBorder(0,0,0,0));button.setOpaque(false);button.setContentAreaFilled(false);button.setBorderPainted(false);button.setFocusPainted(false);button.setRolloverEnabled(true);button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));button.addActionListener(event->close.run());return button;
    }
}
