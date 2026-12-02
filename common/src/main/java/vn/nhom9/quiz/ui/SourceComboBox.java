package vn.nhom9.quiz.ui;

import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicComboPopup;
import javax.swing.plaf.basic.ComboPopup;
import java.awt.*;
import java.awt.event.*;

/** A rounded source selector with native combo-box focus, keyboard and popup behavior. */
public final class SourceComboBox extends JComboBox<String> {
    private boolean hovered;

    public SourceComboBox(String... choices) {
        super(choices);
        setOpaque(false);
        setFont(Theme.mediumFont(13));
        setBackground(Theme.CARD);
        setForeground(Theme.INK);
        setBorder(new SurfaceBorder());
        setRenderer(new SourceRenderer());
        setPreferredSize(new Dimension(220,46));
        setMaximumSize(new Dimension(Integer.MAX_VALUE,46));
        setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        addMouseListener(new MouseAdapter() {
            @Override public void mouseEntered(MouseEvent event) {hovered=true;repaint();}
            @Override public void mouseExited(MouseEvent event) {hovered=false;repaint();}
        });
        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) {repaint();}
            @Override public void focusLost(FocusEvent event) {repaint();}
        });
    }

    @Override public void updateUI() {setUI(new SourceUI());}

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);
        g.setColor(!isEnabled()?Theme.WELL:hovered||isPopupVisible()?Theme.PANEL:Theme.CARD);
        g.fillRoundRect(0,0,getWidth(),getHeight(),24,24);g.dispose();
        super.paintComponent(graphics);
    }

    private final class SourceUI extends BasicComboBoxUI {
        @Override protected JButton createArrowButton() {
            JButton button=new JButton() {
                @Override protected void paintComponent(Graphics graphics) {
                    Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);
                    g.setColor(SourceComboBox.this.isEnabled()?Theme.MUTED:Theme.blend(Theme.MUTED,Theme.WELL,.25f));
                    g.setStroke(new BasicStroke(1.65f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                    int x=getWidth()/2,y=getHeight()/2;
                    int direction=SourceComboBox.this.isPopupVisible()?-1:1;
                    g.drawLine(x-4,y-direction*2,x,y+direction*2);
                    g.drawLine(x,y+direction*2,x+4,y-direction*2);g.dispose();
                }
            };
            button.setName("source-chevron");
            button.setBorder(new EmptyBorder(0,0,0,0));
            button.setOpaque(false);button.setContentAreaFilled(false);button.setBorderPainted(false);
            button.setFocusable(false);button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            button.addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent event) {hovered=true;SourceComboBox.this.repaint();}
                @Override public void mouseExited(MouseEvent event) {hovered=false;SourceComboBox.this.repaint();}
            });
            return button;
        }
        @Override public void paintCurrentValueBackground(Graphics graphics,Rectangle bounds,boolean focus) { }
        @Override protected LayoutManager createLayoutManager() {
            return new ComboBoxLayoutManager() {
                @Override public void layoutContainer(Container parent) {
                    super.layoutContainer(parent);
                    Insets insets=comboBox.getInsets();
                    if(arrowButton!=null)arrowButton.setBounds(comboBox.getWidth()-insets.right-30,insets.top,
                            30,comboBox.getHeight()-insets.top-insets.bottom);
                }
            };
        }
        @Override protected ComboPopup createPopup() {
            return new BasicComboPopup(comboBox) {
                @Override protected void configurePopup() {
                    super.configurePopup();setOpaque(false);
                    setBorder(new AbstractBorder() {
                        @Override public Insets getBorderInsets(Component component) {return new Insets(5,5,5,5);}
                        @Override public Insets getBorderInsets(Component component,Insets insets) {insets.set(5,5,5,5);return insets;}
                        @Override public void paintBorder(Component component,Graphics graphics,int x,int y,int width,int height) {
                            Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);g.setColor(Theme.LINE2);
                            g.drawRoundRect(x,y,width-1,height-1,20,20);g.dispose();
                        }
                    });
                }
                @Override protected void configureScroller() {
                    super.configureScroller();scroller.setBorder(new EmptyBorder(0,0,0,0));
                    scroller.setViewportBorder(null);scroller.getViewport().setBackground(Theme.CARD);
                }
                @Override protected void paintComponent(Graphics graphics) {
                    Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);g.setColor(Theme.CARD);
                    g.fillRoundRect(0,0,getWidth(),getHeight(),20,20);g.dispose();super.paintComponent(graphics);
                }
            };
        }
    }

    private final class SourceRenderer extends DefaultListCellRenderer {
        private int index;
        private boolean highlighted;
        SourceRenderer() {putClientProperty("html.disable",Boolean.TRUE);setOpaque(false);}
        @Override public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focused) {
            super.getListCellRendererComponent(list,value,index,selected,focused);
            this.index=index;highlighted=selected;setOpaque(false);setFont(SourceComboBox.this.getFont());
            setForeground(SourceComboBox.this.isEnabled()?Theme.INK:Theme.MUTED);
            setBorder(index<0?new EmptyBorder(0,0,0,0):new EmptyBorder(9,12,9,34));return this;
        }
        @Override protected void paintComponent(Graphics graphics) {
            if(index>=0) {
                Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);
                if(highlighted) {g.setColor(Theme.PEACH);g.fillRoundRect(1,1,getWidth()-2,getHeight()-2,14,14);}
                if(index==SourceComboBox.this.getSelectedIndex()) {
                    g.setColor(Theme.ACCENT_TEXT);g.setStroke(new BasicStroke(1.7f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                    int x=getWidth()-20,y=getHeight()/2;g.drawLine(x-4,y,x-1,y+3);g.drawLine(x-1,y+3,x+5,y-4);
                }
                g.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    private static final class SurfaceBorder extends AbstractBorder {
        @Override public Insets getBorderInsets(Component component) {return new Insets(1,13,1,6);}
        @Override public Insets getBorderInsets(Component component,Insets insets) {insets.set(1,13,1,6);return insets;}
        @Override public void paintBorder(Component component,Graphics graphics,int x,int y,int width,int height) {
            SourceComboBox combo=(SourceComboBox)component;
            boolean focused=combo.isEnabled()&&(combo.hasFocus()||combo.isPopupVisible());
            Graphics2D g=(Graphics2D)graphics.create();Theme.quality(g);
            g.setColor(focused?Theme.ACCENT:Theme.LINE2);g.setStroke(new BasicStroke(focused?1.5f:1));
            g.drawRoundRect(x+1,y+1,width-3,height-3,23,23);g.dispose();
        }
    }
}
