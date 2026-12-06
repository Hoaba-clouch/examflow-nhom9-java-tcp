package vn.nhom9.quiz.ui;

import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.plaf.basic.BasicHTML;
import javax.swing.plaf.basic.BasicPasswordFieldUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.basic.BasicTextFieldUI;
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/** Marlo's actual Urbanist typeface and semantic light/dark design tokens. */
public final class Theme {
    private static volatile boolean dark;
    private static final Map<Integer,Color> LEGACY = new LinkedHashMap<>();
    public static final Color BG = token(0xE6E7EA,0x111213);
    public static final Color CARD = token(0xF5F5F6,0x1B1C1E);
    public static final Color WELL = token(0xECEDEF,0x222326);
    public static final Color CARD3 = token(0xE1E2E5,0x2C2D31);
    public static final Color PANEL = token(0xF7F7F8,0x1F2023);
    public static final Color INK = token(0x161718,0xF0F0F1);
    public static final Color THUMB = INK;
    public static final Color ON_THUMB = new SemanticColor(0xFFF5F5F6,0xFF161718);
    public static final Color INK2 = token(0x393B3F,0xD2D3D6);
    public static final Color MUTED = token(0x62656B,0xA0A3A9);
    public static final Color LINE = tokenAlpha(0x14161A,20,0xFFFFFF,18);
    public static final Color LINE2 = tokenAlpha(0x14161A,38,0xFFFFFF,36);
    public static final Color ACCENT = token(0xF29B23,0xF4A43A);
    public static final Color ACCENT_FROM = token(0xF8BD57,0xF8C062);
    public static final Color ACCENT_TO = token(0xEE8420,0xEF8A2A);
    public static final Color ACCENT_INK = new Color(0x1C1304);
    public static final Color ACCENT_TEXT = token(0x8F5404,0xF6B95E);
    public static final Color ACCENT_ON_INK = token(0xF29B23,0xB86206);
    public static final Color ACCENT_ON_HERO_PILL = token(0xF29B23,0x8F5404);
    public static final Color ACCENT_SOFT = tokenAlpha(0xF29B23,43,0xF4A43A,41);
    public static final Color PEACH = token(0xFDE2BD,0x5A3D17);
    public static final Color GOOD = token(0x1C7046,0x7FD6A2);
    public static final Color GOOD_SOFT = token(0xDCECE1,0x203E2D);
    public static final Color BAD = token(0xAD3622,0xF59B86);
    public static final Color BAD_SOFT = token(0xF9E2DE,0x45221C);
    public static final Color INFO = token(0x285B91,0x9FC4EE);
    public static volatile boolean reducedMotion = false;
    private static final Font REGULAR=loadFont("Regular"), MEDIUM=loadFont("Medium"),
            SEMIBOLD=loadFont("SemiBold"), BOLD=loadFont("Bold");

    static {
        LEGACY.put(0xFFDADBDF,LINE2);
        LEGACY.put(0xFFFBE6C8,PEACH);
        LEGACY.put(0xFFFFFFFF,PANEL);
        LEGACY.put(0xFFEEEEF0,WELL);
        LEGACY.put(0xFFDFE0E4,CARD3);
        LEGACY.put(0xFF35373B,INK2);
        LEGACY.put(0xFFF7B34D,ACCENT_FROM);
        LEGACY.put(0xFF8F5404,ACCENT_TEXT);
        LEGACY.put(0xFF73562D,token(0x73562D,0xE5BA80));
        LEGACY.put(0xFF39342A,token(0x39342A,0xFDE2BD));
        LEGACY.put(0xFFBABCBE,token(0xBABCBE,0x50535A));
        LEGACY.put(0xFFC2C4CA,token(0xC2C4CA,0x60636A));
        LEGACY.put(0xFFDCECE1,token(0xDCECE1,0x203E2D));
    }

