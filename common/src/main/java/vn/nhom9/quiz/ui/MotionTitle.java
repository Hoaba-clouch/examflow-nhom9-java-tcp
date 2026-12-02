package vn.nhom9.quiz.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.LineBreakMeasurer;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.text.AttributedString;
import java.util.ArrayList;
import java.util.List;

/**
 * A wrapping, accessible native title whose letters rise through a line mask.
 * Marlo timing: yPercent115, duration850ms, power4.out, stagger22ms.
 * Letters stay at their native font size and orientation throughout the reveal.
 * The containing MotionPanel drives repainting; this component owns no timer.
 */
public final class MotionTitle extends JLabel {
    public static final int DURATION_MILLIS = 850;
    public static final int STAGGER_MILLIS = 22;
    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    private transient List<Line> lines;
    private transient int cachedWidth = -1;
    private transient Font cachedFont;
    private transient String cachedText;
    private transient int glyphCount;
    private transient int textHeight;
    private long timelineStart;
    private int delayMillis;
    private boolean revealing;

    public MotionTitle(String text, Font font, Color color) {
        super(text);
        setFont(font); setForeground(color); setOpaque(false);
        setAlignmentX(Component.LEFT_ALIGNMENT);
        putClientProperty("motion.role", "title");
        getAccessibleContext().setAccessibleName(text);
    }
    void begin(long startedNanos, int delay) {
        timelineStart = startedNanos; delayMillis = delay;
        revealing = !Theme.reducedMotion;
    }
    public void finish() { revealing = false; repaint(); }
    public boolean isAnimating() {
        return revealing && !Theme.reducedMotion && elapsed() < animationLengthMillis();
    }
    int animationLengthMillis() {
        ensureLayout(availableWidth());
        return delayMillis + DURATION_MILLIS + Math.max(0, glyphCount - 1) * STAGGER_MILLIS;
    }
    private double elapsed() { return (System.nanoTime() - timelineStart) / 1_000_000.0; }
    private int availableWidth() {
        int width = getWidth();
        if (getParent() != null) {
            Insets insets = getParent().getInsets();
            int parentWidth = getParent().getWidth() - insets.left - insets.right;
            if (parentWidth > 0) width = parentWidth;
        }
        Insets insets = getInsets();
        return Math.max(1, (width > 0 ? width : 600) - insets.left - insets.right);
    }
    private void ensureLayout(int width) {
        Font font = getFont() == null ? Theme.font(32, Font.BOLD) : getFont();
        String text = getText() == null ? "" : getText();
        if (lines != null && cachedWidth == width && font.equals(cachedFont) && text.equals(cachedText)) return;
        cachedWidth = width; cachedFont = font; cachedText = text;
        lines = new ArrayList<>(); glyphCount = 0;
        float y = 0;
        for (String paragraph : text.split("\\n", -1)) {
            if (paragraph.isEmpty()) { y += font.getLineMetrics("Ag", FRC).getHeight(); continue; }
            AttributedString attributed = new AttributedString(paragraph);
            attributed.addAttribute(TextAttribute.FONT, font);
            LineBreakMeasurer measurer = new LineBreakMeasurer(attributed.getIterator(), FRC);
            while (measurer.getPosition() < paragraph.length()) {
                int first = measurer.getPosition();
                TextLayout layout = measurer.nextLayout(Math.max(1, width));
                if (layout == null) break;
                int last = measurer.getPosition();
                String segment = paragraph.substring(first, last);
                char[] chars = segment.toCharArray();
                GlyphVector vector = font.layoutGlyphVector(FRC, chars, 0, chars.length, Font.LAYOUT_LEFT_TO_RIGHT);
                float lineHeight = layout.getAscent() + layout.getDescent() + layout.getLeading();
                int[] delays = new int[vector.getNumGlyphs()];
                GlyphVector[] glyphs = new GlyphVector[vector.getNumGlyphs()];
                for (int i = 0; i < delays.length; i++) {
                    int charIndex = Math.max(0, Math.min(chars.length - 1, vector.getGlyphCharIndex(i)));
                    delays[i] = glyphCount;
                    if (!Character.isWhitespace(chars[charIndex])) glyphCount++;
                    // Retain the shaped position, but use the font's native glyph
                    // rasterizer instead of filling a transformed vector outline.
                    glyphs[i] = font.createGlyphVector(FRC, new int[]{vector.getGlyphCode(i)});
                    glyphs[i].setGlyphPosition(0, vector.getGlyphPosition(i));
                }
                lines.add(new Line(glyphs, y, y + layout.getAscent(), lineHeight, delays));
                y += lineHeight;
            }
        }
        textHeight = Math.max(font.getSize(), (int)Math.ceil(y) + 2);
    }
    @Override public Dimension getPreferredSize() {
        int width = availableWidth(); ensureLayout(width); Insets insets = getInsets();
        return new Dimension(width + insets.left + insets.right, textHeight + insets.top + insets.bottom);
    }
    @Override public Dimension getMinimumSize() { return new Dimension(0, getPreferredSize().height); }
    @Override public Dimension getMaximumSize() { return new Dimension(Integer.MAX_VALUE, getPreferredSize().height); }
    @Override public void setBounds(int x, int y, int width, int height) {
        boolean changed = width != getWidth(); super.setBounds(x, y, width, height);
        if (changed && getParent() != null) SwingUtilities.invokeLater(() -> { if (getParent() != null) getParent().revalidate(); });
    }
    @Override protected void paintComponent(Graphics graphics) {
        Insets insets = getInsets();
        ensureLayout(Math.max(1, getWidth() - insets.left - insets.right));
        Graphics2D g = (Graphics2D)graphics.create(); Theme.quality(g);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.translate(insets.left, insets.top); g.setColor(getForeground());
        double millis = revealing && !Theme.reducedMotion ? elapsed() - delayMillis : Double.POSITIVE_INFINITY;
        for (Line line : lines) {
            for (int i = 0; i < line.glyphs().length; i++) {
                double t = (millis - line.delays()[i] * STAGGER_MILLIS) / DURATION_MILLIS;
                if (t <= 0) continue;
                double eased = MotionEasing.power4Out(t);
                Graphics2D letter = (Graphics2D)g.create();
                letter.clip(new java.awt.geom.Rectangle2D.Float(0, line.top(), cachedWidth + 3, line.height() + 2));
                // Snap only the motion delta to physical pixels, preserving the
                // font's original fractional glyph positions and baseline phase.
                MotionRendering.translate(letter, 0, line.height() * 1.15 * (1 - eased));
                letter.drawGlyphVector(line.glyphs()[i], 0, line.baseline());
                letter.dispose();
            }
        }
        g.dispose();
    }
    private record Line(GlyphVector[] glyphs, float top, float baseline, float height, int[] delays) {}
}
