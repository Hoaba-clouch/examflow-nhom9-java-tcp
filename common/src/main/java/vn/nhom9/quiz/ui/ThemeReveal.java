package vn.nhom9.quiz.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;

/**
 * Native equivalent of Marlo shell.jsx bt(): the new theme grows from the
 * triggering button, 450 ms, cubic-bezier(.65,0,.35,1). No UI is rebuilt and
 * no network request, exam timer or field document is replaced.
 */
public final class ThemeReveal {
    public static final int DURATION_MILLIS = 450;
    private static final String STATE = "examflow.themeReveal";
    private static final String TOGGLE = "examflow.themeToggle";

    private ThemeReveal() { }

    public static ActionButton createToggle(JFrame frame) {
        ActionButton button = ActionButton.secondary("");
        button.setName("theme-toggle");
        button.putClientProperty(TOGGLE, Boolean.TRUE);
        button.setIcon(new ThemeIcon());
        button.setIconTextGap(6);
        button.setFont(Theme.font(12, Font.BOLD));
        button.setBorder(new EmptyBorder(7, 12, 7, 12));
        button.setPreferredSize(new Dimension(94, 34));
        updateToggle(button);
        button.addActionListener(event -> toggle(frame, button));
        return button;
    }

    public static void toggle(JFrame frame, JComponent trigger) {
        requireEdt();
        finish(frame);
        JRootPane root = frame.getRootPane();
        int width = root.getWidth(), height = root.getHeight();
        Point origin = trigger != null && trigger.isShowing()
                ? SwingUtilities.convertPoint(trigger, trigger.getWidth() / 2, trigger.getHeight() / 2, root)
                : new Point(Math.max(0, width - 40), 40);
        origin.x = Math.max(0, Math.min(width, origin.x));
        origin.y = Math.max(0, Math.min(height, origin.y));
        double limit = Math.hypot(Math.max(origin.x, width - origin.x),
                Math.max(origin.y, height - origin.y));

        boolean animate = !Theme.reducedMotion && frame.isShowing() && width > 0 && height > 0;
        BufferedImage before = animate ? capture(root) : null;
        Theme.setDark(!Theme.isDark());
        Theme.applyTo(frame.getContentPane());
        updateToggles(frame.getContentPane());
        frame.getContentPane().revalidate();

        Reveal state = new Reveal(frame, origin, limit);
        root.putClientProperty(STATE, state);
        if (!animate) {
            state.finish();
            root.repaint();
            return;
        }
        BufferedImage after = capture(root);
        state.before = before;
        state.after = after;
        state.previousGlass = frame.getGlassPane();
        state.previousGlassVisible = state.previousGlass.isVisible();
        state.overlay = new RevealLayer(state);
        frame.setGlassPane(state.overlay);
        state.overlay.setVisible(true);
        state.started = System.nanoTime();
        state.running = true;
        state.timer = new Timer(1000 / 60, event -> {
            if (!frame.isDisplayable() || Theme.reducedMotion) {
                state.finish();
                return;
            }
            state.progress = Math.min(1, (System.nanoTime() - state.started) / (DURATION_MILLIS * 1_000_000d));
            state.radius = limit * easedProgress(state.progress);
            state.overlay.repaint();
            if (state.progress >= 1) state.finish();
        });
        state.timer.setCoalesce(true);
        state.timer.start();
        state.overlay.repaint();
    }

    /** Solve the CSS cubic Bezier's x coordinate before evaluating y. */
    public static double easedProgress(double time) {
        double x = Math.max(0, Math.min(1, time));
        if (x == 0 || x == 1) return x;
        double low = 0, high = 1, u = x;
        for (int i = 0; i < 22; i++) {
            double a = 1 - u;
            double evaluatedX = 3 * a * a * u * .65 + 3 * a * u * u * .35 + u * u * u;
            if (evaluatedX < x) low = u; else high = u;
            u = (low + high) / 2;
        }
        return 3 * (1 - u) * u * u + u * u * u;
    }

    public static boolean isAnimating(JFrame frame) {
        Reveal state = state(frame);
        return state != null && state.running && frame.isDisplayable();
    }
    public static double progress(JFrame frame) { Reveal s = state(frame); return s == null ? 1 : s.progress; }
    public static double radius(JFrame frame) { Reveal s = state(frame); return s == null ? 0 : s.radius; }
    public static double maxRadius(JFrame frame) { Reveal s = state(frame); return s == null ? 0 : s.limit; }
    public static Point center(JFrame frame) { Reveal s = state(frame); return s == null ? new Point() : new Point(s.origin); }
    public static void finish(JFrame frame) { requireEdt(); Reveal s = state(frame); if (s != null) s.finish(); }