    private Theme() { }
    private static Color token(int light,int night) {
        Color color=new SemanticColor(0xFF000000|light,0xFF000000|night);
        LEGACY.put(0xFF000000|light,color);return color;
    }
    private static Color tokenAlpha(int light,int lightAlpha,int night,int darkAlpha) {
        Color color=new SemanticColor((lightAlpha<<24)|light,(darkAlpha<<24)|night);
        LEGACY.put((lightAlpha<<24)|light,color);return color;
    }
    public static boolean isDark() {return dark;}
    /** Changes colors only; the caller chooses circular reveal or immediate repaint. */
    public static void setDark(boolean value) {dark=value;installDefaults();}
    /** Converts legacy constants to stable roles; unknown decorative art remains unchanged. */
    public static Color resolve(Color color) {
        if(color==null||color instanceof SemanticColor)return color;
        return LEGACY.getOrDefault(color.getRGB(),color);
    }
    public static void install() {
        try {UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());}
        catch(Exception ignored) { }
        for(Object key:UIManager.getDefaults().keySet())
            if(UIManager.get(key) instanceof javax.swing.plaf.FontUIResource)UIManager.put(key,mediumFont(14));
        installDefaults();
    }
    private static void installDefaults() {
        String[] surfaces={"Panel.background","Viewport.background","TextField.background",
                "PasswordField.background","FormattedTextField.background","TextArea.background",
                "ComboBox.background","List.background","Table.background","Menu.background",
                "MenuItem.background","PopupMenu.background","OptionPane.background"};
        for(String key:surfaces)UIManager.put(key,CARD);
        String[] foregrounds={"Label.foreground","TextField.foreground","PasswordField.foreground",
                "FormattedTextField.foreground","TextArea.foreground","ComboBox.foreground",
                "CheckBox.foreground","List.foreground","Table.foreground","Menu.foreground",
                "MenuItem.foreground","OptionPane.messageForeground"};
        for(String key:foregrounds)UIManager.put(key,INK);
        UIManager.put("TextField.inactiveBackground",WELL);UIManager.put("TextField.inactiveForeground",MUTED);
        UIManager.put("PasswordField.inactiveBackground",WELL);UIManager.put("PasswordField.inactiveForeground",MUTED);
        UIManager.put("ComboBox.disabledBackground",WELL);UIManager.put("ComboBox.disabledForeground",MUTED);
        UIManager.put("Button.select",WELL);UIManager.put("CheckBox.background",CARD);
        UIManager.put("CheckBox.select",ACCENT);UIManager.put("CheckBox.focus",ACCENT);
        UIManager.put("ComboBox.selectionBackground",PEACH);UIManager.put("ComboBox.selectionForeground",INK);
        UIManager.put("List.selectionBackground",PEACH);UIManager.put("List.selectionForeground",INK);
        UIManager.put("Table.selectionBackground",PEACH);UIManager.put("Table.selectionForeground",INK);
        UIManager.put("TableHeader.background",WELL);UIManager.put("TableHeader.foreground",MUTED);
        UIManager.put("ScrollPane.border",BorderFactory.createEmptyBorder());UIManager.put("ScrollBar.width",8);
        UIManager.put("ScrollBar.background",CARD);UIManager.put("ScrollBar.thumb",CARD3);
        UIManager.put("ToolTip.background",INK);UIManager.put("ToolTip.foreground",CARD);
    }

    /** Updates live widgets in place, retaining documents, selections, models and focus. */
    public static void applyTo(Component root) {
        if(root==null)return;
        if(!SwingUtilities.isEventDispatchThread())throw new IllegalStateException("Apply themes on the Swing event thread.");
        applyOne(root);
        if(root instanceof Container container)for(Component child:container.getComponents())applyTo(child);
        root.repaint();
    }
    private static void applyOne(Component component) {
        component.setForeground(resolve(component.getForeground()));component.setBackground(resolve(component.getBackground()));
        if(component instanceof JLabel label&&label.getText()!=null&&BasicHTML.isHTMLString(label.getText()))
            BasicHTML.updateRenderer(label,label.getText());
        if(component instanceof AbstractButton button&&button.getText()!=null&&BasicHTML.isHTMLString(button.getText()))
            BasicHTML.updateRenderer(button,button.getText());
        if(component instanceof JTextComponent text) {
            text.setCaretColor(INK);text.setDisabledTextColor(MUTED);text.setSelectionColor(PEACH);text.setSelectedTextColor(INK);
            if(component instanceof JTextField)text.setBackground(CARD);
        }
        if(component instanceof JTable table) {
            table.setSelectionBackground(PEACH);table.setSelectionForeground(INK);table.setGridColor(LINE);
            if(table.getDefaultRenderer(Object.class) instanceof Component renderer) {renderer.setBackground(CARD);renderer.setForeground(INK);}
            applyOne(table.getTableHeader());
        }
        if(component instanceof JComboBox<?> combo) {
            combo.setBackground(CARD);combo.setForeground(INK);
            for(Component child:combo.getComponents()) {child.setBackground(WELL);child.setForeground(INK);}
        }
        if(component instanceof JScrollBar scroll) {
            scroll.setOpaque(false);
            scroll.setBackground(CARD);
            if(!Boolean.TRUE.equals(scroll.getClientProperty("theme.scrollbar"))) {
                scroll.setUI(new BasicScrollBarUI() {
                    @Override protected void configureScrollBarColors() {thumbColor=CARD3;trackColor=CARD;}
                    @Override protected JButton createDecreaseButton(int orientation) {return emptyScrollButton();}
                    @Override protected JButton createIncreaseButton(int orientation) {return emptyScrollButton();}
                    @Override protected void paintTrack(Graphics g,JComponent c,Rectangle rect) { }
                    @Override protected void paintThumb(Graphics g,JComponent c,Rectangle rect) {
                        if(rect.isEmpty()||!scrollbar.isEnabled())return;
                        Graphics2D copy=(Graphics2D)g.create();quality(copy);copy.setColor(scrollbar.getValueIsAdjusting()?MUTED:CARD3);
                        copy.fillRoundRect(rect.x+1,rect.y+1,Math.max(2,rect.width-2),Math.max(2,rect.height-2),8,8);copy.dispose();
                    }
                });
                scroll.putClientProperty("theme.scrollbar",Boolean.TRUE);
            }
        }
    }
    private static JButton emptyScrollButton() {
        JButton button=new JButton();button.setPreferredSize(new Dimension(0,0));button.setMinimumSize(new Dimension(0,0));button.setMaximumSize(new Dimension(0,0));return button;
    }
    private static Font loadFont(String weight) {
        try(InputStream stream=Theme.class.getResourceAsStream("fonts/ExamFlowUrbanist-"+weight+".ttf")) {
            if(stream!=null)return Font.createFont(Font.TRUETYPE_FONT,stream);
        }catch(Exception ignored) { }
        return new Font("Segoe UI",weight.equals("Bold")?Font.BOLD:Font.PLAIN,14);
    }
    public static Font font(int size,int style) {return font((float)size,style);}
    public static Font font(float size,int style) {
        Font face=(style&Font.BOLD)!=0?BOLD:REGULAR;
        return face.deriveFont((style&Font.ITALIC)!=0?Font.ITALIC:Font.PLAIN,size);
    }
    public static Font mediumFont(float size) {return MEDIUM.deriveFont(size);}
    public static Font semiboldFont(float size) {return SEMIBOLD.deriveFont(size);}
    public static JLabel label(String text,int size,Color color,boolean bold) {
        JLabel label=new JLabel(text) {
            @Override public Dimension getPreferredSize() {
                Dimension d=super.getPreferredSize();
                String value=getText();
                if(value==null||value.isEmpty()||BasicHTML.isHTMLString(value))return d;
                return new Dimension(d.width+6,d.height);
            }
        };
        label.setFont(bold?semiboldFont(size):mediumFont(size));label.setForeground(resolve(color));return label;
    }
    public static JCheckBox checkbox(String text,boolean selected) {
        JCheckBox box=new JCheckBox(text,selected);
        box.setOpaque(false);box.setFocusPainted(false);box.setRolloverEnabled(true);
        box.setIconTextGap(8);box.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        box.setIcon(new CheckIcon(false));box.setSelectedIcon(new CheckIcon(true));
        box.setDisabledIcon(new CheckIcon(false));box.setDisabledSelectedIcon(new CheckIcon(true));
        box.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) {box.repaint();}
            @Override public void focusLost(FocusEvent event) {box.repaint();}
        });
        return box;
    }
    private static final class CheckIcon implements Icon {
        private final boolean checked;
        CheckIcon(boolean checked) {this.checked=checked;}
        @Override public int getIconWidth() {return 16;}
        @Override public int getIconHeight() {return 16;}
        @Override public void paintIcon(Component c,Graphics graphics,int x,int y) {
            AbstractButton b=c instanceof AbstractButton btn?btn:null;
            boolean enabled=c==null||c.isEnabled();
            boolean focused=c!=null&&c.hasFocus();
            boolean hover=b!=null&&b.getModel().isRollover()&&enabled;
            Graphics2D g=(Graphics2D)graphics.create();quality(g);
            if(checked) {
                Color fill=enabled?ACCENT:blend(ACCENT,CARD,.55f);
                g.setColor(fill);g.fillRoundRect(x+1,y+1,14,14,5,5);
                g.setColor(enabled?ACCENT_INK:MUTED);
                g.setStroke(new BasicStroke(1.85f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                g.drawLine(x+4,y+8,x+7,y+11);g.drawLine(x+7,y+11,x+12,y+5);
            }else {
                g.setColor(!enabled?WELL:(hover?PANEL:CARD));g.fillRoundRect(x+1,y+1,14,14,5,5);
                g.setColor(focused?ACCENT:(enabled?LINE2:LINE));
                g.setStroke(new BasicStroke(focused?1.5f:1.1f));g.drawRoundRect(x+1,y+1,13,13,5,5);
            }
            if(focused&&checked) {
                g.setColor(INK);g.setStroke(new BasicStroke(1.2f));g.drawRoundRect(x,y,15,15,6,6);
            }
            g.dispose();
        }
    }
    public static JPanel column() {
        JPanel panel=new JPanel() {
            @Override protected void addImpl(Component component,Object constraints,int index) {
                if(component instanceof JComponent child)child.setAlignmentX(Component.LEFT_ALIGNMENT);
                super.addImpl(component,constraints,index);
            }
        };
        panel.setOpaque(false);panel.setAlignmentX(Component.LEFT_ALIGNMENT);panel.setLayout(new BoxLayout(panel,BoxLayout.Y_AXIS));return panel;
    }
    public static JPanel row(int gap) {JPanel panel=new JPanel(new FlowLayout(FlowLayout.LEFT,gap,0));panel.setOpaque(false);return panel;}
    public static JTextField field(String text) {JTextField field=new JTextField(text);decorate(field);return field;}
    public static JTextField compactField(String text,String placeholder) {
        JTextField field=new JTextField(text);
        decorate(field,7,12,40,13f);
        if(placeholder!=null&&!placeholder.isEmpty())field.putClientProperty("theme.placeholder",placeholder);
        return field;
    }
    public static void decorate(JTextField field) {decorate(field,11,13,46,14f);}
    private static void decorate(JTextField field,int padY,int padX,int height,float fontSize) {
        if(field instanceof JPasswordField) {
            field.setUI(new BasicPasswordFieldUI() {@Override protected void paintBackground(Graphics g) {paintInputBackground(g,getComponent());}});
        }else {
            field.setUI(new BasicTextFieldUI() {@Override protected void paintBackground(Graphics g) {paintInputBackground(g,getComponent());}});
        }
        field.setFont(mediumFont(fontSize));field.setForeground(INK);field.setBackground(CARD);field.setCaretColor(INK);
        field.setDisabledTextColor(MUTED);field.setSelectionColor(PEACH);field.setSelectedTextColor(INK);
        field.setBorder(new InputBorder(padY,padX));field.setPreferredSize(new Dimension(180,height));field.setMaximumSize(new Dimension(Integer.MAX_VALUE,height));
        field.addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent event) {field.repaint();}
            @Override public void focusLost(FocusEvent event) {field.repaint();}
        });
    }
    private static void paintInputBackground(Graphics graphics,JTextComponent field) {
        Graphics2D g=(Graphics2D)graphics.create();quality(g);g.setColor(field.isEnabled()?CARD:WELL);
        g.fillRoundRect(0,0,field.getWidth(),field.getHeight(),24,24);
        Object hint=field.getClientProperty("theme.placeholder");
        if(hint instanceof String placeholder&&!placeholder.isEmpty()&&field.getDocument().getLength()==0) {
            Insets insets=field.getInsets();
            g.setFont(field.getFont());g.setColor(MUTED);
            FontMetrics fm=g.getFontMetrics();
            int y=(field.getHeight()-fm.getHeight())/2+fm.getAscent();
            g.clipRect(insets.left,0,Math.max(0,field.getWidth()-insets.left-insets.right),field.getHeight());
            g.drawString(placeholder,insets.left,y);
        }
        g.dispose();
    }
    private static final class InputBorder extends AbstractBorder {
        private final int padY,padX;
        InputBorder(int padY,int padX) {this.padY=padY;this.padX=padX;}
        @Override public Insets getBorderInsets(Component c) {return new Insets(padY,padX,padY,padX);}
        @Override public Insets getBorderInsets(Component c,Insets insets) {insets.set(padY,padX,padY,padX);return insets;}
        @Override public void paintBorder(Component c,Graphics graphics,int x,int y,int width,int height) {
            Graphics2D g=(Graphics2D)graphics.create();quality(g);g.setColor(c.hasFocus()?ACCENT:LINE2);
            g.setStroke(new BasicStroke(c.hasFocus()?1.5f:1));g.drawRoundRect(x+1,y+1,width-3,height-3,23,23);g.dispose();
        }
    }
    public static String html(String text) {return text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\n","<br>");}
    public static void quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
    }
    public static Color blend(Color a,Color b,float value) {
        value=Math.max(0,Math.min(1,value));a=resolve(a);b=resolve(b);
        return new Color((int)(a.getRed()+(b.getRed()-a.getRed())*value),(int)(a.getGreen()+(b.getGreen()-a.getGreen())*value),
                (int)(a.getBlue()+(b.getBlue()-a.getBlue())*value),(int)(a.getAlpha()+(b.getAlpha()-a.getAlpha())*value));
    }
    /** Clamp preferred window dimensions to the OS logical work area (already DPI-scaled). */
    public static Dimension initialWindowSize(int preferredWidth,int preferredHeight) {
        Rectangle bounds=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        int width=Math.max(1,bounds.width-24);
        int height=Math.max(1,bounds.height-24);
        return new Dimension(Math.min(preferredWidth,width),Math.min(preferredHeight,height));
    }
    /** A stable role reference, also retained by custom Java2D paint code. */
    private static final class SemanticColor extends Color {
        private final int light,night;
        SemanticColor(int light,int night) {super(light,true);this.light=light;this.night=night;}
        @Override public int getRGB() {return dark?night:light;}
        @Override public int getRed() {return (getRGB()>>16)&255;}
        @Override public int getGreen() {return (getRGB()>>8)&255;}
        @Override public int getBlue() {return getRGB()&255;}
        @Override public int getAlpha() {return (getRGB()>>>24)&255;}
        @Override public int getTransparency() {int alpha=getAlpha();return alpha==255?OPAQUE:alpha==0?BITMASK:TRANSLUCENT;}
        @Override public float[] getRGBComponents(float[] components) {
            float[] values=components==null?new float[4]:components;
            values[0]=getRed()/255f;values[1]=getGreen()/255f;values[2]=getBlue()/255f;values[3]=getAlpha()/255f;return values;
        }
        @Override public float[] getRGBColorComponents(float[] components) {
            float[] values=components==null?new float[3]:components;
            values[0]=getRed()/255f;values[1]=getGreen()/255f;values[2]=getBlue()/255f;return values;
        }
    }
}
