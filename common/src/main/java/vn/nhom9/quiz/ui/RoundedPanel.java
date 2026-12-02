package vn.nhom9.quiz.ui;

import javax.swing.*;
import java.awt.*;

public class RoundedPanel extends JPanel {
    private final int radius;
    private Color fill;
    public RoundedPanel(Color fill, int radius) { this(fill, radius, new BorderLayout()); }
    public RoundedPanel(Color fill, int radius, LayoutManager layout) {
        super(layout);
        this.fill=Theme.resolve(fill); this.radius=radius;
        setOpaque(false);setAlignmentX(Component.LEFT_ALIGNMENT);
    }
    public void setFill(Color color) { fill=Theme.resolve(color); repaint(); }
    protected void paintComponent(Graphics graphics) {
        Graphics2D g=(Graphics2D) graphics.create();
        Theme.quality(g);
        g.setColor(Theme.resolve(fill));
        // Public radius matches CSS border-radius; Java2D expects an arc diameter.
        g.fillRoundRect(0,0,getWidth(),getHeight(),radius*2,radius*2);
        g.dispose();
        super.paintComponent(graphics);
    }
}
