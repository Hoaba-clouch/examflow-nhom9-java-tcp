package vn.nhom9.quiz.ui;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import java.awt.*;
import java.awt.event.*;
import java.awt.font.TextAttribute;
import java.awt.geom.Area;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.InvocationTargetException;
import java.util.Objects;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

/**
 * Marlo's owner-scoped modal shell. A native modal event loop leaves Swing timers
 * and network callbacks running while the caller waits for the exit animation.
 * Text is always painted at its final device scale, including during motion.
 */
public final class MarloModal {
    public static final int OPEN_DURATION_MILLIS = 500;
    public static final int CLOSE_DURATION_MILLIS = 200;
    private static final String STATE_KEY = MarloModal.class.getName() + ".state";
    private static final int RADIUS = 26;
    private static final int OUTER_PADDING = 20;
    private static final int SHADOW_PADDING = 100;
    // Modal geometry repeats across shows. Keep only a few immutable soft-shadow
    // rasters instead of rebuilding Gaussian buffers on the EDT for every open.
    private record ShadowKey(int width, int height, boolean dark) { }
    private static final Map<ShadowKey, BufferedImage> SHADOW_CACHE =
            new LinkedHashMap<>(8, .75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<ShadowKey, BufferedImage> entry) {
                    return size() > 6;
                }
            };

    private MarloModal() { }

    public static void information(JFrame owner, String title, String subtitle, String message) {
        onEdt(() -> { show(owner, title, subtitle, message, "Đóng", null); return null; });
    }

    public static boolean confirm(JFrame owner, String title, String message,
                                  String confirmText, String cancelText) {
        return onEdt(() -> show(owner, title, null, message,
                nonempty(confirmText, "Xác nhận"), nonempty(cancelText, "Hủy")));
    }

    /** Owner disposal must not wait for an animation or leave its modal loop alive. */
    public static void dismiss(JFrame owner) {
        onEdt(() -> { State state = state(owner); if (state != null) state.finish(); return null; });
    }

    /** True through the last frame of the closing animation. */
    public static boolean isShowing(JFrame owner) {
        return onEdt(() -> { State state = state(owner); return state != null && !state.finished; });
    }

    public static boolean isAnimating(JFrame owner) {
        return onEdt(() -> { State state = state(owner); return state != null && !state.finished && state.phase != Phase.OPEN; });
    }

    /** Current visible opacity, clamped to [0, 1]; zero when fully closed. */
    public static double progress(JFrame owner) {
        return onEdt(() -> {
            State state = state(owner);
            if (state == null || state.finished) return 0d;
            state.sample(System.nanoTime());
            return clamp(state.opacity);
        });
    }

    public static JDialog activeDialog(JFrame owner) {
        return onEdt(() -> { State state = state(owner); return state == null || state.finished ? null : state.dialog; });
    }

    private static State state(JFrame owner) {
        if (owner == null) return null;
        Object value = owner.getRootPane().getClientProperty(STATE_KEY);
        return value instanceof State state ? state : null;
    }

    private static boolean show(JFrame owner, String title, String subtitle, String message,
                                String primaryText, String cancelText) {
        Objects.requireNonNull(owner, "A Marlo modal needs its owning frame.");
        if (!owner.isShowing()) return false;
        State previous = state(owner);
        if (previous != null) previous.finish();
        State state = new State(owner, title, subtitle, message, primaryText, cancelText);
        owner.getRootPane().putClientProperty(STATE_KEY, state);
        try {
            state.prepare();
            if (state.finished) return false;
            state.dialog.setVisible(true); // DOCUMENT_MODAL supplies the nested EDT loop.
            return state.accepted;
        } finally {
            state.finish();
        }
    }

    private static String nonempty(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static double clamp(double value) { return Math.max(0, Math.min(1, value)); }

    private static <T> T onEdt(Callable<T> action) {
        if (SwingUtilities.isEventDispatchThread()) {
            try { return action.call(); }
            catch (RuntimeException | Error exception) { throw exception; }
            catch (Exception exception) { throw new IllegalStateException(exception); }
        }
        FutureTask<T> task = new FutureTask<>(action);
        try {
            SwingUtilities.invokeAndWait(task);
            return task.get();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the modal.", exception);
        } catch (InvocationTargetException exception) {
            throw new IllegalStateException(exception.getCause());
        } catch (java.util.concurrent.ExecutionException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtime) throw runtime;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException(cause);
        }
    }

    private enum Phase { OPENING, OPEN, CLOSING }

    private static final class State {
        final JFrame owner;
        final JRootPane ownerRoot;
        final Component launchFocus;
        final JDialog dialog;
        final ModalCard card;
        final Backdrop backdrop;
        final Timer animator;
        final boolean transparent;
        final ComponentAdapter ownerChanges;
        final WindowAdapter ownerLifetime;
        Phase phase = Phase.OPENING;
        long started;
        double scale = .86, opacity, scrim;
        double closeScale, closeOpacity, closeScrim;
        double originX, originY, finalCenterX, finalCenterY;
        boolean accepted, decisionTaken, finished, positioning, openingStarted, openingQueued, shadowDark;
        BufferedImage cardImage, ownerImage, shadowImage;
        int shadowWidth, shadowHeight;

        State(JFrame owner, String title, String subtitle, String message,
              String primaryText, String cancelText) {
            this.owner = owner;
            ownerRoot = owner.getRootPane();
            Component focus = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
            launchFocus = focus != null && SwingUtilities.isDescendingFrom(focus, ownerRoot) ? focus : null;
            dialog = new JDialog(owner, title == null ? "" : title, Dialog.ModalityType.DOCUMENT_MODAL);
            dialog.setName("marlo-modal-dialog");
            dialog.setUndecorated(true);
            dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
            boolean translucent = false;
            GraphicsConfiguration configuration = owner.getGraphicsConfiguration();
            if (configuration != null && configuration.getDevice().isWindowTranslucencySupported(
                    GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT)) {
                try { dialog.setBackground(new Color(0, 0, 0, 0)); translucent = true; }
                catch (UnsupportedOperationException | IllegalComponentStateException ignored) { }
            }
            transparent = translucent;
            backdrop = new Backdrop(this);
            card = new ModalCard(this, title, subtitle, message, primaryText, cancelText);
            backdrop.add(card);
            dialog.setContentPane(backdrop);
            dialog.getRootPane().setOpaque(false);
            dialog.getLayeredPane().setOpaque(false);
            dialog.getRootPane().setDefaultButton(card.primary);
            dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(
                    KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "marlo.close");
            dialog.getRootPane().getActionMap().put("marlo.close", new AbstractAction() {
                @Override public void actionPerformed(ActionEvent event) { close(false); }
            });
            dialog.addWindowListener(new WindowAdapter() {
                @Override public void windowClosing(WindowEvent event) { close(false); }
                @Override public void windowClosed(WindowEvent event) { finish(); }
                @Override public void windowOpened(WindowEvent event) {
                    backdrop.repaint();
                    SwingUtilities.invokeLater(() -> {
                        if (!finished && phase != Phase.CLOSING) card.initialFocus().requestFocusInWindow();
                    });
                }
            });
            animator = new Timer(16, event -> tick());
            animator.setCoalesce(true);
            ownerChanges = new ComponentAdapter() {
                @Override public void componentMoved(ComponentEvent event) { reposition(); }
                @Override public void componentResized(ComponentEvent event) { reposition(); }
                @Override public void componentHidden(ComponentEvent event) { finish(); }
            };
            ownerLifetime = new WindowAdapter() {
                @Override public void windowClosed(WindowEvent event) { finish(); }
            };
        }

        void prepare() {
            owner.addComponentListener(ownerChanges);
            ownerRoot.addComponentListener(ownerChanges);
            owner.addWindowListener(ownerLifetime);
            reposition();
            if (finished) return;
            if (Theme.reducedMotion) {
                phase = Phase.OPEN; scale = opacity = scrim = 1;
                positionCard(); cardImage = null;
            }
        }

        /** Begin only after a real, zero-opacity frame has reached the native window. */
        void startOpeningAfterPaint() {
            if (finished || phase != Phase.OPENING || openingStarted || openingQueued || !dialog.isShowing()) return;
            openingQueued = true;
            SwingUtilities.invokeLater(() -> {
                openingQueued = false;
                if (finished || phase != Phase.OPENING || openingStarted || !dialog.isShowing()) return;
                // Before realization, a lightweight component may report no GC.
                // Recapture with the now-live monitor transform before the clock
                // starts: ceil(width * deviceScale), never an upscaled 1x image.
                captureCard();
                openingStarted = true; started = System.nanoTime();
                if (Theme.reducedMotion) {
                    phase = Phase.OPEN; scale = opacity = scrim = 1; cardImage = null; positionCard();
                } else animator.start();
                backdrop.repaint();
            });
        }

        void reposition() {
            if (finished || positioning) return;
            if (!owner.isShowing()) { finish(); return; }
            positioning = true;
            try {
                Point location = ownerRoot.getLocationOnScreen();
                int width = Math.max(1, ownerRoot.getWidth());
                int height = Math.max(1, ownerRoot.getHeight());
                dialog.setBounds(location.x, location.y, width, height);
                backdrop.setSize(width, height);
                card.fit(Math.max(1, Math.min(520, width - OUTER_PADDING * 2)),
                        Math.max(1, height - OUTER_PADDING * 2));
                ensureShadow();
                finalCenterX = width / 2d; finalCenterY = height / 2d;
                originX = finalCenterX; originY = finalCenterY;
                if (launchFocus != null && launchFocus.isShowing()) {
                    Point anchor = SwingUtilities.convertPoint(launchFocus,
                            launchFocus.getWidth() / 2, launchFocus.getHeight() / 2, ownerRoot);
                    originX = anchor.x; originY = anchor.y;
                }
                positionCard();
                if (!transparent) ownerImage = MotionRendering.capture(ownerRoot, BufferedImage.TYPE_INT_RGB, graphics -> {
                    graphics.setColor(Theme.BG); graphics.fillRect(0, 0, ownerRoot.getWidth(), ownerRoot.getHeight());
                    MotionRendering.paintLive(ownerRoot, graphics);
                });
                // The opening starter captures once after native realization,
                // when the monitor's actual DPI is available. Earlier pixels
                // would never be displayed because opacity is still zero.
                if (phase == Phase.CLOSING || (phase == Phase.OPENING && openingStarted)) captureCard();
                backdrop.repaint();
            } catch (IllegalComponentStateException exception) {
                finish();
            } finally { positioning = false; }
        }

        void captureCard() {
            cardImage = MotionRendering.capture(card, BufferedImage.TYPE_INT_RGB, graphics -> {
                // Opaque pixels preserve native font antialiasing. The layer clips
                // this image to the rounded shell, so its corners never escape.
                graphics.setColor(Theme.PANEL); graphics.fillRect(0, 0, card.getWidth(), card.getHeight());
                MotionRendering.paintLive(card, graphics);
            });
        }

        void ensureShadow() {
            if (shadowImage == null || shadowWidth != card.getWidth() || shadowHeight != card.getHeight()
                    || shadowDark != Theme.isDark()) {
                shadowWidth = card.getWidth(); shadowHeight = card.getHeight(); shadowDark = Theme.isDark();
                ShadowKey key = new ShadowKey(shadowWidth, shadowHeight, shadowDark);
                shadowImage = SHADOW_CACHE.get(key);
                if (shadowImage == null) {
                    shadowImage = createShadow(shadowWidth, shadowHeight, shadowDark);
                    SHADOW_CACHE.put(key, shadowImage);
                }
            }
        }

        void positionCard() {
            double centerX = originX + (finalCenterX - originX) * scale;
            double centerY = originY + (finalCenterY - originY) * scale;
            card.setLocation((int)Math.round(centerX - card.getWidth() / 2d),
                    (int)Math.round(centerY - card.getHeight() / 2d));
        }

        void sample(long now) {
            if (phase == Phase.OPEN || finished) return;
            if (phase == Phase.OPENING && !openingStarted) return;
            double elapsed = (now - started) / 1_000_000d;
            if (phase == Phase.OPENING) {
                double t = clamp(elapsed / OPEN_DURATION_MILLIS), u = t - 1;
                double eased = 1 + 2.5 * u * u * u + 1.5 * u * u; // back.out(1.5)
                scale = .86 + .14 * eased; opacity = clamp(eased);
                double scrimTime = clamp(elapsed / 300d);
                scrim = 1 - (1 - scrimTime) * (1 - scrimTime);
            } else {
                double t = clamp(elapsed / CLOSE_DURATION_MILLIS), eased = t * t * t; // power2.in
                scale = closeScale + (.94 - closeScale) * eased;
                opacity = closeOpacity * (1 - eased);
                double scrimTime = clamp(elapsed / 220d);
                scrim = closeScrim * (1 - scrimTime) * (1 - scrimTime);
            }
        }

        void tick() {
            if (finished) { animator.stop(); return; }
            if (Theme.reducedMotion) {
                if (phase == Phase.CLOSING) { finish(); return; }
                phase = Phase.OPEN; scale = opacity = scrim = 1; cardImage = null; animator.stop();
            } else {
                long now = System.nanoTime();
                sample(now);
                double elapsed = (now - started) / 1_000_000d;
                if (phase == Phase.CLOSING && elapsed >= CLOSE_DURATION_MILLIS) { finish(); return; }
                if (phase == Phase.OPENING && elapsed >= OPEN_DURATION_MILLIS) {
                    phase = Phase.OPEN; scale = opacity = scrim = 1; cardImage = null; animator.stop();
                }
            }
            positionCard();
            backdrop.repaint();
        }

        void close(boolean result) {
            if (finished || decisionTaken) return;
            sample(System.nanoTime());
            decisionTaken = true; accepted = result;
            if (Theme.reducedMotion) { finish(); return; }
            closeScale = scale; closeOpacity = opacity; closeScrim = scrim;
            captureCard();
            phase = Phase.CLOSING; started = System.nanoTime();
            animator.restart(); backdrop.repaint();
        }

        void finish() {
            if (finished) return;
            finished = true;
            animator.stop(); scale = .94; opacity = scrim = 0;
            owner.removeComponentListener(ownerChanges);
            ownerRoot.removeComponentListener(ownerChanges);
            owner.removeWindowListener(ownerLifetime);
            if (ownerRoot.getClientProperty(STATE_KEY) == this) ownerRoot.putClientProperty(STATE_KEY, null);
            cardImage = null; ownerImage = null; shadowImage = null;
            dialog.dispose();
            SwingUtilities.invokeLater(() -> {
                if (state(owner) == null && owner.isShowing() && launchFocus != null
                        && launchFocus.isShowing() && launchFocus.isEnabled()) launchFocus.requestFocusInWindow();
            });
        }

        Shape shell() {
            double width = card.getWidth() * scale, height = card.getHeight() * scale;
            double x = card.getX() + (card.getWidth() - width) / 2d;
            double y = card.getY() + (card.getHeight() - height) / 2d;
            return new RoundRectangle2D.Double(x, y, width, height, RADIUS * 2 * scale, RADIUS * 2 * scale);
        }
    }

    private static final class Backdrop extends JPanel {
        final State state;

        Backdrop(State state) {
            super(null); this.state = state;
            setName("marlo-modal-backdrop");
            setOpaque(false); setDoubleBuffered(false);
            addMouseListener(new MouseAdapter() {
                @Override public void mouseClicked(MouseEvent event) {
                    if (SwingUtilities.isLeftMouseButton(event) && !state.shell().contains(event.getPoint())) state.close(false);
                }
            });
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D)graphics.create();
            Theme.quality(g);
            if (state.transparent) {
                // Window.paint normally clears its translucent peer as well;
                // keep partial/direct layer repaints idempotent independently.
                g.setComposite(AlphaComposite.Clear); g.fillRect(0, 0, getWidth(), getHeight());
                g.setComposite(AlphaComposite.SrcOver);
            }
            if (state.ownerImage != null) MotionRendering.drawImage(g, state.ownerImage, getWidth(), getHeight());
            int baseAlpha = Theme.isDark() ? 128 : 66;
            Color scrimColor = Theme.isDark() ? Color.BLACK : new Color(50, 24, 14);
            g.setColor(new Color(scrimColor.getRed(), scrimColor.getGreen(), scrimColor.getBlue(),
                    (int)Math.round(baseAlpha * clamp(state.scrim))));
            g.fillRect(0, 0, getWidth(), getHeight());
            if (state.opacity > 0) {
                g.setComposite(AlphaComposite.SrcOver.derive((float)clamp(state.opacity)));
                state.ensureShadow();
                // The cached raster is already hollow. A complex scaled clip
                // here forces a costly masked image transform on every frame.
                paintShadow(g);
                // The native RGB card already includes its opaque panel fill.
                // Only overshoot outside that footprint needs another shell
                // fill; overlapping two alpha passes would make .5 become .75.
                Area uncovered = new Area(state.shell());
                uncovered.subtract(new Area(new RoundRectangle2D.Double(state.card.getX(), state.card.getY(),
                        state.card.getWidth(), state.card.getHeight(), RADIUS * 2, RADIUS * 2)));
                g.setColor(Theme.PANEL); g.fill(uncovered);
            }
            g.dispose();
            state.startOpeningAfterPaint();
        }

        private void paintShadow(Graphics2D g) {
            if (state.shadowImage == null) return;
            Graphics2D shadow = (Graphics2D)g.create();
            shadow.translate(state.card.getX() + state.card.getWidth() / 2d,
                    state.card.getY() + state.card.getHeight() / 2d);
            shadow.scale(state.scale, state.scale);
            shadow.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            shadow.drawImage(state.shadowImage, -state.card.getWidth() / 2 - SHADOW_PADDING,
                    -state.card.getHeight() / 2 - SHADOW_PADDING, null);
            shadow.dispose();
        }

        @Override protected void paintChildren(Graphics graphics) {
            if (state.finished || state.opacity <= 0) return;
            Graphics2D g = (Graphics2D)graphics.create();
            Theme.quality(g);
            g.setComposite(AlphaComposite.SrcOver.derive((float)clamp(state.opacity)));
            g.clip(state.shell());
            MotionRendering.translate(g, state.card.getX(), state.card.getY());
            g.clip(new RoundRectangle2D.Double(0, 0, state.card.getWidth(), state.card.getHeight(), RADIUS * 2, RADIUS * 2));
            if (state.phase == Phase.OPEN || state.cardImage == null) MotionRendering.paintLive(state.card, g);
            else MotionRendering.drawImage(g, state.cardImage, state.card.getWidth(), state.card.getHeight());
            g.dispose();
            Graphics2D border = (Graphics2D)graphics.create();
            Theme.quality(border);
            border.setComposite(AlphaComposite.SrcOver.derive((float)clamp(state.opacity)));
            border.setColor(Theme.LINE); border.setStroke(new BasicStroke(1));
            Rectangle bounds = state.shell().getBounds();
            border.draw(new RoundRectangle2D.Double(bounds.x + .5, bounds.y + .5,
                    Math.max(0, bounds.width - 1), Math.max(0, bounds.height - 1), RADIUS * 2 * state.scale, RADIUS * 2 * state.scale));
            border.dispose();
        }
    }

    private static final class ModalCard extends JPanel {
        final State state;
        final JPanel head, body, foot;
        final JTextPane message;
        final JScrollPane scroll;
        final ActionButton primary, cancel;

        ModalCard(State state, String title, String subtitle, String text, String primaryText, String cancelText) {
            super(new BorderLayout()); this.state = state;
            setName("marlo-modal-card"); setOpaque(false); setDoubleBuffered(false);
            getAccessibleContext().setAccessibleName(title == null ? "" : title);
            head = new JPanel(new BorderLayout(12, 0)); head.setOpaque(false);
            head.setBorder(new EmptyBorder(22, 24, 6, 22));
            JPanel headings = Theme.column();
            JLabel heading = new JLabel(title == null ? "" : title);
            heading.setFont(Theme.font(20f, Font.BOLD).deriveFont(Map.of(TextAttribute.TRACKING, -.015f)));
            heading.setForeground(Theme.INK);
            heading.setAlignmentX(Component.LEFT_ALIGNMENT); headings.add(heading);
            if (subtitle != null && !subtitle.isBlank()) {
                headings.add(Box.createVerticalStrut(4));
                JLabel sub = new JLabel(subtitle); sub.setFont(Theme.mediumFont(12.5f)); sub.setForeground(Theme.MUTED);
                sub.setAlignmentX(Component.LEFT_ALIGNMENT); headings.add(sub);
            }
            head.add(headings, BorderLayout.CENTER);
            JPanel closeHolder = new JPanel(new BorderLayout()); closeHolder.setOpaque(false);
            closeHolder.add(new CloseButton(state), BorderLayout.NORTH); head.add(closeHolder, BorderLayout.EAST);
            add(head, BorderLayout.NORTH);

            message = new JTextPane(); message.setName("marlo-modal-message");
            message.setEditable(false); message.setFocusable(false); message.setOpaque(false);
            message.setFont(Theme.mediumFont(14f)); message.setForeground(cancelText == null ? Theme.INK : Theme.MUTED);
            message.setBorder(new EmptyBorder(0, 0, 0, 0)); message.setMargin(new Insets(0, 0, 0, 0));
            message.setText(text == null ? "" : text);
            message.getAccessibleContext().setAccessibleName(text == null ? "" : text);
            SimpleAttributeSet paragraphs = new SimpleAttributeSet();
            float nativeLineHeight = Math.max(1, message.getFontMetrics(message.getFont()).getHeight());
            StyleConstants.setLineSpacing(paragraphs, Math.max(0, 14f * 1.45f / nativeLineHeight - 1));
            message.getStyledDocument().setParagraphAttributes(0, message.getDocument().getLength(), paragraphs, false);
            message.setCaretPosition(0);
            scroll = new JScrollPane(message, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED, ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.setBorder(new EmptyBorder(0, 0, 0, 0)); scroll.setOpaque(false); scroll.getViewport().setOpaque(false);
            scroll.getVerticalScrollBar().setUnitIncrement(Math.max(14, Math.round(14f * 1.45f)));
            Theme.applyTo(scroll.getVerticalScrollBar());
            body = new JPanel(new BorderLayout()); body.setOpaque(false); body.setBorder(new EmptyBorder(14, 24, 22, 24));
            body.add(scroll, BorderLayout.CENTER); add(body, BorderLayout.CENTER);

            foot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0)); foot.setOpaque(false);
            foot.setBorder(new EmptyBorder(14, 14, 20, 14)); // FlowLayout contributes its 8 px outer gap.
            cancel = cancelText == null ? null : footerButton(cancelText, false, false);
            if (cancel != null) { cancel.setName("marlo-modal-cancel"); cancel.addActionListener(event -> state.close(false)); foot.add(cancel); }
            primary = footerButton(primaryText, true, cancelText == null); primary.setName("marlo-modal-primary");
            primary.addActionListener(event -> state.close(true)); foot.add(primary); add(foot, BorderLayout.SOUTH);
        }

        JButton initialFocus() { return cancel == null ? primary : cancel; }

        private ActionButton footerButton(String text, boolean primary, boolean information) {
            ActionButton button = primary ? (information ? new GradientButton(text) : ActionButton.primary(text))
                    : new ActionButton(text, Theme.CARD, Theme.WELL, Theme.INK);
            button.setBorder(new EmptyBorder(0, 16, 0, 16));
            int width = Math.max(72, button.getFontMetrics(button.getFont()).stringWidth(text) + 32);
            button.setPreferredSize(new Dimension(width, 40)); button.setMinimumSize(new Dimension(width, 40));
            button.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "marlo.activate");
            button.getActionMap().put("marlo.activate", new AbstractAction() {
                @Override public void actionPerformed(ActionEvent event) { button.doClick(); }
            });
            return button;
        }

        void fit(int width, int maxHeight) {
            int headHeight = head.getPreferredSize().height;
            int footHeight = foot.getPreferredSize().height;
            int maxBody = Math.max(1, maxHeight - headHeight - footHeight);
            int textWidth = Math.max(1, width - 48);
            message.setSize(textWidth, Short.MAX_VALUE);
            int textHeight = message.getPreferredSize().height;
            if (textHeight + 36 > maxBody) {
                message.setSize(Math.max(1, textWidth - scroll.getVerticalScrollBar().getPreferredSize().width), Short.MAX_VALUE);
                textHeight = message.getPreferredSize().height;
            }
            int height = Math.min(maxHeight, headHeight + Math.min(maxBody, textHeight + 36) + footHeight);
            setSize(width, Math.max(1, height));
            layoutTree(this);
        }

        @Override public boolean contains(int x, int y) {
            return state.shell().contains(x + getX(), y + getY());
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D)graphics.create(); Theme.quality(g);
            g.setColor(Theme.PANEL); g.fillRoundRect(0, 0, getWidth(), getHeight(), RADIUS * 2, RADIUS * 2); g.dispose();
        }
    }

    private static void layoutTree(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) if (child instanceof Container nested) layoutTree(nested);
    }

    /** The reference's ordinary acknowledgment uses the orange primary gradient. */
    private static final class GradientButton extends ActionButton {
        GradientButton(String label) {
            super(label, Theme.ACCENT_FROM, Theme.ACCENT_TO, Theme.ACCENT_INK);
            setRolloverEnabled(true);
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D)graphics.create(); Theme.quality(g);
            Color from = Theme.ACCENT_FROM, to = Theme.ACCENT_TO;
            if (getModel().isRollover()) {
                from = Theme.blend(from, Color.WHITE, .04f); to = Theme.blend(to, Color.WHITE, .04f);
            }
            if (getModel().isPressed()) {
                from = Theme.blend(from, Theme.ACCENT_INK, .06f); to = Theme.blend(to, Theme.ACCENT_INK, .06f);
            }
            g.setPaint(new GradientPaint(0, 0, from, getWidth(), getHeight(), to));
            g.fillRoundRect(0, 0, getWidth(), getHeight(), 26, 26);
            if (hasFocus()) {
                g.setColor(Theme.ACCENT); g.setStroke(new BasicStroke(2));
                g.drawRoundRect(2, 2, getWidth() - 5, getHeight() - 5, 24, 24);
            }
            g.dispose();
            // Native Swing text painting retains the font's device-scale glyphs.
            getUI().paint(graphics, this);
        }
    }

    /** Rasterize only the two soft CSS shadows; card/text pixels use a separate native-DPI capture. */
    private static BufferedImage createShadow(int cardWidth, int cardHeight, boolean dark) {
        int width = cardWidth + SHADOW_PADDING * 2, height = cardHeight + SHADOW_PADDING * 2;
        int[] far = shadowMask(width, height, cardWidth, cardHeight, 30, -24, dark ? 217 : 97);
        int[] near = shadowMask(width, height, cardWidth, cardHeight, 2, 0, dark ? 102 : 20);
        gaussian(far, width, height, dark ? 35 : 30);
        gaussian(near, width, height, 3);
        for (int i = 0; i < far.length; i++) {
            int alpha = near[i] + (far[i] * (255 - near[i]) + 127) / 255;
            far[i] = (alpha << 24) | (dark ? 0 : 0x14161A);
        }
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        image.setRGB(0, 0, width, height, far, 0, width);
        Graphics2D cutout = image.createGraphics();
        Theme.quality(cutout);
        cutout.setComposite(AlphaComposite.Clear);
        cutout.fill(new RoundRectangle2D.Double(SHADOW_PADDING, SHADOW_PADDING,
                cardWidth, cardHeight, RADIUS * 2, RADIUS * 2));
        cutout.dispose();
        return image;
    }

    private static int[] shadowMask(int width, int height, int cardWidth, int cardHeight,
                                    int offsetY, int spread, int opacity) {
        BufferedImage mask = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = mask.createGraphics(); Theme.quality(g);
        g.setColor(new Color(0, 0, 0, opacity));
        g.fill(new RoundRectangle2D.Double(SHADOW_PADDING - spread, SHADOW_PADDING - spread + offsetY,
                Math.max(1, cardWidth + spread * 2), Math.max(1, cardHeight + spread * 2),
                Math.max(2, (RADIUS + spread) * 2), Math.max(2, (RADIUS + spread) * 2)));
        g.dispose();
        int[] values = mask.getRGB(0, 0, width, height, null, 0, width);
        for (int i = 0; i < values.length; i++) values[i] >>>= 24;
        return values;
    }

    /** Three linear-time box passes approximate the browser's Gaussian blur. */
    private static void gaussian(int[] pixels, int width, int height, double sigma) {
        int lower = (int)Math.floor(Math.sqrt(4 * sigma * sigma + 1));
        if (lower % 2 == 0) lower--;
        int upper = lower + 2;
        int lowerPasses = (int)Math.round((12 * sigma * sigma - 3 * lower * lower - 12 * lower - 9) / (-4 * lower - 4));
        int[] work = new int[pixels.length];
        for (int pass = 0; pass < 3; pass++) {
            int radius = ((pass < lowerPasses ? lower : upper) - 1) / 2;
            int divisor = radius * 2 + 1;
            for (int y = 0; y < height; y++) {
                int row = y * width, sum = 0;
                for (int x = 0; x <= radius && x < width; x++) sum += pixels[row + x];
                for (int x = 0; x < width; x++) {
                    work[row + x] = (sum + divisor / 2) / divisor;
                    if (x - radius >= 0) sum -= pixels[row + x - radius];
                    if (x + radius + 1 < width) sum += pixels[row + x + radius + 1];
                }
            }
            for (int x = 0; x < width; x++) {
                int sum = 0;
                for (int y = 0; y <= radius && y < height; y++) sum += work[y * width + x];
                for (int y = 0; y < height; y++) {
                    pixels[y * width + x] = (sum + divisor / 2) / divisor;
                    if (y - radius >= 0) sum -= work[(y - radius) * width + x];
                    if (y + radius + 1 < height) sum += work[(y + radius + 1) * width + x];
                }
            }
        }
    }

    private static final class CloseButton extends JButton {
        CloseButton(State state) {
            setName("marlo-modal-close");
            getAccessibleContext().setAccessibleName("Đóng"); setToolTipText("Đóng");
            setPreferredSize(new Dimension(34, 34)); setMinimumSize(new Dimension(34, 34));
            setBorder(new EmptyBorder(0, 0, 0, 0)); setOpaque(false); setContentAreaFilled(false);
            setBorderPainted(false); setFocusPainted(false); setRolloverEnabled(true);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(event -> state.close(false));
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent event) { repaint(); }
                @Override public void focusLost(FocusEvent event) { repaint(); }
            });
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D)graphics.create(); Theme.quality(g);
            if (getModel().isRollover() || getModel().isPressed()) {
                g.setColor(Theme.WELL); g.fillOval(0, 0, getWidth(), getHeight());
            }
            if (hasFocus()) {
                g.setColor(Theme.ACCENT); g.setStroke(new BasicStroke(1.5f)); g.drawOval(1, 1, getWidth() - 3, getHeight() - 3);
            }
            g.setColor(Theme.INK); g.setStroke(new BasicStroke(1.7f * 20 / 24, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            double cx = getWidth() / 2d, cy = getHeight() / 2d;
            g.draw(new java.awt.geom.Line2D.Double(cx - 5, cy - 5, cx + 5, cy + 5));
            g.draw(new java.awt.geom.Line2D.Double(cx + 5, cy - 5, cx - 5, cy + 5)); g.dispose();
        }
    }
}
