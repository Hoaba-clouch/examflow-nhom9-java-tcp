package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.client.ClientWindow;
import vn.nhom9.quiz.common.Models.QuestionEvent;
import vn.nhom9.quiz.server.ExamServer;
import vn.nhom9.quiz.server.ServerWindow;
import vn.nhom9.quiz.ui.MarloModal;
import vn.nhom9.quiz.ui.Theme;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Native test-owned windows only; verifies the modal and real DEMO exam cancellation paths. */
public final class ModalChecks {
    private static final Path EVIDENCE = Path.of(".build", "modal-evidence");
    private static final String MESSAGE = "Hướng dẫn ExamFlow\n\nChọn đáp án, kiểm tra thông tin và tiếp tục.\n"
            + "Tiếng Việt: Nguyễn Văn Đặng — Ắ Ằ Ẳ Ẵ Ặ Ấ Ầ Ẩ Ẫ Ậ Ế Ề Ể Ễ Ệ Ớ Ờ Ở Ỡ Ợ Ứ Ừ Ử Ữ Ự.";
    private static final List<JFrame> OWNERS = new ArrayList<>();
    private static final List<Invocation> INVOCATIONS = new ArrayList<>();
    private static Robot robot;
    private static int passed;

    private ModalChecks() {}

    public static void main(String[] args) throws Exception {
        boolean core = args.length == 0 || List.of(args).contains("--core");
        boolean integration = args.length == 0 || List.of(args).contains("--integration");
        boolean recording = args.length == 0 || List.of(args).contains("--record");
        if (!core && !integration && !recording) throw new IllegalArgumentException("Use --core, --integration or --record");
        if (GraphicsEnvironment.isHeadless()) throw new IllegalStateException("ModalChecks requires a native desktop");
        Files.createDirectories(EVIDENCE);
        robot = new Robot(); robot.setAutoDelay(20);
        edt(() -> { Theme.install(); Theme.setDark(false); Theme.reducedMotion = false; return null; });
        try {
            if (core) { informationLifecycle(); confirmationResults(); interruptionAndReducedMotion(); compactAndDark(); }
            if (integration) actualApplicationPaths();
            if (recording) { record(false); record(true); }
            check(edt(() -> OWNERS.stream().noneMatch(Window::isDisplayable)), "All test-owned native windows are disposed");
            for (Invocation invocation : INVOCATIONS) invocation.checkFailure();
            System.out.println("MODAL CHECKS PASSED: " + passed + "; evidence=" + EVIDENCE.toAbsolutePath());
        } finally {
            edt(() -> {
                for (JFrame owner : OWNERS) { MarloModal.dismiss(owner); owner.dispose(); }
                Theme.setDark(false); Theme.reducedMotion = false; return null;
            });
        }
    }

    private static void informationLifecycle() throws Exception {
        Fixture fixture = fixture(780, 560);
        JFrame owner = fixture.owner;
        AtomicInteger ticks = new AtomicInteger();
        javax.swing.Timer pulse = edt(() -> { javax.swing.Timer t = new javax.swing.Timer(20, e -> ticks.incrementAndGet()); t.start(); return t; });
        try {
            focus(fixture.input);
            long openingStarted = System.nanoTime();
            Invocation call = information(owner, "Hướng dẫn sử dụng", "THÔNG TIN", MESSAGE);
            JDialog dialog = shown(owner);
            System.out.println("OPEN PROBE: visible after " + elapsed(openingStarted) + " ms; progress=" + edt(() -> MarloModal.progress(owner)));
            waitFor("visible partial opening", 1500, () -> edt(() -> MarloModal.isAnimating(owner)
                    && MarloModal.progress(owner) > 0 && MarloModal.progress(owner) < .98));
            assertNativeDpiCache(owner);
            assertNativeOpening(owner, dialog);
            check(edt(() -> dialog.isUndecorated() && dialog.getModalityType() == Dialog.ModalityType.DOCUMENT_MODAL
                            && dialog.getOwner() == owner), "The owned surface is an undecorated document-modal JDialog");
            check(edt(() -> dialog.getBounds().equals(new Rectangle(owner.getRootPane().getLocationOnScreen(), owner.getRootPane().getSize()))),
                    "The modal overlay covers precisely the owner's root pane");
            check(edt(() -> findType(dialog, JOptionPane.class) == null), "The modal contains native custom content without JOptionPane");
            check(call.returned.get() == 0, "The caller waits while the modal is open");
            List<javax.swing.Timer> timers = edt(() -> modalTimers(dialog));
            settled(owner);
            check(edt(() -> Math.abs(MarloModal.progress(owner) - 1) < .001), "Opening settles on a fully visible surface");
            check(ticks.get() >= 5, "The underlying Swing timer continues during the modal's nested event loop");
            check(edt(() -> allText(named(dialog, "marlo-modal-message")).contains("Nguyễn Văn Đặng")),
                    "The message retains native Vietnamese text and accents");
            check(edt(() -> nativeFonts(dialog)), "All modal text uses the bundled Vietnamese-capable native font family");
            assertCardInsideAndCentered(dialog, "The resting 520 px card is centered inside its owner");
            ImageIO.write(captureNative(dialog), "png", EVIDENCE.resolve("light-rest.png").toFile());
            focus(namedEdt(dialog, "marlo-modal-primary"));
            for (int i = 0; i < 9; i++) {
                key(KeyEvent.VK_TAB);
                check(withinDialog(nativeFocusAfterTraversal(dialog, "Tab step " + (i + 1)), dialog),
                        "Tab traversal stays in the active modal (step " + (i + 1) + ")");
            }
            robot.keyPress(KeyEvent.VK_SHIFT); key(KeyEvent.VK_TAB); robot.keyRelease(KeyEvent.VK_SHIFT);
            check(withinDialog(nativeFocusAfterTraversal(dialog, "Reverse Tab"), dialog),
                    "Reverse Tab traversal stays in the active modal");
            animatedClose(owner, dialog, call, () -> clickNamed(dialog, "marlo-modal-primary"));
            check(call.returned.get() == 1, "The information call returns exactly once");
            waitFor("focus restored to invoking field", 1500, () -> edt(fixture.input::isFocusOwner));
            check(edt(fixture.input::isFocusOwner), "Closing restores focus to the owner's previous input");
            assertClean(owner, dialog, timers);

            for (Dismissal dismissal : List.of(Dismissal.ESCAPE, Dismissal.CLOSE, Dismissal.OUTSIDE)) {
                Invocation next = information(owner, "Đóng hướng dẫn", "THÔNG TIN", MESSAGE);
                JDialog nextDialog = shown(owner); settled(owner);
                animatedClose(owner, nextDialog, next, () -> dismiss(nextDialog, dismissal));
                assertClean(owner, nextDialog, edt(() -> modalTimers(nextDialog)));
            }
        } finally { edt(() -> { pulse.stop(); MarloModal.dismiss(owner); owner.dispose(); return null; }); }
    }