    private static Reveal state(JFrame frame) { return (Reveal) frame.getRootPane().getClientProperty(STATE); }
    private static void requireEdt() {
        if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("Theme reveal must run on the Swing EDT.");
    }
    private static void updateToggles(Component component) {
        if (component instanceof AbstractButton button && Boolean.TRUE.equals(button.getClientProperty(TOGGLE))) updateToggle(button);
        if (component instanceof Container container) for (Component child : container.getComponents()) updateToggles(child);
    }
    private static void updateToggle(AbstractButton button) {
        button.setText(Theme.isDark() ? "Sáng" : "Tối");
        button.setToolTipText(Theme.isDark() ? "Chuyển sang sáng — lan tròn từ nút này" : "Chuyển sang tối — lan tròn từ nút này");
        button.getAccessibleContext().setAccessibleName(Theme.isDark() ? "Bật giao diện sáng" : "Bật giao diện tối");
    }
    private static BufferedImage capture(JRootPane root) {
        // Capture at the monitor's physical pixel density. A logical-size bitmap
        // would be stretched by Windows scaling only while the mask is visible.
        return MotionRendering.capture(root, BufferedImage.TYPE_INT_RGB);
    }

    /** Draw symbols natively so they never depend on a font's icon coverage. */
    private static final class ThemeIcon implements Icon {
        public int getIconWidth() { return 16; }
        public int getIconHeight() { return 16; }
        public void paintIcon(Component component, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            Theme.quality(g); g.translate(x, y); g.setColor(component.getForeground());
            g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            if (Theme.isDark()) {
                g.drawOval(4, 4, 8, 8);
                for (int i = 0; i < 8; i++) {
                    double angle = Math.PI * i / 4;
                    g.draw(new java.awt.geom.Line2D.Double(8 + Math.cos(angle) * 6, 8 + Math.sin(angle) * 6,
                            8 + Math.cos(angle) * 7.5, 8 + Math.sin(angle) * 7.5));
                }
            } else {
                java.awt.geom.Area moon = new java.awt.geom.Area(new Ellipse2D.Double(1, 1, 13, 13));
                moon.subtract(new java.awt.geom.Area(new Ellipse2D.Double(6, -2, 13, 13)));
                g.draw(moon);
            }
            g.dispose();
        }
    }

    private static final class Reveal {
        private final JFrame frame;
        private final Point origin;
        private final double limit;
        private BufferedImage before, after;
        private Component previousGlass;
        private boolean previousGlassVisible, running;
        private RevealLayer overlay;
        private Timer timer;
        private final java.awt.event.WindowAdapter lifecycle = new java.awt.event.WindowAdapter() {
            @Override public void windowClosed(java.awt.event.WindowEvent event) { finish(); }
        };
        private long started;
        private double progress, radius;
        private Reveal(JFrame frame, Point origin, double limit) {
            this.frame = frame; this.origin = origin; this.limit = limit;
            frame.addWindowListener(lifecycle);
        }
        private void finish() {
            if (timer != null) timer.stop();
            frame.removeWindowListener(lifecycle);
            progress = 1;
            radius = limit;
            if (running) {
                running = false;
                if (frame.getGlassPane() == overlay) {
                    overlay.setVisible(false);
                    frame.setGlassPane(previousGlass);
                    previousGlass.setVisible(previousGlassVisible);
                }
                frame.getRootPane().repaint();
            }
            before = null;
            after = null;
        }
    }
    private static final class RevealLayer extends JComponent {
        private final Reveal state;
        private RevealLayer(Reveal state) {
            this.state = state;
            setOpaque(false);
            setFocusable(false);
            // Keep a second click from reaching half-switched controls during the reveal.
            addMouseListener(new java.awt.event.MouseAdapter() { });
            addMouseMotionListener(new java.awt.event.MouseMotionAdapter() { });
        }
        @Override protected void paintComponent(Graphics graphics) {
            if (state.before == null || state.after == null) return;
            Graphics2D g = (Graphics2D) graphics.create();
            Theme.quality(g);
            MotionRendering.drawImage(g, state.before, getWidth(), getHeight());
            double r = state.radius;
            g.clip(new Ellipse2D.Double(state.origin.x - r, state.origin.y - r, r * 2, r * 2));
            MotionRendering.drawImage(g, state.after, getWidth(), getHeight());
            g.dispose();
        }
    }
}
