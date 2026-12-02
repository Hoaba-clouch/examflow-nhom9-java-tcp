package vn.nhom9.quiz.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.plaf.metal.MetalButtonUI;
import javax.swing.text.View;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

/** A keyboard-accessible native button with a small eased hover transition. */
public class ActionButton extends JButton {
    private final Color base, hover, text;
    private float progress;
    private float target;
    private final Timer animator;
    private final Timer clickAnimator;
    private long clickStarted;
    private float clickScale=1;
    public ActionButton(String label, Color base, Color hover, Color text) {
        super(label);
        this.base=Theme.resolve(base); this.hover=Theme.resolve(hover); this.text=Theme.resolve(text);
        setFont(Theme.semiboldFont(13.5f));
        setForeground(this.text);
        setContentAreaFilled(false); setBorderPainted(false); setFocusPainted(false); setOpaque(false);
        setBorder(new EmptyBorder(12,20,12,20));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        setPreferredSize(new Dimension(200,46));
        animator=new Timer(16,e->{ progress+=(target-progress)*0.24f; if(Math.abs(progress-target)<0.01f){progress=target;((Timer)e.getSource()).stop();} repaint(); });
        // Marlo's wide-button feedback: .97 -> 1, 400 ms, back.out(2).
        clickAnimator=new Timer(16,e->{
            if(Theme.reducedMotion){clickScale=1;((Timer)e.getSource()).stop();repaint();return;}
            double t=Math.min(1,(System.nanoTime()-clickStarted)/400_000_000d);
            double u=t-1,eased=1+3*u*u*u+2*u*u;
            clickScale=(float)(0.97+0.03*eased);
            repaint();
            if(t>=1){clickScale=1;((Timer)e.getSource()).stop();}
        });
        addActionListener(e->{if(!Theme.reducedMotion&&isShowing()){
            clickStarted=System.nanoTime();clickScale=.97f;clickAnimator.restart();repaint();
        }});
        addMouseListener(new MouseAdapter(){
            public void mouseEntered(MouseEvent e){ animate(1); }
            public void mouseExited(MouseEvent e){ animate(0); }
        });
        addFocusListener(new FocusAdapter(){public void focusGained(FocusEvent e){repaint();}public void focusLost(FocusEvent e){repaint();}});
    }
    public static ActionButton primary(String label){return new ActionButton(label,Theme.INK,Theme.INK2,Theme.CARD);}
    public static ActionButton accent(String label){return new ActionButton(label,Theme.ACCENT,Theme.ACCENT_FROM,Theme.ACCENT_INK);}
    public static ActionButton secondary(String label){return new ActionButton(label,Theme.WELL,Theme.CARD3,Theme.INK);}
    @Override public void updateUI(){setUI(new ContrastButtonUI());}
    private void animate(float value){target=value;if(Theme.reducedMotion){progress=value;repaint();}else animator.start();}
    protected void paintComponent(Graphics graphics){
        Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);
        // Bounce only the artwork. Text and icons keep their native font size and
        // on-screen rendering path instead of being resampled with the button.
        if(!Theme.reducedMotion&&Math.abs(clickScale-1)>=0.0001f){
            g.translate(getWidth()*(1-clickScale)/2,getHeight()*(1-clickScale)/2);
            g.scale(clickScale,clickScale);
        }
        Color fill=paintedFill();
        g.setColor(fill);g.fillRoundRect(0,0,getWidth(),getHeight(),26,26);
        if(hasFocus()){g.setColor(Theme.ACCENT);g.setStroke(new BasicStroke(2));g.drawRoundRect(2,2,getWidth()-5,getHeight()-5,24,24);}
        g.dispose();setForeground(isEnabled()?Theme.resolve(text):disabledForeground(fill));super.paintComponent(graphics);
    }
    private Color paintedFill(){
        Color fill=Theme.blend(base,hover,progress);
        if(!isEnabled())fill=Theme.blend(fill,Theme.CARD,0.55f);
        return getModel().isPressed()?Theme.blend(fill,Theme.ACCENT,0.15f):fill;
    }
    private static Color disabledForeground(Color fill){
        // Retain the muted theme role wherever it is readable on the actual fill.
        for(Color candidate:new Color[]{Theme.MUTED,Theme.INK,Theme.CARD})
            if(contrast(candidate,fill)>=4.5)return candidate;
        return contrast(Color.BLACK,fill)>=contrast(Color.WHITE,fill)?Color.BLACK:Color.WHITE;
    }
    private static double contrast(Color a,Color b){
        double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);
    }
    private static double luminance(Color color){
        return .2126*linear(color.getRed())+.7152*linear(color.getGreen())+.0722*linear(color.getBlue());
    }
    private static double linear(int value){double c=value/255d;return c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);}

    /** Theme.install uses Metal; keep its native glyph layout, AA and mnemonic drawing. */
    private final class ContrastButtonUI extends MetalButtonUI {
        private View htmlView;
        private String htmlText;
        private Font htmlFont;
        private int htmlColor;
        // Metal ignores JButton.foreground when disabled. Scope the fix to this button.
        @Override protected Color getDisabledTextColor(){return getForeground();}
        @Override public void paint(Graphics graphics,JComponent component){
            if(isEnabled()||!(getClientProperty(BasicHTML.propertyKey) instanceof View)){
                super.paint(graphics,component);return;
            }
            // GlyphView otherwise reads the unrelated global textInactiveText color.
            // An enabled label supplies the same native HTML view without enabling this button.
            if(htmlView==null||!getText().equals(htmlText)||!getFont().equals(htmlFont)||getForeground().getRGB()!=htmlColor){
                JLabel label=new JLabel();label.setFont(getFont());label.setForeground(getForeground());
                htmlView=BasicHTML.createHTMLView(label,getText());htmlText=getText();htmlFont=getFont();htmlColor=getForeground().getRGB();
            }
            Insets insets=getInsets();
            Rectangle view=new Rectangle(insets.left,insets.top,getWidth()-insets.left-insets.right,getHeight()-insets.top-insets.bottom);
            Rectangle icon=new Rectangle(),text=new Rectangle();
            SwingUtilities.layoutCompoundLabel(ActionButton.this,graphics.getFontMetrics(getFont()),getText(),getIcon(),
                    getVerticalAlignment(),getHorizontalAlignment(),getVerticalTextPosition(),getHorizontalTextPosition(),
                    view,icon,text,getIconTextGap());
            if(getIcon()!=null)paintIcon(graphics,component,icon);
            htmlView.paint(graphics,text);
        }
        @Override protected void paintIcon(Graphics graphics,JComponent component,Rectangle bounds){
            if(isEnabled()||bounds.isEmpty()){super.paintIcon(graphics,component,bounds);return;}
            // Preserve Metal's selected/explicit disabled-icon choice and its transparency.
            // Render the icon mask at device resolution; text never enters an image buffer.
            Graphics2D source=(Graphics2D)graphics;
            AffineTransform transform=source.getTransform();
            Icon disabled=isSelected()?getDisabledSelectedIcon():getDisabledIcon();
            if(disabled==null&&isSelected())disabled=getSelectedIcon();
            if(disabled==null)disabled=getDisabledIcon();
            Rectangle extent=new Rectangle(bounds);
            if(disabled!=null){extent.width=Math.max(extent.width,disabled.getIconWidth());extent.height=Math.max(extent.height,disabled.getIconHeight());}
            Rectangle device=transform.createTransformedShape(extent).getBounds();
            if(device.isEmpty())return;
            BufferedImage mask=new BufferedImage(device.width,device.height,BufferedImage.TYPE_INT_ARGB);
            Graphics2D ink=mask.createGraphics();ink.setRenderingHints(source.getRenderingHints());
            ink.translate(-device.x,-device.y);ink.transform(transform);
            super.paintIcon(ink,component,bounds);
            ink.setTransform(new AffineTransform());ink.setComposite(AlphaComposite.SrcIn);
            ink.setColor(getForeground());ink.fillRect(0,0,device.width,device.height);ink.dispose();
            Graphics2D output=(Graphics2D)source.create();output.setTransform(new AffineTransform());
            output.drawImage(mask,device.x,device.y,null);output.dispose();
        }
    }
    public void removeNotify(){animator.stop();clickAnimator.stop();clickScale=1;super.removeNotify();}
}