    private static void confirmationResults() throws Exception {
        Fixture fixture = fixture(780, 560); JFrame owner = fixture.owner;
        try {
            for (Dismissal dismissal : Dismissal.values()) {
                Invocation call = launch(() -> MarloModal.confirm(owner, "Xác nhận thoát", "Bài thi đang diễn ra. Bạn muốn đóng ứng dụng?", "Đóng ứng dụng", "Tiếp tục thi"));
                JDialog dialog = shown(owner); settled(owner);
                check(edt(() -> named(dialog, "marlo-modal-primary") instanceof JButton
                                && named(dialog, "marlo-modal-cancel") instanceof JButton), "Confirmation supplies both native action buttons");
                List<javax.swing.Timer> timers = edt(() -> modalTimers(dialog));
                animatedClose(owner, dialog, call, () -> dismiss(dialog, dismissal));
                check(Boolean.valueOf(dismissal == Dismissal.PRIMARY).equals(call.value.get()),
                        dismissal + " yields the expected confirmation result after the exit animation");
                assertClean(owner, dialog, timers);
            }
        } finally { edt(() -> { MarloModal.dismiss(owner); owner.dispose(); return null; }); }
    }

    private static void interruptionAndReducedMotion() throws Exception {
        Fixture fixture = fixture(780, 560); JFrame owner = fixture.owner;
        try {
            Invocation interrupted = information(owner, "Đóng khi đang mở", "THÔNG TIN", MESSAGE);
            JDialog dialog = shown(owner);
            waitFor("opening in progress", 1200, () -> edt(() -> MarloModal.isAnimating(owner) && MarloModal.progress(owner) > 0));
            List<javax.swing.Timer> timers = edt(() -> modalTimers(dialog));
            long closeStart = System.nanoTime();
            edt(() -> {
                clickNamed(dialog, "marlo-modal-close");
                dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING));
                clickNamed(dialog, "marlo-modal-close"); return null;
            });
            waitReturned(interrupted);
            check(interrupted.returned.get() == 1 && elapsed(closeStart) >= Math.min(100, MarloModal.CLOSE_DURATION_MILLIS / 2),
                    "Repeated close requests during opening finish one animated dismissal");
            assertClean(owner, dialog, timers);

            edt(() -> { Theme.reducedMotion = true; return null; });
            Invocation reduced = launch(() -> MarloModal.confirm(owner, "Giảm chuyển động", MESSAGE, "Xác nhận", "Hủy"));
            JDialog reducedDialog = shown(owner);
            check(edt(() -> !MarloModal.isAnimating(owner) && Math.abs(MarloModal.progress(owner) - 1) < .001),
                    "Reduced motion opens directly in the final state");
            long reducedStart = System.nanoTime();
            edt(() -> { clickNamed(reducedDialog, "marlo-modal-cancel"); return null; });
            waitReturned(reduced);
            check(elapsed(reducedStart) < 450 && Boolean.FALSE.equals(reduced.value.get()),
                    "Reduced motion cancels immediately without an animation timer");
            assertClean(owner, reducedDialog, edt(() -> modalTimers(reducedDialog)));
            edt(() -> { Theme.reducedMotion = false; return null; });

