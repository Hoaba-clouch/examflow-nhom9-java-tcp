package vn.nhom9.quiz.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.HierarchyEvent;

/** A quiet question-only update: native text, no fade, scale or stagger. */
public final class QuestionTransition extends JPanel {
    public static final int DURATION_MILLIS = 160;
    public static final int DISTANCE = 6;
    private final Timer timer;
    private long startedNanos;
    private boolean active;

    public QuestionTransition() {
        super(new BorderLayout());
        setOpaque(false);
        timer = new Timer(16, event -> {
            if (Theme.reducedMotion || !isShowing()
                    || System.nanoTime() - startedNanos >= DURATION_MILLIS * 1_000_000L) finish();
            else repaint();
        });
        timer.setCoalesce(true);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) finish();
        });
    }

    public void replace(JComponent view, boolean animate) {
        if (view == null) throw new IllegalArgumentException("A question view is required");
        finish();
        removeAll();
        add(view, BorderLayout.CENTER);
        revalidate();
        if (animate && !Theme.reducedMotion && isShowing()) {
            startedNanos = System.nanoTime();
            active = true;
            timer.start();
        }
        repaint();
    }

    public boolean isAnimating() { return active && !Theme.reducedMotion; }

    public double offsetY() {
        if (!isAnimating()) return 0;
        double t = Math.min(1, (System.nanoTime() - startedNanos) / (DURATION_MILLIS * 1_000_000d));
        return DISTANCE * Math.pow(1 - t, 3);
    }

    public void finish() { timer.stop(); active = false; repaint(); }

    @Override protected boolean isPaintingOrigin() { return true; }

    @Override protected void paintChildren(Graphics graphics) {
        if (!isAnimating()) { super.paintChildren(graphics); return; }
        for (Component child : getComponents()) {
            if (!(child instanceof JComponent component) || !child.isVisible()) continue;
            Graphics2D layer = (Graphics2D)graphics.create();
            layer.translate(child.getX(), child.getY());
            MotionRendering.translate(layer, 0, offsetY());
            layer.clipRect(0, 0, child.getWidth(), child.getHeight());
            MotionRendering.paintLive(component, layer);
            layer.dispose();
        }
    }

    @Override public void removeNotify() { finish(); super.removeNotify(); }
}
