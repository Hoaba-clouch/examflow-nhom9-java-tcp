package vn.nhom9.quiz.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.geom.Area;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Native Swing implementation of the reference's staggered entrance and page swap.
 * Cards: y26 / 800ms expo.out /60ms stagger, with native-size sharp text.
 * Page exit: 180ms power2.in. Page arrival: x26 / 700ms expo.out.
 * Paints live components during entrance, so countdowns and field values stay live.
 */
public class MotionPanel extends JPanel implements Scrollable {
    public static final int CARD_DURATION_MILLIS = 800;
    public static final int CARD_STAGGER_MILLIS = 60;
    public static final int EXIT_DURATION_MILLIS = 180;
    private final Timer timer;
    private final List<Target> targets = new ArrayList<>();
    private final List<MotionTitle> titles = new ArrayList<>();
    private boolean pending;
    private boolean active;
    private boolean firstEntrance = true;
    private boolean startup;
    private boolean capturedExit;
    private long startedNanos;
    private int durationMillis;
    private int direction = 1;
    private BufferedImage outgoing;
    private Dimension animationSize;

    public MotionPanel() {
        super(new BorderLayout()); setOpaque(false);
        timer = new Timer(16, event -> advance()); timer.setCoalesce(true);
        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing() && pending) SwingUtilities.invokeLater(this::startIfReady);
                else if (!isShowing() && active) finish();
            }
        });
        addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent event) {
                if (active && animationSize != null && !animationSize.equals(getSize())) finish();
                else if (pending && isShowing()) SwingUtilities.invokeLater(MotionPanel.this::startIfReady);
            }
        });
    }

    /** Arming before setVisible is intentional: starts only once visible. */
    public void reveal() {
        stopTimeline(); outgoing = null; capturedExit = false;
        pending = true; startup = firstEntrance;
        if (Theme.reducedMotion) { finish(); return; }
        if (isShowing()) SwingUtilities.invokeLater(this::startIfReady);
        repaint();
    }
    /** Replace now for state correctness; animate old pixels for 180ms. */
    public void transitionTo(JComponent page, int direction) {
        if (page == null) throw new IllegalArgumentException("A page is required");
        transition(() -> { removeAll(); add(page, BorderLayout.CENTER); revalidate(); }, direction);
    }
    /** Captures a CardLayout switch before its live components change. */
    public void transition(Runnable change, int direction) {
        BufferedImage previous = null;
        if (isShowing() && getComponentCount() > 0 && getWidth() > 0 && getHeight() > 0 && !Theme.reducedMotion)
            previous = captureDisplayed();
        stopTimeline();
        for (MotionTitle title : titles) title.finish();
        change.run(); revalidate();
        this.direction = direction < 0 ? -1 : 1;
        outgoing = previous; capturedExit = previous != null;
        pending = true; startup = firstEntrance;
        if (Theme.reducedMotion) { finish(); return; }
        if (isShowing()) SwingUtilities.invokeLater(this::startIfReady);
        repaint();
    }
    public void replay() { firstEntrance = true; reveal(); }
    public boolean isAnimating() { return active || pending; }
    public long elapsedMillis() { return active ? (System.nanoTime() - startedNanos) / 1_000_000 : 0; }
    public int animatedTargetCount() { return targets.size(); }

    private void startIfReady() {
        if (!pending || !isShowing() || getWidth() <= 0 || getHeight() <= 0) return;
        if (Theme.reducedMotion) { finish(); return; }
        for (int pass = 0; pass < 2; pass++) layoutTree(this);
        targets.clear(); titles.clear();
        collectTitles(this); collectTargets(this);
        targets.sort(Comparator.comparingInt((Target target) -> boundsOf(target.component()).y)
                .thenComparingInt(target -> boundsOf(target.component()).x));
        int card = 0, row = 0;
        for (int i = 0; i < targets.size(); i++) {
            Target target = targets.get(i);
            int delay = target.kind().equals("card") ? card++ * CARD_STAGGER_MILLIS : row++ * 40;
            targets.set(i, new Target(target.component(), target.kind(), delay));
        }
        int exitDelay = capturedExit ? EXIT_DURATION_MILLIS : 0;
        startedNanos = System.nanoTime();
        durationMillis = exitDelay + Math.max(startup ? 1050 : 700, CARD_DURATION_MILLIS + Math.max(0, card - 1) * CARD_STAGGER_MILLIS);
        int titleIndex = 0;
        for (MotionTitle title : titles) {
            title.begin(startedNanos, exitDelay + titleIndex++ * 60);
            durationMillis = Math.max(durationMillis, title.animationLengthMillis());
        }
        animationSize = getSize(); pending = false; active = true; firstEntrance = false;
        timer.start(); repaint();
    }
    private void advance() {
        if (Theme.reducedMotion || !isShowing() || elapsedMillis() >= durationMillis) { finish(); return; }
        repaint();
    }
    private void collectTitles(Container parent) {
        for (Component child : parent.getComponents()) {
            if (!child.isVisible()) continue;
            if (child instanceof MotionTitle title) titles.add(title);
            if (child instanceof Container container) collectTitles(container);
        }
    }
    private void collectTargets(Container parent) {
        for (Component child : parent.getComponents()) {
            if (!child.isVisible() || child.getWidth() <= 0 || child.getHeight() <= 0) continue;
            String role = child instanceof JComponent component ? String.valueOf(component.getClientProperty("motion.role")) : "";
            if (child instanceof MotionTitle) targets.add(new Target((JComponent)child, "title", 0));
            else if (child instanceof RoundedPanel || role.equals("card")) targets.add(new Target((JComponent)child, "card", 0));
            else if (role.equals("row")) targets.add(new Target((JComponent)child, "row", 0));
            else if (child instanceof Container container) collectTargets(container);
        }
    }
    private Rectangle boundsOf(Component target) {
        return SwingUtilities.convertRectangle(target.getParent(), target.getBounds(), this);
    }
    private static void layoutTree(Container root) {
        root.doLayout();
        for (Component child : root.getComponents()) if (child instanceof Container container) layoutTree(container);
    }
    private BufferedImage captureDisplayed() {
        if ((long)getWidth() * getHeight() > 12_000_000) return null;
        return MotionRendering.capture(this, BufferedImage.TYPE_INT_RGB, graphics -> {
            graphics.setColor(Theme.BG); graphics.fillRect(0,0,getWidth(),getHeight());
            paintChildren(graphics);
        });
    }
    private void stopTimeline() { timer.stop(); active = false; pending = false; }
    public void finish() {
        stopTimeline(); outgoing = null; capturedExit = false;
        for (MotionTitle title : titles) title.finish();
        finishTitles(this); targets.clear(); titles.clear(); repaint();
    }
    private static void finishTitles(Container parent) {
        for (Component child : parent.getComponents()) {
            if (child instanceof MotionTitle title) title.finish();
            if (child instanceof Container container) finishTitles(container);
        }
    }
    @Override protected boolean isPaintingOrigin() { return true; }
    @Override protected void paintChildren(Graphics graphics) {
        if (Theme.reducedMotion) { super.paintChildren(graphics); return; }
        if (!active) {
            if (pending && isShowing()) {
                if (outgoing != null) MotionRendering.drawImage((Graphics2D)graphics, outgoing, getWidth(), getHeight());
                return;
            }
            super.paintChildren(graphics); return;
        }
        // Inherit Swing's stationary text hints; only the motion delta changes.
        Graphics2D g = (Graphics2D)graphics.create();
        double elapsed = (System.nanoTime() - startedNanos) / 1_000_000.0;
        if (outgoing != null && elapsed < EXIT_DURATION_MILLIS) {
            double progress = MotionEasing.power2In(elapsed / EXIT_DURATION_MILLIS);
            MotionRendering.translate(g, -direction * 16 * progress, 8 * progress);
            MotionRendering.drawImage(g, outgoing, getWidth(), getHeight()); g.dispose(); return;
        }
        double enter = elapsed - (capturedExit ? EXIT_DURATION_MILLIS : 0);
        if (startup) MotionRendering.translate(g, 0, 30 * (1 - MotionEasing.expoOut((enter - 50) / 1000)));
        else MotionRendering.translate(g, direction * 26 * (1 - MotionEasing.expoOut(enter / 700)), 0);
        Graphics2D backdrop = (Graphics2D)g.create();
        Area clip = new Area(new Rectangle(0, 0, getWidth(), getHeight()));
        if (backdrop.getClip() != null) clip.intersect(new Area(backdrop.getClip()));
        for (Target target : targets) clip.subtract(new Area(boundsOf(target.component())));
        backdrop.setClip(clip);
        super.paintChildren(backdrop); backdrop.dispose();
        for (Target target : targets) {
            JComponent component = target.component();
            if (component.getParent() == null) continue;
            Rectangle bounds = boundsOf(component);
            double local = enter - target.delayMillis();
            if (local < 0) continue;
            double eased = target.kind().equals("card") ? MotionEasing.expoOut(local / CARD_DURATION_MILLIS)
                    : target.kind().equals("title") ? 1 : MotionEasing.power3Out(local / 550);
            double dy = target.kind().equals("card") ? 26 * (1 - eased)
                    : target.kind().equals("title") ? 0 : 12 * (1 - eased);
            Graphics2D layer = (Graphics2D)g.create();
            layer.translate(bounds.x, bounds.y);
            MotionRendering.translate(layer, 0, dy);
            layer.clipRect(0, 0, bounds.width, bounds.height);
            MotionRendering.paintLive(component, layer); layer.dispose();
        }
        g.dispose();
    }
    /** Sidebar x-60/900ms; topbar y-10/550ms with100ms delay. */
    public static JComponent wrap(JComponent view, String role) { return new EntranceLayer(view, role); }
    public static void replayAll(Container root) {
        if (root instanceof EntranceLayer layer) layer.replay();
        if (root instanceof MotionPanel panel) panel.replay();
        for (Component child : root.getComponents()) if (child instanceof Container container) replayAll(container);
    }
    public static void finishAll(Container root) {
        if (root instanceof EntranceLayer layer) layer.finish();
        if (root instanceof MotionPanel panel) panel.finish();
        if (root instanceof MotionTitle title) title.finish();
        for (Component child : root.getComponents()) if (child instanceof Container container) finishAll(container);
    }
    public static void replayTree(Container root) { replayAll(root); }
    public static void finishTree(Container root) { finishAll(root); }
    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) { return 24; }
    @Override public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) { return Math.max(24, visible.height - 48); }
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
    @Override public boolean getScrollableTracksViewportHeight() { return getParent() instanceof JViewport viewport && viewport.getHeight() > getPreferredSize().height; }
    @Override public void removeNotify() { finish(); super.removeNotify(); }
    private record Target(JComponent component, String kind, int delayMillis) {}

    private static final class EntranceLayer extends JPanel {
        private final String role;
        private final Timer timer;
        private boolean armed = true, active;
        private long started;
        EntranceLayer(JComponent view, String role) {
            super(new BorderLayout()); setOpaque(false); setAlignmentX(Component.LEFT_ALIGNMENT);
            this.role = role; add(view); putClientProperty("motion.wrapper", role);
            timer = new Timer(16, e -> {
                if (Theme.reducedMotion || !isShowing() || (System.nanoTime() - started) / 1_000_000.0 >= totalDuration()) finish();
                else repaint();
            }); timer.setCoalesce(true);
            addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                    if (isShowing() && armed) SwingUtilities.invokeLater(this::begin);
                    else if (!isShowing() && active) finish();
                }
            });
        }
        private int totalDuration() { return role.equals("sidebar") ? 980 : 730; }
        void replay() { timer.stop(); active = false; armed = true; if (isShowing()) begin(); repaint(); }
        void begin() {
            if (!armed || !isShowing()) return;
            armed = false;
            if (Theme.reducedMotion) { finish(); return; }
            started = System.nanoTime(); active = true; timer.start(); repaint();
        }
        void finish() { timer.stop(); active = false; armed = false; repaint(); }
        @Override protected boolean isPaintingOrigin() { return true; }
        @Override protected void paintChildren(Graphics graphics) {
            if (Theme.reducedMotion || (!active && !armed)) { super.paintChildren(graphics); return; }
            if (armed) return;
            double elapsed = (System.nanoTime() - started) / 1_000_000.0;
            boolean side = role.equals("sidebar");
            double p = side ? MotionEasing.expoOut(elapsed / 900) : MotionEasing.power3Out((elapsed - 100) / 550);
            Graphics2D g = (Graphics2D)graphics.create();
            MotionRendering.translate(g, side ? -60 * (1 - p) : 0, side ? 0 : -10 * (1 - p));
            super.paintChildren(g); g.dispose();
        }
        @Override public void removeNotify() { finish(); super.removeNotify(); }
    }
}
