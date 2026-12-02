package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.client.ClientWindow;
import vn.nhom9.quiz.common.Models.QuestionEvent;
import vn.nhom9.quiz.server.ExamServer;
import vn.nhom9.quiz.ui.ActionButton;
import vn.nhom9.quiz.ui.MotionPanel;
import vn.nhom9.quiz.ui.Theme;
import vn.nhom9.quiz.ui.ThemeReveal;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.text.Document;
import java.awt.*;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Rendered circular-mask and live TCP regressions for Marlo theme transitions. */
public final class ThemeRevealChecks {
    private static final Path EVIDENCE = Path.of(".build", "theme-evidence");
    private static int passed;
    private ThemeRevealChecks() {}

    public static void main(String[] args) throws Exception {
        Files.createDirectories(EVIDENCE);
        edt(() -> { Theme.install(); Theme.reducedMotion = false; Theme.setDark(false); return null; });
        String vietnamese = "Sẵn sàng cho một khởi đầu tốt. Kết nối máy chủ. Cấu hình dữ liệu. Thông tin thí sinh. "
                + "Phòng thi. Kết quả bài thi. Nguyễn Văn Đặng. Ắ Ằ Ẳ Ẵ Ặ Ấ Ầ Ẩ Ẫ Ậ Ế Ề Ể Ễ Ệ Ố Ồ Ổ Ỗ Ộ Ớ Ờ Ở Ỡ Ợ Ứ Ừ Ử Ữ Ự Ỳ Ỷ Ỹ Ỵ";
        check(Theme.font(14, Font.PLAIN).getFamily().contains("Urbanist")
                        && Theme.font(14, Font.BOLD).getFamily().contains("Urbanist"),
                "The real bundled Marlo Urbanist typeface loads in regular and bold weights");
        check(Theme.font(14, Font.PLAIN).canDisplayUpTo(vietnamese) == -1
                        && Theme.font(14, Font.BOLD).canDisplayUpTo(vietnamese) == -1
                        && Theme.mediumFont(14).canDisplayUpTo(vietnamese) == -1
                        && Theme.semiboldFont(14).canDisplayUpTo(vietnamese) == -1,
                "All four bundled font weights cover Vietnamese exam labels without missing glyphs");
        circleAndFormState();
        liveCandidate();
        recordClientThemes();
        edt(() -> { Theme.setDark(false); Theme.reducedMotion = false; return null; });
        System.out.println("THEME CHECKS PASSED: " + passed + "; evidence=" + EVIDENCE.toAbsolutePath());
    }

