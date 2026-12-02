package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.client.ClientWindow;
import vn.nhom9.quiz.common.Models.QuestionEvent;
import vn.nhom9.quiz.server.ExamServer;
import vn.nhom9.quiz.ui.MotionPanel;
import vn.nhom9.quiz.ui.MotionTitle;
import vn.nhom9.quiz.ui.RoundedPanel;
import vn.nhom9.quiz.ui.Theme;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Visual/lifecycle regressions for the native Marlo-style animation layer. */
public final class MotionChecks {
    private static final Path EVIDENCE = Path.of(".build", "motion-evidence");
    private static int passed;

    private MotionChecks() {}

    public static void main(String[] args) throws Exception {
        Files.createDirectories(EVIDENCE);
        edt(() -> { Theme.install(); Theme.reducedMotion = false; return null; });
        lifecycle();
        candidateFlow();
        recordEntrance();
        System.out.println("MOTION CHECKS PASSED: " + passed + "; evidence=" + EVIDENCE.toAbsolutePath());
    }

    private static void lifecycle() throws Exception {
        AtomicReference<MotionPanel> panelRef = new AtomicReference<>();
        JFrame frame = edt(() -> {
            JFrame f = new JFrame("MotionChecks — test-owned window");
            f.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            MotionPanel panel = new MotionPanel();
            panel.add(page("Thẻ xuất hiện lần lượt", "FIRST"));
            f.setContentPane(panel);
            f.setSize(760, 450);
            f.setLocation(-5000, -5000);
            panel.reveal();
            panelRef.set(panel);
            return f;
        });
        MotionPanel panel = panelRef.get();
        try {
            // This is deliberately longer than the former 380ms animation.
            Thread.sleep(1100);
            check(!edt(panel::isShowing), "Pre-show animation request does not expose a hidden frame");
            edt(() -> { frame.setVisible(true); return null; });
            waitFor("first visible animation", 500, () -> edt(panel::isAnimating));
            check(edt(panel::isAnimating), "Initial animation starts when shown, even after construction was delayed");
            BufferedImage early = edt(() -> capture(panel));
            Thread.sleep(190);
            BufferedImage middle = edt(() -> capture(panel));
            check(changedPixels(early, middle) > 200, "Actual painted content changes during the entrance timeline");
            waitFor("entrance completion", 5000, () -> !edt(panel::isAnimating));
            BufferedImage finalFrame = edt(() -> capture(panel));
            check(changedPixels(early, finalFrame) > 1500, "Entrance moves and reveals content rather than remaining a static frame");
            ImageIO.write(early, "png", EVIDENCE.resolve("engine-early.png").toFile());
            ImageIO.write(middle, "png", EVIDENCE.resolve("engine-middle.png").toFile());
            ImageIO.write(finalFrame, "png", EVIDENCE.resolve("engine-final.png").toFile());

            edt(() -> { panel.replay(); return null; });
            waitFor("replay", 500, () -> edt(panel::isAnimating));
            edt(() -> { Theme.reducedMotion = true; MotionPanel.finishAll(frame); return null; });
            check(!edt(panel::isAnimating), "Reduced motion immediately finishes an active timeline");
            check(changedPixels(finalFrame, edt(() -> capture(panel))) < 100,
                    "Reduced-motion finish paints the fully visible live interface");

            edt(() -> {
                Theme.reducedMotion = false;
                panel.transitionTo(page("Trang tạm", "STALE"), 1);
                panel.transitionTo(page("Trang mới nhất", "LATEST"), 1);
                return null;
            });
            waitFor("rapid transition completion", 5000, () -> !edt(panel::isAnimating));
            check(edt(() -> containsText(panel, "LATEST") && !containsText(panel, "STALE")),
                    "Rapid transitions keep the newest page and discard stale outgoing content");
            edt(() -> { panel.replay(); return null; });
            waitFor("before disposal", 500, () -> edt(panel::isAnimating));
            edt(() -> { frame.dispose(); return null; });
            check(!edt(panel::isAnimating), "Disposing the test window stops its animation timeline");
        } finally {
            edt(() -> { frame.dispose(); Theme.reducedMotion = false; return null; });
        }
    }

    private static JPanel page(String title, String marker) {
        JPanel page = new JPanel(new BorderLayout(18, 18));
        page.setBackground(Theme.BG);
        page.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
        page.add(new MotionTitle(title, Theme.font(28, Font.BOLD), Theme.INK), BorderLayout.NORTH);
        JPanel cards = new JPanel(new GridLayout(1, 3, 14, 0));
        cards.setOpaque(false);
        for (int i = 0; i < 3; i++) {
            RoundedPanel card = new RoundedPanel(i == 2 ? Theme.PEACH : Theme.CARD, 28);
            card.setBorder(BorderFactory.createEmptyBorder(24, 16, 24, 16));
            JLabel label = Theme.label(marker + " " + (i + 1), 20, Theme.INK, true);
            label.setHorizontalAlignment(SwingConstants.CENTER);
            card.add(label);
            cards.add(card);
        }
        page.add(cards, BorderLayout.CENTER);
        return page;
    }

