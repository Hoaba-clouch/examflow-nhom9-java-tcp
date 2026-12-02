package vn.nhom9.quiz.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Marlo snav: one shared inset-clipped pill, not one background per item.
 * The leading edge travels in360ms power3.out, the trailing edge in550ms
 * power3.inOut; this difference produces the original liquid stretch.
 * Source: Marlo kit.jsx So(), shell.jsx _Component5(), .snav CSS.
 */
public final class NavRail extends JPanel {
    public static final int ITEM_HEIGHT=44, GAP=2, RADIUS=14;
    private final List<JComponent> items=new ArrayList<>();
    private final Timer timer;
    private int selected=-1,hovered=-1;
    private boolean active,entering,entrancePending;
    private long started;
    private double top,bottom,left,right,fromTop,fromBottom,fromLeft,fromRight,toTop,toBottom,toLeft,toRight;
    private boolean forward;

    public NavRail(){
        super(null);setOpaque(false);setAlignmentX(Component.LEFT_ALIGNMENT);
        timer=new Timer(16,e->{
            if(Theme.reducedMotion||!isShowing()){finish();return;}
            updateEdges();repaint();
        });timer.setCoalesce(true);
        addHierarchyListener(e->{
            if((e.getChangeFlags()&HierarchyEvent.SHOWING_CHANGED)!=0){
                if(isShowing()&&entrancePending)SwingUtilities.invokeLater(this::replayPill);
                else if(!isShowing())finish();
            }
        });
    }