    private static void circleAndFormState() throws Exception {
        JTextField input = edt(() -> Theme.field("Mã sinh viên / tiếng Việt: Nguyễn Văn An"));
        AtomicReference<ActionButton> toggleRef = new AtomicReference<>();
        JFrame frame = edt(() -> {
            JFrame f = new JFrame("ThemeRevealChecks — test-owned window");
            f.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            JPanel root = new JPanel(new BorderLayout()); root.setBackground(Theme.BG);
            JPanel top = new JPanel(new FlowLayout(FlowLayout.RIGHT)); top.setOpaque(false);
            ActionButton toggle = ThemeReveal.createToggle(f); toggleRef.set(toggle); top.add(toggle);
            root.add(top, BorderLayout.NORTH);
            JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 30, 20)); form.setOpaque(false);
            input.setPreferredSize(new Dimension(470, 46)); form.add(input); root.add(form, BorderLayout.SOUTH);
            f.setContentPane(root); f.setSize(780, 520); f.setLocation(-5000, -5000); f.setVisible(true);
            input.select(3, 14); input.requestFocusInWindow();
            return f;
        });
        ActionButton toggle = toggleRef.get();
        Document originalDocument = edt(input::getDocument);
        Component previousGlass = edt(frame::getGlassPane);
        String originalText = edt(input::getText);
        int originalDot = edt(() -> input.getCaret().getDot());
        int originalMark = edt(() -> input.getCaret().getMark());
        try {
            // A separate frame and a real paint capture distinguish a radial reveal from a full-screen color fade.
            BufferedImage light = edt(() -> capture(frame.getRootPane()));
            long started = System.nanoTime();
            edt(() -> { ThemeReveal.toggle(frame, toggle); return null; });
            check(edt(Theme::isDark), "Light-to-dark updates the live palette immediately under its reveal mask");
            waitFor("dark reveal starts", 500, () -> edt(() -> ThemeReveal.isAnimating(frame)));
            RevealSample darkSample = middle(frame);
            check(darkSample.radius > 0 && darkSample.radius < darkSample.maximum,
                    "The running reveal has a partial circular radius, rather than changing every pixel at once");
            waitFor("dark reveal completes", 1600, () -> !edt(() -> ThemeReveal.isAnimating(frame)));
            long elapsed = (System.nanoTime() - started) / 1_000_000;
            BufferedImage dark = edt(() -> capture(frame.getRootPane()));
            check(elapsed >= 350 && elapsed < 1500, "Theme reveal completes on its 450 ms timeline (with host scheduling tolerance)");
            assertCircle(light, darkSample, dark, "dark");
            check(edt(() -> frame.getGlassPane() == previousGlass && !frame.getGlassPane().isVisible()),
                    "Completion removes the mask and restores the window's previous glass pane");
            check(edt(() -> input.getDocument() == originalDocument && originalText.equals(input.getText())
                            && input.getCaret().getDot() == originalDot && input.getCaret().getMark() == originalMark),
                    "A theme switch preserves the field document, Vietnamese text, caret and selection");

            edt(() -> { ThemeReveal.toggle(frame, toggle); return null; });
            RevealSample lightSample = middle(frame);
            waitFor("light reveal completes", 1600, () -> !edt(() -> ThemeReveal.isAnimating(frame)));
            BufferedImage lightAgain = edt(() -> capture(frame.getRootPane()));
            check(!edt(Theme::isDark), "Dark-to-light restores the light palette");
            assertCircle(dark, lightSample, lightAgain, "light");
            check(colorDistance(light.getRGB(16, 200), lightAgain.getRGB(16, 200)) < 4,
                    "A complete dark/light round trip restores the original surface color");

            edt(() -> { ThemeReveal.toggle(frame, toggle); ThemeReveal.toggle(frame, toggle); ThemeReveal.finish(frame); return null; });
            check(!edt(Theme::isDark) && !edt(() -> ThemeReveal.isAnimating(frame)),
                    "Rapid repeated toggles honor the latest target and leave no running overlay");
            edt(() -> { Theme.reducedMotion = true; ThemeReveal.toggle(frame, toggle); return null; });
            check(edt(Theme::isDark) && !edt(() -> ThemeReveal.isAnimating(frame)),
                    "Reduced motion changes theme immediately without starting a radial animation");
            edt(() -> { Theme.reducedMotion = false; ThemeReveal.toggle(frame, toggle); frame.dispose(); return null; });
            check(!edt(() -> ThemeReveal.isAnimating(frame)), "Disposing a window stops its theme animation");
        } finally { edt(() -> { ThemeReveal.finish(frame); frame.dispose(); Theme.setDark(false); Theme.reducedMotion = false; return null; }); }
    }

    private static RevealSample middle(JFrame frame) throws Exception {
        AtomicReference<RevealSample> sample = new AtomicReference<>();
        waitFor("partial circular reveal", 1200, () -> edt(() -> {
            if (!ThemeReveal.isAnimating(frame)) return false;
            double radius = ThemeReveal.radius(frame), maximum = ThemeReveal.maxRadius(frame);
            if (radius < maximum * .16 || radius > maximum * .67) return false;
            Point2D center = ThemeReveal.center(frame);
            sample.set(new RevealSample(capture(frame.getRootPane()), center.getX(), center.getY(), radius, maximum));
            return true;
        }));
        return sample.get();
    }

    private static void assertCircle(BufferedImage old, RevealSample middle, BufferedImage next, String name) throws Exception {
        int inside = 0, insideMatches = 0, outside = 0, outsideMatches = 0;
        for (int y = 10; y < next.getHeight() - 10; y += 5) for (int x = 10; x < next.getWidth() - 10; x += 5) {
            int before = old.getRGB(x, y), after = next.getRGB(x, y), actual = middle.image.getRGB(x, y);
            if (colorDistance(before, after) < 60) continue;
            double distance = Point2D.distance(x, y, middle.x, middle.y);
            if (distance < middle.radius - 15) { inside++; if (colorDistance(actual, after) < 12) insideMatches++; }
            if (distance > middle.radius + 15) { outside++; if (colorDistance(actual, before) < 12) outsideMatches++; }
        }
        check(inside > 80 && outside > 80 && insideMatches >= inside * .97 && outsideMatches >= outside * .97,
                "Rendered " + name + " reveal shows the new theme inside its circle and the old theme outside ("
                        + insideMatches + "/" + inside + ", " + outsideMatches + "/" + outside + ")");
        ImageIO.write(old, "png", EVIDENCE.resolve(name + "-before.png").toFile());
        ImageIO.write(middle.image, "png", EVIDENCE.resolve(name + "-circle.png").toFile());
        ImageIO.write(next, "png", EVIDENCE.resolve(name + "-after.png").toFile());
    }

    private static void liveCandidate() throws Exception {
        ClientWindow window = edt(() -> {
            Theme.reducedMotion = true; Theme.setDark(false);
            ClientWindow w = new ClientWindow(); w.setLocation(-5000, -5000); w.setVisible(true); return w;
        });
        try (ExamServer server = new ExamServer(0, true, 30, ignored -> {})) {
            server.start();
            edt(() -> {
                field(window, "hostField", JTextField.class).setText("localhost");
                field(window, "portField", JTextField.class).setText(Integer.toString(server.port()));
                field(window, "primary", JButton.class).doClick(0); return null;
            });
            waitFor("database", 5000, () -> screen(window, "DATABASE")); click(window, "primary");
            waitFor("student", 5000, () -> screen(window, "STUDENT"));
            edt(() -> {
                field(window, "studentId", JTextField.class).setText("THEME_QA");
                field(window, "studentName", JTextField.class).setText("Thí sinh kiểm tra sáng tối");
                field(window, "studentPhone", JTextField.class).setText("0901234567");
                field(window, "primary", JButton.class).doClick(0); return null;
            });
            waitFor("ready", 5000, () -> edt(() -> field(window, "primary", JButton.class).getText().startsWith("Bắt đầu")));
            click(window, "primary");
            waitFor("question", 5000, () -> edt(() -> field(window, "currentQuestion", QuestionEvent.class) != null));
            QuestionEvent original = edt(() -> field(window, "currentQuestion", QuestionEvent.class));
            javax.swing.Timer countdown = edt(() -> field(window, "questionTimer", javax.swing.Timer.class));
            edt(() -> {
                AbstractButton answer = (AbstractButton) java.lang.reflect.Array.get(field(window, "options", Object.class), 1);
                answer.doClick(0); Theme.reducedMotion = false;
                JComponent toggle = (JComponent) findByName(window, "theme-toggle");
                if (toggle == null) throw new AssertionError("Missing theme-toggle control in actual ClientWindow");
                ThemeReveal.toggle(window, toggle); return null;
            });
            String selection = edt(() -> field(window, "selectedOption", String.class));
            Thread.sleep(230);
            QuestionEvent after = edt(() -> field(window, "currentQuestion", QuestionEvent.class));
            check(original.attemptId().equals(after.attemptId()) && original.question().id() == after.question().id()
                            && original.deadlineEpochMillis() == after.deadlineEpochMillis(),
                    "Switching theme preserves the active TCP attempt, question and server deadline");
            check(edt(countdown::isRunning) && server.activeCount() == 1 && "B".equals(selection)
                            && selection.equals(edt(() -> field(window, "selectedOption", String.class))),
                    "Countdown, connection and selected answer remain live during the radial reveal");
            ThemeRevealChecks.waitFor("active exam reveal", 1600, () -> !edt(() -> ThemeReveal.isAnimating(window)));
            BufferedImage answerPaint = edt(() -> capture((Component) java.lang.reflect.Array.get(field(window, "options", Object.class), 0)));
            int brightTextPixels = 0;
            for (int y = 8; y < answerPaint.getHeight() - 8; y++) for (int x = 64; x < answerPaint.getWidth() - 18; x++) {
                int p = answerPaint.getRGB(x, y);
                if (((p >>> 16) & 255) > 150 && ((p >>> 8) & 255) > 150 && (p & 255) > 150) brightTextPixels++;
            }
            check(brightTextPixels > 15, "Actual HTML answer text paints in a readable light color on dark option surfaces");
            ImageIO.write(edt(() -> capture(window.getRootPane())), "png", EVIDENCE.resolve("exam-dark-live-tcp.png").toFile());
        } finally { edt(() -> { ThemeReveal.finish(window); window.dispose(); Theme.setDark(false); return null; }); }
    }

    private static void recordClientThemes() throws Exception {
        ClientWindow window = edt(() -> {
            Theme.setDark(false); Theme.reducedMotion = true;
            ClientWindow w = new ClientWindow(); w.setLocation(-5000, -5000); w.setVisible(true); MotionPanel.finishAll(w);
            return w;
        });
        try {
            Thread.sleep(80); // Let windowOpened run while reduced motion is still enabled.
            edt(() -> { MotionPanel.finishAll(window); Theme.reducedMotion = false; return null; });
            JComponent toggle = edt(() -> (JComponent) findByName(window, "theme-toggle"));
            if (toggle == null) throw new AssertionError("Missing theme-toggle control");
            List<BufferedImage> images = new ArrayList<>(); List<Long> samples = new ArrayList<>();
            images.add(edt(() -> capture(window.getRootPane()))); samples.add(0L);
            long started = System.nanoTime();
            edt(() -> { ThemeReveal.toggle(window, toggle); return null; });
            for (int i = 1; i <= 22; i++) {
                long remaining = started + i * 30_000_000L - System.nanoTime();
                if (remaining > 0) Thread.sleep(Math.max(1, remaining / 1_000_000));
                images.add(edt(() -> capture(window.getRootPane()))); samples.add((System.nanoTime() - started) / 1_000_000);
            }
            Thread.sleep(180);
            started = System.nanoTime();
            edt(() -> { ThemeReveal.toggle(window, toggle); return null; });
            for (int i = 1; i <= 22; i++) {
                long remaining = started + i * 30_000_000L - System.nanoTime();
                if (remaining > 0) Thread.sleep(Math.max(1, remaining / 1_000_000));
                images.add(edt(() -> capture(window.getRootPane()))); samples.add((System.nanoTime() - started) / 1_000_000 + 840);
            }
            int distinct = 0;
            Path frames = EVIDENCE.resolve("frames"); Files.createDirectories(frames);
            for (int i = 0; i < images.size(); i++) {
                if (i > 0 && changedPixels(images.get(i - 1), images.get(i)) > 500) distinct++;
                ImageIO.write(images.get(i), "png", frames.resolve(String.format("theme-%03d.png", i)).toFile());
            }
            Files.writeString(EVIDENCE.resolve("samples-ms.txt"), samples.toString(), StandardCharsets.UTF_8);
            check(distinct >= 8, "Actual ClientWindow recording contains multiple circular-reveal frames in both directions");
            System.out.println("RECORDED: " + images.size() + " live ClientWindow theme frames in " + frames.toAbsolutePath());
        } finally { edt(() -> { ThemeReveal.finish(window); window.dispose(); Theme.setDark(false); return null; }); }
    }

    private record RevealSample(BufferedImage image, double x, double y, double radius, double maximum) {}
    private static BufferedImage capture(Component component) {
        BufferedImage image = new BufferedImage(component.getWidth(), component.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics(); component.paint(g); g.dispose(); return image;
    }
    private static int colorDistance(int p, int q) {
        return Math.abs((p & 255) - (q & 255)) + Math.abs(((p >>> 8) & 255) - ((q >>> 8) & 255))
                + Math.abs(((p >>> 16) & 255) - ((q >>> 16) & 255));
    }
    private static int changedPixels(BufferedImage a, BufferedImage b) {
        int changed = 0;
        for (int y = 0; y < a.getHeight(); y += 3) for (int x = 0; x < a.getWidth(); x += 3)
            if (colorDistance(a.getRGB(x, y), b.getRGB(x, y)) > 20) changed++;
        return changed;
    }
    private static Component findByName(Component component, String name) {
        if (name.equals(component.getName())) return component;
        if (component instanceof Container c) for (Component child : c.getComponents()) {
            Component found = findByName(child, name); if (found != null) return found;
        }
        return null;
    }
    private static boolean screen(ClientWindow w, String screen) throws Exception { return edt(() -> field(w, "screen", Object.class).toString().equals(screen)); }
    private static void click(ClientWindow w, String name) throws Exception { edt(() -> { field(w, name, JButton.class).doClick(0); return null; }); }
    private static <T> T field(Object object, String name, Class<T> type) throws Exception {
        Field field = object.getClass().getDeclaredField(name); field.setAccessible(true); return type.cast(field.get(object));
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) return action.call();
        AtomicReference<T> value = new AtomicReference<>(); AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> { try { value.set(action.call()); } catch (Throwable e) { failure.set(e); } });
        if (failure.get() instanceof Exception e) throw e;
        if (failure.get() instanceof Error e) throw e;
        return value.get();
    }
    private static void waitFor(String label, long milliseconds, Callable<Boolean> condition) throws Exception {
        long end = System.nanoTime() + milliseconds * 1_000_000;
        while (System.nanoTime() < end) { if (condition.call()) return; Thread.sleep(10); }
        throw new AssertionError("Timed out: " + label);
    }
    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
        System.out.println("PASS THEME " + (++passed) + ": " + label);
    }
}