    private static void candidateFlow() throws Exception {
        ClientWindow window = edt(() -> {
            ClientWindow w = new ClientWindow();
            w.setLocation(-5000, -5000);
            w.setVisible(true);
            return w;
        });
        try (ExamServer server = new ExamServer(0, true, 30, ignored -> {})) {
            server.start();
            edt(() -> {
                field(window, "hostField", JTextField.class).setText("localhost");
                field(window, "portField", JTextField.class).setText(Integer.toString(server.port()));
                field(window, "primary", JButton.class).doClick(0);
                return null;
            });
            waitFor("database", 5000, () -> screen(window, "DATABASE"));
            click(window, "primary");
            waitFor("student", 5000, () -> screen(window, "STUDENT"));
            edt(() -> {
                field(window, "studentId", JTextField.class).setText("MOTION_QA");
                field(window, "studentName", JTextField.class).setText("Thí sinh kiểm tra chuyển động");
                field(window, "studentPhone", JTextField.class).setText("0901234567");
                field(window, "primary", JButton.class).doClick(0);
                return null;
            });
            waitFor("ready", 5000, () -> edt(() -> field(window, "primary", JButton.class).getText().startsWith("Bắt đầu")));
            click(window, "primary");
            waitFor("first question", 5000, () -> edt(() -> field(window, "currentQuestion", QuestionEvent.class) != null));
            QuestionEvent original = edt(() -> field(window, "currentQuestion", QuestionEvent.class));
            javax.swing.Timer countdown = edt(() -> field(window, "questionTimer", javax.swing.Timer.class));
            edt(() -> { ClientWindow.class.getMethod("replayAnimations").invoke(window); return null; });
            Thread.sleep(230);
            QuestionEvent afterReplay = edt(() -> field(window, "currentQuestion", QuestionEvent.class));
            check(original.attemptId().equals(afterReplay.attemptId()) && original.question().id() == afterReplay.question().id()
                            && original.deadlineEpochMillis() == afterReplay.deadlineEpochMillis(),
                    "Replaying entrance leaves the current TCP attempt, question and deadline unchanged");
            check(edt(countdown::isRunning) && server.activeCount() == 1,
                    "The live countdown and server exam continue while the appearance effect runs");
        } finally { edt(() -> { window.dispose(); return null; }); }
    }

    private static void recordEntrance() throws Exception {
        Path frames = EVIDENCE.resolve("frames");
        Files.createDirectories(frames);
        ClientWindow window = edt(() -> {
            Theme.reducedMotion = false;
            ClientWindow w = new ClientWindow();
            w.setLocation(-5000, -5000);
            w.setVisible(true);
            return w;
        });
        List<Long> samples = new ArrayList<>();
        List<BufferedImage> images = new ArrayList<>();
        long start = System.nanoTime();
        try {
            for (int i = 0; i < 48; i++) {
                long target = start + i * 50_000_000L;
                long remaining = target - System.nanoTime();
                if (remaining > 0) Thread.sleep(Math.max(1, remaining / 1_000_000L));
                BufferedImage image = edt(() -> capture(window.getContentPane()));
                images.add(image);
                samples.add((System.nanoTime() - start) / 1_000_000L);
            }
            int changes = 0;
            for (int i = 1; i < images.size(); i++) if (changedPixels(images.get(i - 1), images.get(i)) > 100) changes++;
            check(changes >= 6, "Recorded opening contains multiple distinct rendered animation frames");
            for (int i = 0; i < images.size(); i++)
                ImageIO.write(images.get(i), "png", frames.resolve(String.format("client-%03d.png", i)).toFile());
            Files.writeString(EVIDENCE.resolve("samples-ms.txt"), samples.toString(), StandardCharsets.UTF_8);
            ImageIO.write(images.get(images.size() - 1), "png", EVIDENCE.resolve("client-final.png").toFile());
            System.out.println("RECORDED: " + images.size() + " actual live Swing frames in " + frames.toAbsolutePath());
        } finally { edt(() -> { window.dispose(); return null; }); }
    }

    private static BufferedImage capture(Component component) {
        BufferedImage image = new BufferedImage(component.getWidth(), component.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Theme.BG);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        component.paint(graphics);
        graphics.dispose();
        return image;
    }

    private static int changedPixels(BufferedImage a, BufferedImage b) {
        int changed = 0;
        for (int y = 0; y < Math.min(a.getHeight(), b.getHeight()); y += 2)
            for (int x = 0; x < Math.min(a.getWidth(), b.getWidth()); x += 2) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                if (Math.abs((p & 255) - (q & 255)) + Math.abs(((p >>> 8) & 255) - ((q >>> 8) & 255))
                        + Math.abs(((p >>> 16) & 255) - ((q >>> 16) & 255)) > 20) changed++;
            }
        return changed;
    }

    private static boolean containsText(Component c, String target) {
        if (c instanceof JLabel label && label.getText().contains(target)) return true;
        if (c instanceof Container container) for (Component child : container.getComponents())
            if (containsText(child, target)) return true;
        return false;
    }
    private static boolean screen(ClientWindow window, String screen) throws Exception {
        return edt(() -> field(window, "screen", Object.class).toString().equals(screen));
    }
    private static void click(ClientWindow window, String name) throws Exception {
        edt(() -> { field(window, name, JButton.class).doClick(0); return null; });
    }
    private static <T> T field(Object object, String name, Class<T> type) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(object));
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) return action.call();
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<Exception> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> { try { value.set(action.call()); } catch (Exception e) { failure.set(e); } });
        if (failure.get() != null) throw failure.get();
        return value.get();
    }
    private static void waitFor(String label, long milliseconds, Callable<Boolean> condition) throws Exception {
        long end = System.nanoTime() + milliseconds * 1_000_000L;
        while (System.nanoTime() < end) { if (condition.call()) return; Thread.sleep(15); }
        throw new AssertionError("Timed out: " + label);
    }
    private static void check(boolean result, String label) {
        if (!result) throw new AssertionError(label);
        System.out.println("PASS MOTION " + (++passed) + ": " + label);
    }
}