            Invocation disposed = information(owner, "Đóng cửa sổ chủ", "THÔNG TIN", MESSAGE);
            JDialog disposedDialog = shown(owner); List<javax.swing.Timer> disposingTimers = edt(() -> modalTimers(disposedDialog));
            edt(() -> { owner.dispose(); return null; });
            waitReturned(disposed);
            check(disposed.returned.get() == 1, "Owner disposal unblocks its modal exactly once");
            assertClean(owner, disposedDialog, disposingTimers);
        } finally { edt(() -> { Theme.reducedMotion = false; MarloModal.dismiss(owner); owner.dispose(); return null; }); }
    }

    private static void compactAndDark() throws Exception {
        StringBuilder longMessage = new StringBuilder();
        for (int i = 1; i <= 45; i++) longMessage.append(i).append(". Hướng dẫn dài: kiểm tra cấu hình, xác nhận thông tin và tiếp tục bài thi.\n");
        longMessage.append("DÒNG CUỐI — Nội dung vẫn đọc được khi cuộn.");
        Fixture fixture = fixture(400, 340); JFrame owner = fixture.owner;
        try {
            edt(() -> { Theme.reducedMotion = true; return null; });
            Invocation compact = information(owner, "Hướng dẫn trong cửa sổ nhỏ", "THÔNG TIN", longMessage.toString());
            JDialog dialog = shown(owner);
            assertCardInsideAndCentered(dialog, "The long-content card fits and centers within a small owner");
            JScrollPane scroll = edt(() -> findType(named(dialog, "marlo-modal-card"), JScrollPane.class));
            check(scroll != null && edt(() -> scroll.getVerticalScrollBar().getMaximum() > scroll.getVerticalScrollBar().getVisibleAmount()),
                    "Long help content is scrollable in a compact window");
            check(edt(() -> allText(named(dialog, "marlo-modal-message")).contains("DÒNG CUỐI")),
                    "The scrollable native message retains its last line");
            edt(() -> { scroll.getVerticalScrollBar().setValue(scroll.getVerticalScrollBar().getMaximum()); return null; });
            ImageIO.write(captureNative(dialog), "png", EVIDENCE.resolve("small-window-scroll.png").toFile());
            edt(() -> { clickNamed(dialog, "marlo-modal-primary"); return null; }); waitReturned(compact);
            edt(() -> { Theme.setDark(true); owner.setSize(780, 560); return null; });
            Invocation dark = information(owner, "Hướng dẫn giao diện tối", "THÔNG TIN", MESSAGE);
            JDialog darkDialog = shown(owner);
            check(edt(() -> nativeFonts(darkDialog)), "Dark-mode text uses the same native Vietnamese-capable fonts");
            ImageIO.write(captureNative(darkDialog), "png", EVIDENCE.resolve("dark-rest.png").toFile());
            edt(() -> { clickNamed(darkDialog, "marlo-modal-primary"); return null; }); waitReturned(dark);
        } finally { edt(() -> { MarloModal.dismiss(owner); owner.dispose(); Theme.setDark(false); Theme.reducedMotion = false; return null; }); }
    }

    private static void actualApplicationPaths() throws Exception {
        int port; try (ServerSocket reserved = new ServerSocket(0)) { port = reserved.getLocalPort(); }
        final int chosenPort = port;
        ServerWindow serverWindow = edt(() -> {
            Theme.reducedMotion = true; Theme.setDark(false);
            ServerWindow w = new ServerWindow(chosenPort, true, 120); w.setSize(1200, 760); own(w); w.finishAnimations(); return w;
        });
        ClientWindow clientWindow = edt(() -> { ClientWindow w = new ClientWindow(); w.setSize(1200, 760); own(w); w.finishAnimations(); return w; });
        ExamServer server = null;
        try {
            verifyHelp(clientWindow, "showHelp", "Hướng dẫn ExamFlow", "DEMO");
            verifyHelp(serverWindow, "help", "Hướng dẫn vận hành", "Firewall");
            edt(() -> { field(serverWindow, "start", JButton.class).doClick(0); return null; });
            waitFor("actual ServerWindow start", 6000, () -> edt(() -> field(serverWindow, "server", ExamServer.class) != null
                    && field(serverWindow, "server", ExamServer.class).isRunning()));
            server = edt(() -> field(serverWindow, "server", ExamServer.class));
            ExamServer activeServer = server;
            edt(() -> {
                field(clientWindow, "hostField", JTextField.class).setText("localhost");
                field(clientWindow, "portField", JTextField.class).setText(Integer.toString(activeServer.port()));
                field(clientWindow, "primary", JButton.class).doClick(0); return null;
            });
            waitFor("modal test database", 5000, () -> screen(clientWindow, "DATABASE"));
            clickField(clientWindow, "primary");
            waitFor("modal test student", 5000, () -> screen(clientWindow, "STUDENT"));
            edt(() -> {
                field(clientWindow, "studentId", JTextField.class).setText("MODAL_QA");
                field(clientWindow, "studentName", JTextField.class).setText("Thí sinh kiểm tra hộp thoại");
                field(clientWindow, "studentPhone", JTextField.class).setText("0901234567");
                field(clientWindow, "primary", JButton.class).doClick(0); return null;
            });
            waitFor("modal test ready", 5000, () -> edt(() -> field(clientWindow, "primary", JButton.class).getText().startsWith("Bắt đầu")));
            clickField(clientWindow, "primary");
            waitFor("modal test active question", 5000, () -> edt(() -> field(clientWindow, "currentQuestion", QuestionEvent.class) != null));
            QuestionEvent original = edt(() -> field(clientWindow, "currentQuestion", QuestionEvent.class));
            Object connection = edt(() -> field(clientWindow, "connection", Object.class));
            javax.swing.Timer countdown = edt(() -> field(clientWindow, "questionTimer", javax.swing.Timer.class));
            edt(() -> { ((AbstractButton) java.lang.reflect.Array.get(field(clientWindow, "options", Object.class), 1)).doClick(0); Theme.reducedMotion = false; return null; });
            String selection = edt(() -> field(clientWindow, "selectedOption", String.class));

            Invocation disconnect = launch(() -> { invoke(clientWindow, "disconnect"); return null; });
            cancelActual(clientWindow, disconnect, "Client disconnect");
            assertExamUnchanged(clientWindow, activeServer, original, connection, countdown, selection, "Canceling disconnect");
            Invocation clientClose = launch(() -> { clientWindow.dispatchEvent(new WindowEvent(clientWindow, WindowEvent.WINDOW_CLOSING)); return null; });
            cancelActual(clientWindow, clientClose, "Client close");
            assertExamUnchanged(clientWindow, activeServer, original, connection, countdown, selection, "Canceling Client close");

            Invocation stop = launch(() -> { field(serverWindow, "stop", JButton.class).doClick(0); return null; });
            cancelActual(serverWindow, stop, "Server stop");
            check(activeServer.isRunning() && activeServer.activeCount() == 1 && edt(() -> !field(serverWindow, "busy", Boolean.class)),
                    "Canceling Server stop preserves the running listener and active attempt");
            Invocation serverClose = launch(() -> { serverWindow.dispatchEvent(new WindowEvent(serverWindow, WindowEvent.WINDOW_CLOSING)); return null; });
            cancelActual(serverWindow, serverClose, "Server close");
            check(activeServer.isRunning() && activeServer.activeCount() == 1 && edt(serverWindow::isDisplayable)
                            && edt(() -> field(serverWindow, "refresher", javax.swing.Timer.class).isRunning()),
                    "Canceling Server close preserves its active exam, monitoring timer and native window");
            assertExamUnchanged(clientWindow, activeServer, original, connection, countdown, selection, "All canceled live actions");
        } finally {
            if (server != null) server.close();
            edt(() -> { MarloModal.dismiss(clientWindow); MarloModal.dismiss(serverWindow); clientWindow.dispose(); serverWindow.dispose(); Theme.reducedMotion = false; return null; });
        }
    }

    private static void verifyHelp(JFrame owner, String method, String expectedTitle, String expectedMessage) throws Exception {
        Invocation help = launch(() -> { invoke(owner, method); return null; }); JDialog dialog = shown(owner); settled(owner);
        check(edt(() -> allText(dialog).contains(expectedTitle) && allText(dialog).contains(expectedMessage)),
                owner.getClass().getSimpleName() + " uses the shared native help modal with the original guide content");
        ImageIO.write(captureNative(dialog), "png", EVIDENCE.resolve(owner instanceof ServerWindow
                ? "server-help-native-light.png" : "client-help-native-light.png").toFile());
        edt(() -> { clickNamed(dialog, "marlo-modal-primary"); return null; }); waitReturned(help);
    }

    private static void cancelActual(JFrame owner, Invocation call, String name) throws Exception {
        JDialog dialog = shown(owner); settled(owner);
        animatedClose(owner, dialog, call, () -> clickNamed(dialog, "marlo-modal-cancel"));
        check(call.returned.get() == 1, name + " canceled action returns exactly once");
    }

    private static void assertExamUnchanged(ClientWindow window, ExamServer server, QuestionEvent original,
                                            Object connection, javax.swing.Timer countdown, String selection, String label) throws Exception {
        check(edt(() -> {
            QuestionEvent current = field(window, "currentQuestion", QuestionEvent.class);
            return current != null && current.attemptId().equals(original.attemptId()) && current.question().id() == original.question().id()
                    && current.deadlineEpochMillis() == original.deadlineEpochMillis() && field(window, "connection", Object.class) == connection
                    && field(window, "connected", Boolean.class) && countdown.isRunning() && selection.equals(field(window, "selectedOption", String.class))
                    && window.isDisplayable();
        }) && server.activeCount() == 1, label + " preserves the real TCP attempt, deadline, answer, timer and connection");
    }

    private static void record(boolean dark) throws Exception {
        ServerWindow owner = edt(() -> {
            Theme.setDark(dark); Theme.reducedMotion = true;
            ServerWindow w = new ServerWindow(5000, true, 30); w.setSize(1200, 760); own(w); w.finishAnimations(); return w;
        });
        String name = dark ? "dark" : "light"; Path frames = EVIDENCE.resolve(name + "-frames"); Files.createDirectories(frames);
        List<BufferedImage> images = new ArrayList<>(); List<String> samples = new ArrayList<>();
        try {
            Thread.sleep(100); // Let the real app's windowOpened callback finish while reduced motion is enabled.
            edt(() -> { owner.finishAnimations(); Theme.reducedMotion = false; return null; });
            movePointerToNeutralOwner(owner);
            BufferedImage before = captureNative(owner.getRootPane());
            ImageIO.write(before, "png", EVIDENCE.resolve("server-help-native-" + name + "-before.png").toFile());
            Invocation call = launch(() -> { invoke(owner, "help"); return null; });
            JDialog dialog = shown(owner); Rectangle screenBounds = edt(dialog::getBounds);
            Rectangle frameBounds = edt(() -> {
                Component card = named(dialog, "marlo-modal-card");
                int width = card.getWidth() + 120, height = card.getHeight() + 120;
                return new Rectangle(screenBounds.x + (screenBounds.width - width) / 2,
                        screenBounds.y + (screenBounds.height - height) / 2, width, height).intersection(screenBounds);
            });
            long started = System.nanoTime();
            for (int i = 0; i < 23; i++) {
                sampleAt(started, i * 30L);
                images.add(captureNative(frameBounds));
                samples.add("open," + elapsed(started) + "," + edt(() -> MarloModal.progress(owner)));
            }
            settled(owner);
            ImageIO.write(captureNative(dialog), "png", EVIDENCE.resolve("server-help-native-" + name + ".png").toFile());
            long closing = System.nanoTime(); edt(() -> { clickNamed(dialog, "marlo-modal-primary"); return null; });
            for (int i = 0; i < 10; i++) {
                sampleAt(closing, i * 24L);
                images.add(captureNative(frameBounds));
                samples.add("close," + elapsed(closing) + "," + edt(() -> MarloModal.progress(owner)));
            }
            waitReturned(call);
            images.add(captureNative(frameBounds));
            samples.add("closed," + elapsed(closing) + ",0.0");
            movePointerToNeutralOwner(owner);
            BufferedImage after = captureNative(screenBounds);
            ImageIO.write(after, "png", EVIDENCE.resolve("server-help-native-" + name + "-after.png").toFile());
            int openingChanges = 0, closingChanges = 0; List<String> changes = new ArrayList<>();
            changes.add("index,phase,elapsedMs,opacity,changedSamplePixels");
            changes.add("0," + samples.get(0) + ",0");
            for (int i = 1; i < images.size(); i++) {
                int count = changedPixels(images.get(i - 1), images.get(i));
                changes.add(i + "," + samples.get(i) + "," + count);
                if (count > 100) { if (i < 23) openingChanges++; else closingChanges++; }
            }
            for (int i = 0; i < images.size(); i++) ImageIO.write(images.get(i), "png", frames.resolve(String.format("modal-%03d.png", i)).toFile());
            Files.write(EVIDENCE.resolve(name + "-samples.csv"), samples, StandardCharsets.UTF_8);
            Files.write(EVIDENCE.resolve(name + "-frame-changes.csv"), changes, StandardCharsets.UTF_8);
            Files.writeString(EVIDENCE.resolve(name + "-capture-bounds.txt"), "Full application logical bounds: " + screenBounds
                    + "\nUnscaled native frame crop logical bounds: " + frameBounds + "\nNative frame pixels: "
                    + images.get(0).getWidth() + "x" + images.get(0).getHeight() + "\n", StandardCharsets.UTF_8);
            check(openingChanges >= 5 && closingChanges >= 3, "Recorded " + name + " modal has distinct real Swing opening and closing frames (" + openingChanges + " open, " + closingChanges + " close transitions)");
            check(changedPixels(before, after) < 2000, "The native " + name + " backdrop returns to its unoccluded app pixels after closing");
            System.out.println("RECORDED: " + images.size() + " " + name + " modal frames in " + frames.toAbsolutePath());
        } finally { edt(() -> { MarloModal.dismiss(owner); owner.dispose(); Theme.setDark(false); return null; }); }
    }

    private static void animatedClose(JFrame owner, JDialog dialog, Invocation call, CheckedAction action) throws Exception {
        long started = System.nanoTime();
        edt(() -> { action.run(); return null; });
        check(call.returned.get() == 0 && edt(dialog::isDisplayable), "Dismissal keeps the native dialog and caller alive during exit");
        waitReturned(call);
        long duration = (call.returnedAt - started) / 1_000_000;
        check(duration >= Math.min(120, MarloModal.CLOSE_DURATION_MILLIS * 3 / 5) && duration < 1800,
                "Dismissal returns after its " + MarloModal.CLOSE_DURATION_MILLIS + " ms exit timeline (observed " + duration + " ms)");
        check(!edt(() -> MarloModal.isShowing(owner)) && !edt(dialog::isDisplayable), "The completed exit removes the native dialog");
    }

    /** Observe the very first native show, including the host's cold peer/font setup cost. */
    private static void assertNativeOpening(JFrame owner, JDialog dialog) throws Exception {
        Rectangle bounds = edt(dialog::getBounds); List<BufferedImage> frames = new ArrayList<>();
        List<String> samples = new ArrayList<>(); long began = System.nanoTime();
        for (int i = 0; i < 11; i++) {
            sampleAt(began, i * 35L); frames.add(captureNative(bounds));
            samples.add(elapsed(began) + "," + edt(() -> MarloModal.progress(owner)));
        }
        Path folder = EVIDENCE.resolve("first-native-opening"); Files.createDirectories(folder);
        int changes = 0;
        for (int i = 0; i < frames.size(); i++) {
            ImageIO.write(frames.get(i), "png", folder.resolve(String.format("open-%02d.png", i)).toFile());
            if (i > 0 && changedPixels(frames.get(i - 1), frames.get(i)) > 100) changes++;
        }
        ImageIO.write(frames.get(0), "png", EVIDENCE.resolve("light-opening.png").toFile());
        Files.write(folder.resolve("samples-ms.csv"), samples, StandardCharsets.UTF_8);
        check(changes >= 3, "The first cold native show presents multiple changing on-screen opening frames (" + changes + " transitions)");
    }

    private static void assertNativeDpiCache(JFrame owner) throws Exception {
        String description = edt(() -> {
            Object state = owner.getRootPane().getClientProperty(MarloModal.class.getName() + ".state");
            if (state == null || !MarloModal.isAnimating(owner)) return "missing opening state";
            Component card = field(state, "card", Component.class);
            BufferedImage image = field(state, "cardImage", BufferedImage.class);
            GraphicsConfiguration configuration = card.getGraphicsConfiguration();
            if (image == null || configuration == null) return "missing realized card cache or graphics configuration";
            double sx = Math.abs(configuration.getDefaultTransform().getScaleX());
            double sy = Math.abs(configuration.getDefaultTransform().getScaleY());
            int expectedWidth = Math.max(1, (int) Math.ceil(card.getWidth() * sx));
            int expectedHeight = Math.max(1, (int) Math.ceil(card.getHeight() * sy));
            String details = card.getWidth() + "x" + card.getHeight() + " logical, " + sx + "x" + sy
                    + " monitor scale, " + image.getWidth() + "x" + image.getHeight() + " cached pixels";
            if (image.getWidth() != expectedWidth || image.getHeight() != expectedHeight) return "mismatch: " + details;
            return "PASS: " + details;
        });
        check(description.startsWith("PASS:"), "The first opening cache matches the realized monitor DPI (" + description + ")");
        Files.writeString(EVIDENCE.resolve("native-dpi-cache.txt"), description + System.lineSeparator(), StandardCharsets.UTF_8);
    }

    private static void assertClean(JFrame owner, JDialog dialog, List<javax.swing.Timer> timers) throws Exception {
        check(edt(() -> !MarloModal.isShowing(owner) && !MarloModal.isAnimating(owner) && MarloModal.activeDialog(owner) == null
                        && MarloModal.progress(owner) == 0 && !dialog.isDisplayable() && timers.stream().noneMatch(javax.swing.Timer::isRunning)),
                "Closing releases the modal session, native window and animation timer");
    }

    private static void assertCardInsideAndCentered(JDialog dialog, String label) throws Exception {
        check(edt(() -> {
            Component card = named(dialog, "marlo-modal-card");
            Rectangle r = SwingUtilities.convertRectangle(card.getParent(), card.getBounds(), dialog.getContentPane());
            Dimension available = dialog.getContentPane().getSize();
            return r.x >= 0 && r.y >= 0 && r.width > 100 && r.height > 100 && r.x + r.width <= available.width
                    && r.y + r.height <= available.height && Math.abs(r.getCenterX() - available.width / 2d) <= 3
                    && Math.abs(r.getCenterY() - available.height / 2d) <= 3 && r.width <= 520;
        }), label);
    }

    private static boolean nativeFonts(Component component) {
        if ((component instanceof JLabel || component instanceof AbstractButton || component instanceof JTextComponent)
                && component.getFont() != null && !component.getFont().getFamily().equals(Theme.font(14, Font.PLAIN).getFamily())) return false;
        if (component instanceof Container c) for (Component child : c.getComponents()) if (!nativeFonts(child)) return false;
        return true;
    }

    private static List<javax.swing.Timer> modalTimers(JDialog dialog) throws Exception {
        List<javax.swing.Timer> timers = new ArrayList<>(); Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        collectTimers(dialog, timers, seen, 0);
        if (dialog.getOwner() instanceof JFrame owner)
            collectTimers(owner.getRootPane().getClientProperty(MarloModal.class.getName() + ".state"), timers, seen, 0);
        for (Field f : MarloModal.class.getDeclaredFields()) if (Modifier.isStatic(f.getModifiers())) { f.setAccessible(true); collectTimers(f.get(null), timers, seen, 0); }
        return timers;
    }

    private static void collectTimers(Object object, List<javax.swing.Timer> timers, Set<Object> seen, int depth) throws Exception {
        if (object == null || depth > 5 || !seen.add(object)) return;
        if (object instanceof javax.swing.Timer timer) { timers.add(timer); return; }
        if (object instanceof Map<?, ?> map) { for (Object value : map.values()) collectTimers(value, timers, seen, depth + 1); return; }
        if (!object.getClass().getName().startsWith(MarloModal.class.getName())) return;
        for (Field f : object.getClass().getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) { f.setAccessible(true); collectTimers(f.get(object), timers, seen, depth + 1); }
    }

    private static Fixture fixture(int width, int height) throws Exception {
        return edt(() -> {
            JFrame owner = new JFrame("ModalChecks — test-owned fixture");
            JPanel root = new JPanel(new BorderLayout(20, 20)) {
                @Override protected void paintComponent(Graphics graphics) {
                    super.paintComponent(graphics); Graphics2D g = (Graphics2D) graphics.create(); Theme.quality(g);
                    g.setColor(Theme.LINE2); for (int x = 10; x < getWidth(); x += 27) for (int y = 10; y < getHeight(); y += 27) g.fillOval(x, y, 3, 3); g.dispose();
                }
            };
            root.setBackground(Theme.BG); root.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
            root.add(Theme.label("Không gian bài thi — cửa sổ kiểm thử riêng", 18, Theme.INK, true), BorderLayout.NORTH);
            JTextField input = Theme.field("Giữ nguyên nội dung và vị trí nhập"); root.add(input, BorderLayout.SOUTH);
            owner.setContentPane(root); owner.setSize(width, height); own(owner); return new Fixture(owner, input);
        });
    }

    private static void own(JFrame owner) {
        OWNERS.add(owner); owner.setLocation(100, 55);
        owner.setAlwaysOnTop(true); owner.setVisible(true); owner.toFront();
    }

    private static Invocation information(JFrame owner, String title, String subtitle, String message) {
        return launch(() -> { MarloModal.information(owner, title, subtitle, message); return null; });
    }

    private static Invocation launch(Callable<?> action) {
        Invocation invocation = new Invocation(); INVOCATIONS.add(invocation);
        SwingUtilities.invokeLater(() -> {
            try { invocation.value.set(action.call()); } catch (Throwable failure) { invocation.failure.set(failure); }
            finally { invocation.returnedAt = System.nanoTime(); invocation.returned.incrementAndGet(); }
        });
        return invocation;
    }

    private static JDialog shown(JFrame owner) throws Exception {
        waitFor("modal becomes visible", 4000, () -> edt(() -> MarloModal.isShowing(owner) && MarloModal.activeDialog(owner) != null
                && MarloModal.activeDialog(owner).isShowing()));
        return edt(() -> { JDialog d = MarloModal.activeDialog(owner); d.setAlwaysOnTop(true); d.toFront(); return d; });
    }

    private static void settled(JFrame owner) throws Exception {
        waitFor("opening settles", MarloModal.OPEN_DURATION_MILLIS + 2000L, () -> edt(() -> MarloModal.isShowing(owner)
                && !MarloModal.isAnimating(owner) && MarloModal.progress(owner) > .999));
    }

    private static void waitReturned(Invocation call) throws Exception {
        waitFor("modal caller returns", 4000, () -> call.returned.get() > 0); call.checkFailure();
    }

    private static void dismiss(JDialog dialog, Dismissal dismissal) throws Exception {
        switch (dismissal) {
            case PRIMARY -> clickNamed(dialog, "marlo-modal-primary");
            case CANCEL -> clickNamed(dialog, "marlo-modal-cancel");
            case CLOSE -> clickNamed(dialog, "marlo-modal-close");
            case ESCAPE -> {
                KeyStroke escape = KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0);
                Object binding = dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(escape);
                Action action = binding == null ? null : dialog.getRootPane().getActionMap().get(binding);
                if (action == null) throw new AssertionError("Escape is not registered on the modal root pane");
                action.actionPerformed(new java.awt.event.ActionEvent(dialog, 0, "test-escape"));
            }
            case OUTSIDE -> {
                Component backdrop = named(dialog, "marlo-modal-backdrop");
                backdrop.dispatchEvent(new MouseEvent(backdrop, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0, 3, 3, 1, false, MouseEvent.BUTTON1));
                backdrop.dispatchEvent(new MouseEvent(backdrop, MouseEvent.MOUSE_RELEASED, System.currentTimeMillis(), 0, 3, 3, 1, false, MouseEvent.BUTTON1));
                backdrop.dispatchEvent(new MouseEvent(backdrop, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 3, 3, 1, false, MouseEvent.BUTTON1));
            }
            case WINDOW -> dialog.dispatchEvent(new WindowEvent(dialog, WindowEvent.WINDOW_CLOSING));
        }
    }

    private static void focus(Component component) throws Exception {
        Point point = edt(() -> { Window w = SwingUtilities.getWindowAncestor(component); w.toFront(); component.requestFocusInWindow(); Point p = component.getLocationOnScreen(); p.translate(Math.max(2, component.getWidth() / 2), Math.max(2, component.getHeight() / 2)); return p; });
        if (!(component instanceof AbstractButton)) {
            robot.mouseMove(point.x, point.y); robot.mousePress(InputEvent.BUTTON1_DOWN_MASK); robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK);
        }
        waitFor("test control receives native focus", 2000, () -> edt(component::isFocusOwner));
    }
    private static void key(int code) { robot.keyPress(code); robot.keyRelease(code); robot.waitForIdle(); }
    private static Component nativeFocusAfterTraversal(JDialog dialog, String step) throws Exception {
        // Robot.waitForIdle drains the AWT queue, not the later Windows peer focus acknowledgement.
        // A transient null between FOCUS_LOST and FOCUS_GAINED is normal. Do not refocus/retry Tab:
        // the first non-null owner must still belong to this modal, or the assertion fails.
        try {
            waitFor("native focus acknowledgement after " + step, 1000,
                    () -> edt(() -> KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner() != null));
            return edt(() -> KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner());
        } catch (AssertionError failure) {
            String diagnostic = edt(() -> {
                KeyboardFocusManager manager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
                Component focus = manager.getFocusOwner(); Window focused = manager.getFocusedWindow();
                return step + ": focus=" + (focus == null ? "null" : focus.getClass().getName() + "#" + focus.getName())
                        + ", focusedTestModal=" + (focused == dialog) + ", modalShowing=" + dialog.isShowing();
            });
            Files.writeString(EVIDENCE.resolve("focus-failure.txt"), diagnostic, StandardCharsets.UTF_8);
            throw new AssertionError(diagnostic, failure);
        }
    }
    private static boolean withinDialog(Component component, JDialog dialog) { return component != null && SwingUtilities.getWindowAncestor(component) == dialog; }
    private static void clickNamed(JDialog dialog, String name) { Component c = named(dialog, name); if (!(c instanceof AbstractButton b)) throw new AssertionError("Missing button: " + name); b.doClick(0); }
    private static Component namedEdt(JDialog dialog, String name) throws Exception { return edt(() -> named(dialog, name)); }
    private static Component named(Component component, String name) { Component result = findByName(component, name); if (result == null) throw new AssertionError("Missing component: " + name); return result; }
    private static Component findByName(Component component, String name) { if (name.equals(component.getName())) return component; if (component instanceof Container c) for (Component child : c.getComponents()) { Component found = findByName(child, name); if (found != null) return found; } return null; }
    private static <T extends Component> T findType(Component component, Class<T> type) { if (type.isInstance(component)) return type.cast(component); if (component instanceof Container c) for (Component child : c.getComponents()) { T found = findType(child, type); if (found != null) return found; } return null; }
    private static String allText(Component component) { StringBuilder text = new StringBuilder(); if (component instanceof JLabel l) text.append(l.getText()); if (component instanceof AbstractButton b) text.append(b.getText()); if (component instanceof JTextComponent t) text.append(t.getText()); if (component instanceof Container c) for (Component child : c.getComponents()) text.append('\n').append(allText(child)); return text.toString(); }
    private static boolean screen(ClientWindow window, String name) throws Exception { return edt(() -> field(window, "screen", Object.class).toString().equals(name)); }
    private static void clickField(Object window, String name) throws Exception { edt(() -> { field(window, name, JButton.class).doClick(0); return null; }); }
    private static <T> T field(Object object, String name, Class<T> type) throws Exception { Field f = object.getClass().getDeclaredField(name); f.setAccessible(true); return type.cast(f.get(object)); }
    private static void invoke(Object object, String name) throws Exception { Method m = object.getClass().getDeclaredMethod(name); m.setAccessible(true); m.invoke(object); }
    private static BufferedImage captureNative(Component component) throws Exception { return captureNative(edt(() -> new Rectangle(component.getLocationOnScreen(), component.getSize()))); }
    /** Keep transient hover styling outside the owner-wide modal restoration comparison. */
    private static void movePointerToNeutralOwner(JFrame owner) throws Exception {
        Point point = edt(() -> owner.getRootPane().getLocationOnScreen());
        robot.mouseMove(point.x + 4, point.y + 4); // Empty root-pane inset, away from controls.
        robot.waitForIdle();
        Thread.sleep(60);
    }
    private static BufferedImage captureNative(Rectangle bounds) {
        Toolkit.getDefaultToolkit().sync();
        Image largest = robot.createMultiResolutionScreenCapture(bounds).getResolutionVariants().stream()
                .max(java.util.Comparator.comparingLong(image -> (long) image.getWidth(null) * image.getHeight(null))).orElseThrow();
        if (largest instanceof BufferedImage image) return image;
        BufferedImage image = new BufferedImage(largest.getWidth(null), largest.getHeight(null), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics(); g.drawImage(largest, 0, 0, null); g.dispose(); return image;
    }
    private static int changedPixels(BufferedImage a, BufferedImage b) { int count = 0; for (int y = 0; y < Math.min(a.getHeight(), b.getHeight()); y += 3) for (int x = 0; x < Math.min(a.getWidth(), b.getWidth()); x += 3) { int p = a.getRGB(x, y), q = b.getRGB(x, y); if (Math.abs((p & 255) - (q & 255)) + Math.abs(((p >>> 8) & 255) - ((q >>> 8) & 255)) + Math.abs(((p >>> 16) & 255) - ((q >>> 16) & 255)) > 24) count++; } return count; }
    private static void sampleAt(long started, long millis) throws InterruptedException { long remaining = started + millis * 1_000_000 - System.nanoTime(); if (remaining > 0) Thread.sleep(Math.max(1, remaining / 1_000_000)); }
    private static long elapsed(long started) { return (System.nanoTime() - started) / 1_000_000; }
    private static <T> T edt(Callable<T> action) throws Exception { if (SwingUtilities.isEventDispatchThread()) return action.call(); AtomicReference<T> result = new AtomicReference<>(); AtomicReference<Throwable> failure = new AtomicReference<>(); SwingUtilities.invokeAndWait(() -> { try { result.set(action.call()); } catch (Throwable error) { failure.set(error); } }); if (failure.get() instanceof Exception e) throw e; if (failure.get() instanceof Error e) throw e; return result.get(); }
    private static void waitFor(String label, long millis, Callable<Boolean> condition) throws Exception { long end = System.nanoTime() + millis * 1_000_000; while (System.nanoTime() < end) { if (condition.call()) return; for (Invocation invocation : INVOCATIONS) invocation.checkFailure(); Thread.sleep(12); } throw new AssertionError("Timed out: " + label); }
    private static void check(boolean condition, String label) { if (!condition) throw new AssertionError(label); System.out.println("PASS MODAL " + (++passed) + ": " + label); }
    private enum Dismissal { PRIMARY, CANCEL, ESCAPE, CLOSE, OUTSIDE, WINDOW }
    private record Fixture(JFrame owner, JTextField input) {}
    @FunctionalInterface private interface CheckedAction { void run() throws Exception; }
    private static final class Invocation {
        final AtomicInteger returned = new AtomicInteger(); final AtomicReference<Object> value = new AtomicReference<>(); final AtomicReference<Throwable> failure = new AtomicReference<>(); volatile long returnedAt;
        void checkFailure() throws Exception { if (failure.get() instanceof Exception e) throw e; if (failure.get() instanceof Error e) throw e; }
    }
}