    public JLabel addStep(String text,String icon){
        JLabel label=new JLabel(text,icon(icon),SwingConstants.LEFT);
        configure(label);return label;
    }
    public JButton addAction(String text,String icon,Runnable action){
        JButton button=new JButton(text,icon(icon));
        button.setContentAreaFilled(false);button.setBorderPainted(false);button.setFocusPainted(false);
        button.setHorizontalAlignment(SwingConstants.LEFT);button.setRolloverEnabled(true);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e->action.run());configure(button);return button;
    }
    private void configure(JComponent item){
        int index=items.size();items.add(item);add(item);
        item.setOpaque(false);item.setForeground(Theme.MUTED);
        item.setFont(Theme.semiboldFont(13.5f));
        item.setBorder(new EmptyBorder(0,12,0,12));
        if(item instanceof JLabel label)label.setIconTextGap(12);
        if(item instanceof AbstractButton button)button.setIconTextGap(12);
        item.addMouseListener(new MouseAdapter(){
            @Override public void mouseEntered(MouseEvent e){hovered=index;repaint();}
            @Override public void mouseExited(MouseEvent e){hovered=-1;repaint();}
        });
        item.addFocusListener(new FocusAdapter(){public void focusGained(FocusEvent e){repaint();}public void focusLost(FocusEvent e){repaint();}});
        revalidate();
    }
    public void select(int index){
        if(index<0||index>=items.size())throw new IllegalArgumentException("Invalid navigation index");
        boolean change=selected!=index;
        if(active)updateEdges();
        selected=index;updateTextColors();
        Rectangle target=itemBounds(index);
        toTop=target.y;toBottom=target.y+target.height;toLeft=target.x;toRight=target.x+target.width;
        if(!change||Theme.reducedMotion||!isShowing()||target.width<=0){snap();return;}
        fromTop=top;fromBottom=bottom;fromLeft=left;fromRight=right;
        // The edge facing the destination arrives first, just like GSAP So().
        forward=toTop>fromTop;started=System.nanoTime();active=true;entering=false;
        timer.restart();repaint();
    }
    public int getSelectedIndex(){return selected;}
    public boolean isAnimating(){return active;}
    public Rectangle2D getIndicatorBounds(){return new Rectangle2D.Double(left,top,Math.max(0,right-left),Math.max(0,bottom-top));}
    public void replayPill(){
        if(Theme.reducedMotion){finish();return;}
        if(!isShowing()){entrancePending=true;return;}
        if(selected<0)return;
        snap();entrancePending=false;entering=true;active=true;started=System.nanoTime();timer.restart();repaint();
    }
    public void finish(){timer.stop();active=false;entering=false;entrancePending=false;snap();}
    private void snap(){
        if(selected>=0){Rectangle r=itemBounds(selected);top=toTop=r.y;bottom=toBottom=r.y+r.height;left=toLeft=r.x;right=toRight=r.x+r.width;}
        if(!entering){active=false;timer.stop();}repaint();
    }
    private Rectangle itemBounds(int index){return new Rectangle(0,index*(ITEM_HEIGHT+GAP),getWidth(),ITEM_HEIGHT);}
    @Override public void doLayout(){
        boolean resized=false;
        for(int i=0;i<items.size();i++){Rectangle r=itemBounds(i);resized|=!r.equals(items.get(i).getBounds());items.get(i).setBounds(r);}
        if(resized)finish();
    }
    @Override public Dimension getPreferredSize(){return new Dimension(216,Math.max(0,items.size()*(ITEM_HEIGHT+GAP)-GAP));}
    @Override public Dimension getMinimumSize(){return new Dimension(180,getPreferredSize().height);}
    @Override public Dimension getMaximumSize(){return new Dimension(Integer.MAX_VALUE,getPreferredSize().height);}
    private static double inOut(double t){t=MotionEasing.clamp(t);return t<.5?8*t*t*t*t:1-Math.pow(-2*t+2,4)/2;}
    private static double mix(double a,double b,double p){return a+(b-a)*p;}
    private void updateEdges(){
        double millis=(System.nanoTime()-started)/1_000_000d;
        if(entering){if(millis>=1100)finish();return;}
        double leading=MotionEasing.power3Out(millis/360),trailing=inOut(millis/550),cross=inOut(millis/450);
        top=mix(fromTop,toTop,forward?trailing:leading);
        bottom=mix(fromBottom,toBottom,forward?leading:trailing);
        left=mix(fromLeft,toLeft,cross);right=mix(fromRight,toRight,cross);
        if(millis>=550)finish();
    }
    private void updateTextColors(){
        for(int i=0;i<items.size();i++){
            JComponent item=items.get(i);item.setForeground(i==selected?Theme.ON_THUMB:Theme.INK2);
            if(item instanceof AbstractButton button)button.setSelected(i==selected);
            item.getAccessibleContext().setAccessibleDescription(i==selected?"Mục hiện tại":"Mục điều hướng");
        }
    }
    @Override protected boolean isPaintingOrigin(){return true;}
    @Override protected void paintComponent(Graphics graphics){
        super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);
        if(hovered>=0&&hovered!=selected){Rectangle r=itemBounds(hovered);g.setColor(Theme.WELL);g.fillRoundRect(r.x,r.y,r.width,r.height,28,28);}
        if(selected>=0){
            double scale=1;
            if(entering&&!Theme.reducedMotion){double t=(System.nanoTime()-started)/1_000_000d-500;scale=.7+.3*MotionEasing.backOut(t/600,2.2);}
            double width=Math.max(0,right-left)*scale,height=Math.max(0,bottom-top)*scale,y=top+(bottom-top-height)/2;
            g.setColor(Theme.THUMB);g.fill(new RoundRectangle2D.Double(left,y,width,height,RADIUS*2,RADIUS*2));
        }
        g.dispose();
    }
    @Override protected void paintChildren(Graphics graphics){
        if(!entering||Theme.reducedMotion){super.paintChildren(graphics);return;}
        double elapsed=(System.nanoTime()-started)/1_000_000d;
        for(int i=0;i<items.size();i++){
            JComponent item=items.get(i);Rectangle r=item.getBounds();
            double p=MotionEasing.power3Out((elapsed-150-i*25)/500);
            if(p<=0)continue;
            Graphics2D g=(Graphics2D)graphics.create();
            // Keep each label opaque and at its normal font size. Pixel-aligned
            // movement avoids fractional resampling while the row slides in.
            g.translate(r.x,r.y);
            MotionRendering.translate(g,-12*(1-p),0);
            g.clipRect(0,0,r.width,r.height);MotionRendering.paintLive(item,g);g.dispose();
        }
    }
    @Override public void removeNotify(){finish();super.removeNotify();}

    /** The same18px, rounded line-icon vocabulary as Marlo's Lucide icons. */
    public static Icon icon(String name){return new Icon(){
        public int getIconWidth(){return 18;}public int getIconHeight(){return 18;}
        public void paintIcon(Component component,Graphics graphics,int x,int y){
            Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);g.translate(x,y);g.scale(.75,.75);
            g.setColor(component.getForeground());g.setStroke(new BasicStroke(1.8f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            switch(name){
                case "server"->{g.drawRoundRect(3,3,18,7,2,2);g.drawRoundRect(3,14,18,7,2,2);g.fillOval(6,6,2,2);g.fillOval(6,17,2,2);g.drawLine(17,6,18,6);g.drawLine(17,17,18,17);}
                case "database"->{g.drawOval(3,3,18,6);g.draw(new Arc2D.Double(3,9,18,6,180,180,Arc2D.OPEN));g.draw(new Arc2D.Double(3,15,18,6,180,180,Arc2D.OPEN));g.drawLine(3,6,3,18);g.drawLine(21,6,21,18);}
                case "user"->{g.drawOval(8,3,8,8);g.draw(new Arc2D.Double(4,14,16,13,0,180,Arc2D.OPEN));g.drawLine(4,20,4,21);g.drawLine(20,20,20,21);}
                case "users"->{g.drawOval(6,3,7,7);g.draw(new Arc2D.Double(2,14,15,12,0,180,Arc2D.OPEN));g.draw(new Arc2D.Double(13,3,8,7,-90,180,Arc2D.OPEN));g.draw(new Arc2D.Double(12,14,11,12,0,90,Arc2D.OPEN));}
                case "quiz"->{g.drawRoundRect(5,3,14,18,2,2);g.drawLine(9,8,15,8);g.drawLine(9,12,15,12);g.drawLine(9,16,12,16);}
                case "result"->{g.drawOval(6,2,12,12);g.drawLine(8,14,7,22);g.drawLine(7,22,12,19);g.drawLine(12,19,17,22);g.drawLine(17,22,16,14);g.drawLine(9,8,11,10);g.drawLine(11,10,15,6);}
                default->{Path2D p=new Path2D.Double();p.moveTo(2,12);p.lineTo(6,12);p.lineTo(9,4);p.lineTo(14,21);p.lineTo(17,12);p.lineTo(22,12);g.draw(p);}
            }g.dispose();
        }
    };}
}
