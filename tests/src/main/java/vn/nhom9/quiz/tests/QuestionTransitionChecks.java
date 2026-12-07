package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.client.ClientWindow;
import vn.nhom9.quiz.common.Models.ExamResult;
import vn.nhom9.quiz.common.Models.Question;
import vn.nhom9.quiz.common.Models.QuestionEvent;
import vn.nhom9.quiz.server.ExamServer;
import vn.nhom9.quiz.server.QuestionBankStore;
import vn.nhom9.quiz.ui.MotionPanel;
import vn.nhom9.quiz.ui.MotionTitle;
import vn.nhom9.quiz.ui.NavRail;
import vn.nhom9.quiz.ui.QuestionTransition;
import vn.nhom9.quiz.ui.RoundedPanel;
import vn.nhom9.quiz.ui.Theme;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.MultiResolutionImage;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Native test-owned windows and a real ephemeral TCP DEMO server; no SQL persistence claim. */
public final class QuestionTransitionChecks {
    private static final Path EVIDENCE = Path.of(".build", "question-transition-evidence");
    private static final List<JFrame> OWNERS = new ArrayList<>();
    private static Robot robot;
    private static int passed;

    private QuestionTransitionChecks() { }

    public static void main(String[] args) throws Exception {
        boolean engine = args.length == 0 || List.of(args).contains("--engine");
        boolean tcp = args.length == 0 || List.of(args).contains("--tcp");
        boolean stale = args.length == 0 || List.of(args).contains("--stale");
        boolean layout = args.length == 0 || List.of(args).contains("--layout");
        if (!engine && !tcp && !stale && !layout) throw new IllegalArgumentException("Use --engine, --tcp, --stale, --layout or no flags for all");
        if (GraphicsEnvironment.isHeadless()) throw new IllegalStateException("QuestionTransitionChecks requires a native desktop");
        if (engine || tcp || layout) { Files.createDirectories(EVIDENCE); robot = new Robot(); robot.setAutoDelay(10); }
        edt(() -> { Theme.install(); Theme.setDark(false); Theme.reducedMotion = true; return null; });
        try {
            if (engine) engineLifecycle();
            if (layout) layoutStress();
            if (tcp) actualTcpExam();
            if (stale) staleActions();
            check(edt(() -> OWNERS.stream().noneMatch(Window::isDisplayable)), "Every test-owned native window is disposed");
            String scope = tcp ? "native Swing + real TCP DEMO, 10 questions/30 seconds; SQL persistence not covered"
                    : engine || layout ? "native animation/layout fixture; no TCP or SQL persistence"
                    : "unshown Swing stale-action simulation; no native window, TCP or SQL persistence";
            System.out.println("QUESTION TRANSITION CHECKS PASSED: " + passed
                    + " (" + scope + ")" + (engine || tcp || layout ? "; evidence=" + EVIDENCE.toAbsolutePath() : ""));
        } finally {
            edt(() -> { for (JFrame owner : OWNERS) owner.dispose(); Theme.reducedMotion = false; Theme.setDark(false); return null; });
        }
    }

    /** Deterministic content changes expose geometry drift without waiting for a server deadline. */
    private static void layoutStress() throws Exception {
        ClientWindow window = edt(() -> {
            ClientWindow frame = new ClientWindow();
            frame.setTitle("QuestionTransitionChecks — test-owned layout fixture");
            frame.setSize(1240, 850); frame.setLocation(28, 28); frame.setAlwaysOnTop(true);
            frame.preview("exam"); OWNERS.add(frame); frame.setVisible(true); return frame;
        });
        try {
            Thread.sleep(180);
            edt(() -> { window.finishAnimations(); return null; });
            Thread.sleep(120);
            Shell shell = edt(() -> shell(window));
            ImageIO.write(captureNative(window), "png", EVIDENCE.resolve("layout-before-native.png").toFile());
            int number = 0;
            for (QuestionBankStore.Entry entry : new QuestionBankStore().list()) {
                QuestionEvent question = new QuestionEvent("PREVIEW", ++number % 10 + 1, 10,
                        new Question(entry.id(), entry.text(), entry.options()), System.currentTimeMillis() + 30_000, 30);
                edt(() -> {
                    var show = ClientWindow.class.getDeclaredMethod("showQuestion", QuestionEvent.class);
                    show.setAccessible(true); show.invoke(window, question); return null;
                });
                Thread.sleep(90);
                try { assertStableShell(window, shell, "Seed question " + entry.id()); }
                catch (AssertionError error) {
                    ImageIO.write(captureNative(window), "png", EVIDENCE.resolve("layout-failure-native.png").toFile());
                    throw error;
                }
            }
            for (Dimension size : List.of(new Dimension(1240,850),new Dimension(1040,720)))
                longQuestionLayout(window,size);
            narrowQuestionLayout(window);
        } finally { edt(() -> { window.setAlwaysOnTop(false); window.dispose(); return null; }); }
    }

    private static void longQuestionLayout(ClientWindow window, Dimension size) throws Exception {
        String longText = "Câu hỏi dài cần đọc đầy đủ với chữ tiếng Việt. ".repeat(50).substring(0,2000);
        String longOption = "Phương án dài phải hiển thị đủ nội dung tiếng Việt. ".repeat(12).substring(0,500);
        QuestionBankStore.Entry accepted = new QuestionBankStore.Entry(6001,"Kiểm tra",longText,
                List.of(longOption,longOption,longOption,longOption),"A",true);
        QuestionEvent shortQuestion = new QuestionEvent("PREVIEW",1,10,
                new Question(6000,"Câu hỏi ngắn.",List.of("Một","Hai","Ba","Bốn")),System.currentTimeMillis()+30_000,30);
        QuestionEvent longQuestion = new QuestionEvent("PREVIEW",2,10,
                new Question(accepted.id(),accepted.text(),accepted.options()),System.currentTimeMillis()+30_000,30);
        edt(() -> { Theme.reducedMotion=true;window.setSize(size);showQuestion(window,shortQuestion);return null; });
        Thread.sleep(180);
        Shell shell = edt(() -> shell(window));
        assertExamActionsVisible(window,"Short question at "+size.width+"x"+size.height);
        String chrome=edt(() -> {
            JComponent dial=field(window,"clock",JComponent.class);
            JComponent dots=field(window,"examDots",JComponent.class);
            return dial.getVisibleRect().equals(new Rectangle(dial.getSize()))
                    &&dots.getVisibleRect().equals(new Rectangle(dots.getSize()))?"":
                    "clock="+dial.getBounds()+"/visible="+dial.getVisibleRect()+", dots="+dots.getBounds()+"/visible="+dots.getVisibleRect();
        });
        if(!chrome.isEmpty())ImageIO.write(captureNative(window),"png",EVIDENCE.resolve("layout-chrome-failure-native.png").toFile());
        check(chrome.isEmpty(),"Clock and progress are fully visible beside the question at "+size.width+"x"+size.height+" "+chrome);
        edt(() -> { showQuestion(window,longQuestion);return null; });
        Thread.sleep(180);
        assertStableShell(window,shell,"Maximum-length question at "+size.width+"x"+size.height);
        JScrollPane scroll = edt(() -> field(window,"examQuestionScroll",JScrollPane.class));
        check(edt(() -> scroll.getVerticalScrollBar().isVisible()
                        && scroll.getViewport().getViewSize().height>scroll.getViewport().getExtentSize().height),
                "Maximum-length wording and answers scroll inside the question column at "+size.width+"x"+size.height);
        check(edt(() -> {
            JLabel wording = findLabel(scroll,"<html>"+Theme.html(longText)+"</html>");
            if(wording==null||wording.getHeight()<wording.getPreferredSize().height)return false;
            for(JButton option:field(window,"options",JButton[].class)) {
                javax.swing.text.View view=(javax.swing.text.View)option.getClientProperty(javax.swing.plaf.basic.BasicHTML.propertyKey);
                Insets insets=option.getInsets();view.setSize(option.getWidth()-insets.left-insets.right,0);
                if(option.getHeight()<Math.ceil(view.getPreferredSpan(javax.swing.text.View.Y_AXIS))+insets.top+insets.bottom)return false;
            }
            return true;
        }),"Accepted 2000-character wording and four 500-character answers have their complete wrapped height");
        edt(() -> { scroll.getViewport().setViewPosition(new Point(0,Integer.MAX_VALUE));return null; });
        Thread.sleep(80);
        assertExamActionsVisible(window,"Long question scrolled to the bottom");
        assertStableShell(window,shell,"Scrolling only the long question");
        if(size.width==1040) {
            JScrollPane outer=edt(() -> ancestor(field(window,"content",MotionPanel.class),JScrollPane.class));
            edt(() -> {outer.getVerticalScrollBar().setValue(outer.getVerticalScrollBar().getMaximum());return null;});
            Thread.sleep(80);
            ImageIO.write(captureNative(window),"png",EVIDENCE.resolve("layout-long-bottom-native.png").toFile());
            edt(() -> {outer.getViewport().setViewPosition(new Point());return null;});Thread.sleep(80);
        }
        edt(() -> {showQuestion(window,shortQuestion);return null;});Thread.sleep(180);
        assertStableShell(window,shell,"Long-to-short question");
        check(edt(() -> field(window,"examQuestionScroll",JScrollPane.class).getViewport().getViewPosition().equals(new Point())),
                "A replacement starts its own wording/options scroll at the top");
        assertExamActionsVisible(window,"Short replacement after scrolling a long card");
        if(size.width==1040)ImageIO.write(captureNative(window),"png",EVIDENCE.resolve("layout-short-native.png").toFile());
        edt(() -> {Theme.reducedMotion=false;showQuestion(window,longQuestion);return null;});
        assertStableShell(window,shell,"Animated maximum-length replacement at start");
        Thread.sleep(90);assertStableShell(window,shell,"Animated maximum-length replacement during layout");
        Thread.sleep(140);assertStableShell(window,shell,"Animated maximum-length replacement at rest");
        edt(() -> {Theme.reducedMotion=true;return null;});
    }

    private static void narrowQuestionLayout(ClientWindow window) throws Exception {
        edt(() -> {Theme.reducedMotion=true;window.setSize(760,500);return null;});
        Thread.sleep(200);
        JScrollPane outer=edt(() -> ancestor(field(window,"content",MotionPanel.class),JScrollPane.class));
        check(edt(() -> outer.getVerticalScrollBar().isVisible()
                        &&outer.getViewport().getViewSize().height>outer.getViewport().getExtentSize().height),
                "A narrow stacked exam exposes vertical scrolling instead of clipping the progress card");
        for(String name:List.of("primary","clock","examDots")) {
            edt(() -> {
                JComponent target=field(window,name,JComponent.class);
                Rectangle area=SwingUtilities.convertRectangle(target.getParent(),target.getBounds(),outer.getViewport().getView());
                ((JComponent)outer.getViewport().getView()).scrollRectToVisible(area);
                return null;
            });
            Thread.sleep(80);
            check(edt(() -> {
                JComponent target=field(window,name,JComponent.class);
                return target.getVisibleRect().equals(new Rectangle(target.getSize()));
            }),"Narrow exam can bring "+name+" fully into view");
        }
        ImageIO.write(captureNative(window),"png",EVIDENCE.resolve("layout-narrow-progress-native.png").toFile());
        Object page=edt(() -> field(window,"examPage",JPanel.class));
        JComponent dial=edt(() -> field(window,"clock",JComponent.class));
        Point position=edt(() -> outer.getViewport().getViewPosition());
        QuestionEvent previous=current(window);
        edt(() -> {showQuestion(window,new QuestionEvent(previous.attemptId(),previous.number()+1,10,
                new Question(7001,"Câu tiếp theo.",List.of("Một","Hai","Ba","Bốn")),System.currentTimeMillis()+30_000,30));return null;});
        Thread.sleep(180);
        check(edt(() -> field(window,"examPage",JPanel.class)==page&&field(window,"clock",JComponent.class)==dial
                        &&outer.getViewport().getViewPosition().equals(position)),
                "Narrow question replacement retains the page, clock and chosen outer scroll position");
    }

    private static void showQuestion(ClientWindow window, QuestionEvent question) throws Exception {
        var show=ClientWindow.class.getDeclaredMethod("showQuestion",QuestionEvent.class);show.setAccessible(true);show.invoke(window,question);
    }

    private static void assertExamActionsVisible(ClientWindow window,String label) throws Exception {
        check(edt(() -> {
            Rectangle root=new Rectangle(window.getContentPane().getSize());
            for(String name:List.of("primary","skip","status")) {
                JComponent component=field(window,name,JComponent.class);
                if(!component.isShowing()||!root.contains(bounds(window,component))
                        ||!component.getVisibleRect().equals(new Rectangle(component.getSize())))return false;
            }
            return true;
        }),label+" keeps confirmation, skip and status fully visible outside the scrolling content");
    }

    /** Dispatch saved listeners directly, as an ActionEvent already queued before replacement would do. */
    private static void staleActions() throws Exception {
        ClientWindow window = edt(() -> {
            ClientWindow frame = new ClientWindow(); OWNERS.add(frame); frame.preview("exam"); return frame;
        });
        AtomicReference<Timer> timerRef = new AtomicReference<>();
        try {
            edt(() -> {
                check(!window.isVisible() && !window.isDisplayable(),
                        "The stale-action fixture never creates or focuses a native window");
                QuestionEvent previous = field(window, "currentQuestion", QuestionEvent.class);
                JButton oldOption = field(window, "options", JButton[].class)[0];
                JButton oldSkip = field(window, "skip", JButton.class);
                JButton oldConfirm = field(window, "primary", JButton.class);
                ActionListener[] optionActions = oldOption.getActionListeners();
                ActionListener[] skipActions = oldSkip.getActionListeners();
                ActionListener[] confirmActions = oldConfirm.getActionListeners();
                Object page = field(window, "examPage", JPanel.class);
                QuestionEvent next = new QuestionEvent(previous.attemptId(), 4, 10,
                        new Question(4004, "Câu hỏi tiếp theo phải giữ nguyên trạng thái.", List.of("Một", "Hai", "Ba", "Bốn")),
                        System.currentTimeMillis() + 30_000, 30);
                var show = ClientWindow.class.getDeclaredMethod("showQuestion", QuestionEvent.class); show.setAccessible(true); show.invoke(window, next);
                set(window, "preview", false);
                var tick = ClientWindow.class.getDeclaredMethod("tick"); tick.setAccessible(true); tick.invoke(window);
                Timer countdown = field(window, "questionTimer", Timer.class); timerRef.set(countdown);
                String status = field(window, "status", JLabel.class).getText();
                check(optionActions.length > 0 && skipActions.length > 0 && confirmActions.length > 0
                                && field(window, "examPage", JPanel.class) == page && countdown.isRunning(),
                        "The next question reuses the exam page with live actions and countdown before stale events arrive");

                dispatch(oldOption, optionActions); assertUnchangedAfterStale(window, next, status, "option");
                dispatch(oldSkip, skipActions); assertUnchangedAfterStale(window, next, status, "skip");
                dispatch(oldConfirm, confirmActions); assertUnchangedAfterStale(window, next, status, "confirm");

                // The current card must also ignore a queued selection once its local display clock expires.
                set(window, "initialRemainingMillis", 0L);
                JButton currentOption = field(window, "options", JButton[].class)[1];
                dispatch(currentOption, currentOption.getActionListeners());
                assertUnchangedAfterStale(window, next, status, "expired current option");
                return null;
            });
        } finally { edt(() -> { window.dispose(); return null; }); }
        check(edt(() -> !window.isDisplayable() && !window.isVisible()
                        && field(window, "questionTimer", Timer.class) == null && !timerRef.get().isRunning()),
                "The unshown stale-action fixture stops its countdown and disposes without a native window");
    }

    private static void dispatch(JButton source, ActionListener[] actions) {
        ActionEvent queued = new ActionEvent(source, ActionEvent.ACTION_PERFORMED, source.getActionCommand());
        for (ActionListener action : actions) action.actionPerformed(queued);
    }

    private static void assertUnchangedAfterStale(ClientWindow window, QuestionEvent next, String status, String action) throws Exception {
        JButton[] options = field(window, "options", JButton[].class);
        boolean clearOptions = true;
        for (JButton option : options) clearOptions &= "Chưa chọn".equals(option.getAccessibleContext().getAccessibleDescription());
        check(field(window, "currentQuestion", QuestionEvent.class) == next
                        && field(window, "screen", Object.class).toString().equals("EXAM")
                        && field(window, "selectedOption", String.class).isEmpty()
                        && field(window, "submitQuestion", Integer.class) == -1
                        && !field(window, "skipped", BitSet.class).get(next.number())
                        && !field(window, "answered", BitSet.class).get(next.number())
                        && field(window, "status", JLabel.class).getText().equals(status)
                        && !field(window, "primary", JButton.class).isEnabled()
                        && field(window, "skip", JButton.class).isEnabled() && clearOptions,
                "Queued " + action + " action cannot mutate, mark or submit the replacement question");
    }

    private static void engineLifecycle() throws Exception {
        RepaintManager previous = edt(() -> RepaintManager.currentManager((Component)null));
        PaintManager manager = new PaintManager();
        AtomicReference<QuestionTransition> transitionRef = new AtomicReference<>();
        JFrame owner = edt(() -> {
            Theme.reducedMotion = false; RepaintManager.setCurrentManager(manager); manager.setDoubleBufferingEnabled(true);
            JFrame frame = new JFrame("QuestionTransitionChecks — test-owned engine fixture");
            QuestionTransition transition = new QuestionTransition(); transitionRef.set(transition);
            transition.replace(new PaintProbe("FIRST"), false); frame.setContentPane(transition);
            frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            frame.setSize(600, 220); frame.setLocation(28, 28); frame.setAlwaysOnTop(true);
            OWNERS.add(frame); frame.setVisible(true); return frame;
        });
        QuestionTransition transition = transitionRef.get();
        try {
            check(QuestionTransition.DURATION_MILLIS > 0 && QuestionTransition.DURATION_MILLIS <= 180
                            && QuestionTransition.DISTANCE > 0 && QuestionTransition.DISTANCE <= 6,
                    "Question motion is capped at six logical pixels and a brief 160 ms timeline");
            edt(() -> {
                transition.replace(new PaintProbe("SECOND"), true);
                check(transition.isAnimating() && transition.offsetY() > 0 && transition.offsetY() <= 6,
                        "A visible replacement starts with a small card-only vertical offset");
                return null;
            });
            waitFor("brief question-card completion", 900, () -> edt(() -> !transition.isAnimating()));
            check(edt(() -> transition.offsetY() == 0 && !field(transition, "timer", Timer.class).isRunning()),
                    "The natural timeline rests exactly at zero and releases its timer");

            for (double scale : new double[]{1, 1.25, 1.5, 2}) {
                edt(() -> {
                    PaintProbe probe = new PaintProbe("Nguyễn Văn Đặng — Câu hỏi 0123");
                    transition.replace(probe, false); transition.doLayout();
                    BufferedImage still = paint(transition, scale);
                    AffineTransform resting = new AffineTransform(probe.transform);
                    transition.replace(probe, true); field(transition, "timer", Timer.class).stop();
                    set(transition, "startedNanos", System.nanoTime() - 32_000_000L);
                    BufferedImage moving = paint(transition, scale);
                    AffineTransform animated = new AffineTransform(probe.transform);
                    double dx = animated.getTranslateX() - resting.getTranslateX();
                    double dy = animated.getTranslateY() - resting.getTranslateY();
                    check(Math.abs(animated.getScaleX() - resting.getScaleX()) < .000001
                                    && Math.abs(animated.getScaleY() - resting.getScaleY()) < .000001
                                    && animated.getShearX() == resting.getShearX() && animated.getShearY() == resting.getShearY()
                                    && dx == 0 && dy >= 0 && dy <= 6 * scale && Math.abs(dy - Math.rint(dy)) < .000001,
                            "Card painting at " + Math.round(scale * 100) + "% DPI retains native font scale and snaps only its small Y delta");
                    check(probe.alpha == 1 && !probe.nestedBuffering && manager.isDoubleBufferingEnabled(),
                            "Card painting at " + Math.round(scale * 100) + "% keeps full opacity and restores nested-buffer protection");
                    double match = shiftedMatch(still, moving, (int)Math.rint(dy), scale);
                    check(match >= .995,
                            "Vietnamese glyph pixels at " + Math.round(scale * 100) + "% match the resting card during motion (" + match + ")");
                    if (scale == 1.25 || scale == 1.5) {
                        ImageIO.write(still, "png", EVIDENCE.resolve("card-glyphs-" + Math.round(scale * 100) + "-rest.png").toFile());
                        ImageIO.write(moving, "png", EVIDENCE.resolve("card-glyphs-" + Math.round(scale * 100) + "-moving.png").toFile());
                    }
                    transition.finish(); return null;
                });
            }
            edt(() -> {
                transition.replace(new PaintProbe("RAPID_STALE"), true);
                PaintProbe newest = new PaintProbe("RAPID_LATEST"); transition.replace(newest, true);
                check(transition.getComponentCount() == 1 && transition.getComponent(0) == newest && transition.isAnimating(),
                        "Rapid replacement removes stale content and keeps only the newest live card");
                Theme.reducedMotion = true; transition.replace(new PaintProbe("REDUCED"), true);
                check(!transition.isAnimating() && transition.offsetY() == 0 && !field(transition, "timer", Timer.class).isRunning(),
                        "Reduced motion replaces a card directly in its complete resting state");
                Theme.reducedMotion = false; transition.replace(new PaintProbe("TOGGLE_REDUCED"), true);
                Theme.reducedMotion = true; return null;
            });
            waitFor("reduced-motion toggle during transition", 600, () -> edt(() -> !transition.isAnimating()
                    && !field(transition, "timer", Timer.class).isRunning()));
            check(edt(() -> transition.offsetY() == 0), "Toggling reduced motion during a transition settles at the exact final position");
            edt(() -> {
                Theme.reducedMotion = false; transition.replace(new PaintProbe("DISPOSE"), true);
                check(transition.isAnimating(), "The disposal regression starts with a running card timeline");
                owner.dispose(); return null;
            });
            check(edt(() -> !transition.isAnimating() && transition.offsetY() == 0
                            && !field(transition, "timer", Timer.class).isRunning()),
                    "Removing the native peer during a card transition releases its timer and offset");
            edt(() -> {
                transition.replace(new PaintProbe("HIDDEN"), true);
                check(!transition.isAnimating() && !field(transition, "timer", Timer.class).isRunning(),
                        "Replacing content in a hidden or disposed card creates no orphan timeline");
                return null;
            });
        } finally {
            edt(() -> { owner.setAlwaysOnTop(false); owner.dispose(); RepaintManager.setCurrentManager(previous);
                Theme.reducedMotion = true; return null; });
        }
    }

    private static BufferedImage paint(JComponent component, double scale) {
        BufferedImage image = new BufferedImage((int)Math.ceil(component.getWidth() * scale),
                (int)Math.ceil(component.getHeight() * scale), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics(); graphics.setColor(Theme.CARD);
        graphics.fillRect(0, 0, image.getWidth(), image.getHeight()); graphics.scale(scale, scale);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        graphics.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        try { component.paint(graphics); } finally { graphics.dispose(); } return image;
    }

    private static double shiftedMatch(BufferedImage still, BufferedImage moving, int dy, double scale) {
        int matching = 0, total = 0;
        // This fully contains the fixture's one Vietnamese text line, clear of its card edges.
        for (int y = (int)(20 * scale); y < Math.min(still.getHeight() - dy, 70 * scale); y++)
            for (int x = (int)(18 * scale); x < Math.min(still.getWidth(), 560 * scale); x++) {
                int a = still.getRGB(x, y), b = moving.getRGB(x, y + dy);
                if (a != Theme.CARD.getRGB() || b != Theme.CARD.getRGB()) { total++; if (a == b) matching++; }
            }
        return total == 0 ? 0 : matching / (double)total;
    }

    private static final class PaintManager extends RepaintManager { }
    private static final class PaintProbe extends JPanel {
        private final String text;
        private AffineTransform transform;
        private float alpha;
        private boolean nestedBuffering;
        PaintProbe(String text) { this.text = text; setOpaque(true); setBackground(Theme.CARD); }
        @Override protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics); Graphics2D copy = (Graphics2D)graphics.create();
            transform = new AffineTransform(copy.getTransform());
            alpha = copy.getComposite() instanceof AlphaComposite composite ? composite.getAlpha() : 1;
            nestedBuffering = RepaintManager.currentManager(this).isDoubleBufferingEnabled();
            copy.setColor(Theme.INK); copy.setFont(Theme.font(21, Font.PLAIN)); copy.drawString(text, 22, 48); copy.dispose();
        }
    }

    private static void actualTcpExam() throws Exception {
        ClientWindow window = edt(() -> {
            ClientWindow frame = new ClientWindow();
            frame.setTitle("QuestionTransitionChecks — test-owned DEMO Client");
            frame.setSize(1240, 850); frame.setLocation(28, 28); frame.setAlwaysOnTop(true);
            OWNERS.add(frame); frame.setVisible(true); frame.finishAnimations(); return frame;
        });
        try (ExamServer server = new ExamServer(0, true, 30, ignored -> { })) {
            server.start();
            edt(() -> {
                field(window, "hostField", JTextField.class).setText("localhost");
                field(window, "portField", JTextField.class).setText(Integer.toString(server.port()));
                field(window, "primary", JButton.class).doClick(0); return null;
            });
            waitFor("DEMO database", 5000, () -> screen(window, "DATABASE"));
            click(window, "primary"); waitFor("student details", 5000, () -> screen(window, "STUDENT"));
            edt(() -> {
                field(window, "studentId", JTextField.class).setText("QUESTION_MOTION_QA");
                field(window, "studentName", JTextField.class).setText("Thí sinh kiểm tra chuyển câu");
                field(window, "studentPhone", JTextField.class).setText("0901234567");
                field(window, "primary", JButton.class).doClick(0); return null;
            });
            waitFor("ready", 5000, () -> edt(() -> field(window, "primary", JButton.class).getText().startsWith("Bắt đầu")));
            click(window, "primary"); awaitQuestion(window, 1);
            Thread.sleep(120);
            edt(() -> { window.finishAnimations(); window.getRootPane().requestFocusInWindow();
                field(window, "reducedMotionBox", JCheckBox.class).doClick(0); return null; });
            Thread.sleep(100);
            Shell shell = edt(() -> shell(window));
            QuestionEvent first = current(window);
            check(first.total() == 10 && first.durationSeconds() == 30 && server.secondsPerQuestion() == 30,
                    "The real DEMO attempt retains the ten-question, thirty-second server contract");
            check(first.deadlineEpochMillis() > System.currentTimeMillis() && server.activeCount() == 1,
                    "A real TCP server owns the active question and its future deadline");
            check(edt(() -> !shell.title.isAnimating() && !shell.pageMotion.isAnimating() && !shell.navigation.isAnimating()),
                    "The first exam page is fully settled before testing a question advance");
            BufferedImage before = captureNative(window);
            ImageIO.write(before, "png", EVIDENCE.resolve("question-01-before-native.png").toFile());

            Timer oldCountdown = edt(() -> field(window, "questionTimer", Timer.class));
            JButton oldSkip = edt(() -> field(window, "skip", JButton.class));
            edt(() -> { oldSkip.doClick(0); oldSkip.doClick(0); return null; });
            awaitQuestion(window, 2);
            List<String> samples = new ArrayList<>();
            samples.add("captureStartMillis,captureEndMillis,offsetYAtStart,headingDifference,sidebarDifference,countdownTitleDifference");
            long started = System.nanoTime();
            int frames = 0;
            for (int i = 0; i < 12; i++) {
                long remaining = started + i * 25_000_000L - System.nanoTime();
                if (remaining > 0) Thread.sleep(remaining / 1_000_000, (int)(remaining % 1_000_000));
                assertStableShell(window, shell, "Skip → question 2, frame " + i);
                long captureStart = elapsed(started);
                double offsetAtStart = edt(shell.transition::offsetY);
                BufferedImage frame = captureNative(window);
                long captureEnd = elapsed(started);
                double headingDifference = mismatch(before, frame, shell.titleBounds, shell.rootSize);
                double sidebarDifference = mismatch(before, frame, shell.sidebarBounds, shell.rootSize);
                double timerLabelDifference = mismatch(before, frame, shell.timeTitleBounds, shell.rootSize);
                check(headingDifference < .001 && sidebarDifference < .001 && timerLabelDifference < .001,
                        "Native question-2 frame " + i + " retains complete stationary heading, sidebar and countdown label pixels");
                samples.add(captureStart + "," + captureEnd + "," + offsetAtStart + ","
                        + headingDifference + "," + sidebarDifference + "," + timerLabelDifference);
                ImageIO.write(frame, "png", EVIDENCE.resolve(String.format("question-02-native-%02d.png", i)).toFile());
                frames++;
            }
            Files.write(EVIDENCE.resolve("native-stationary-regions.csv"), samples, StandardCharsets.UTF_8);
            check(frames >= 8, "A sequence of native desktop frames covers the question-card transition");
            check(current(window).number() == 2 && current(window).attemptId().equals(first.attemptId()),
                    "A repeated skip click advances exactly once within the same real TCP attempt");
            check(edt(() -> field(window, "questionTimer", Timer.class).isRunning()
                            && (field(window, "questionTimer", Timer.class) == oldCountdown || !oldCountdown.isRunning())),
                    "Question 2 runs its current countdown and leaves no old countdown running");
            check(edt(() -> field(window, "selectedOption", String.class).isEmpty()
                            && !field(window, "primary", JButton.class).isEnabled()
                            && field(window, "skip", JButton.class).isEnabled()),
                    "A new card clears selection, disables confirm and enables skip immediately");

            edt(() -> {
                JButton[] choices = field(window, "options", JButton[].class);
                choices[1].doClick(0);
                JButton submit = field(window, "primary", JButton.class); submit.doClick(0); submit.doClick(0); return null;
            });
            awaitQuestion(window, 3); long thirdObservedNanos = System.nanoTime();
            assertStableShell(window, shell, "Submit → question 3");
            QuestionEvent third = current(window);
            check(third.attemptId().equals(first.attemptId()) && third.number() == 3,
                    "A repeated submit click sends the chosen answer once and reaches exactly question 3");
            check(edt(() -> field(window, "selectedOption", String.class).isEmpty()
                            && !field(window, "primary", JButton.class).isEnabled()),
                    "Submitted selection never leaks into the next question card");
            check(third.deadlineEpochMillis() > first.deadlineEpochMillis(),
                    "The next question uses a fresh server-issued deadline");

            // Wait for the server's real 30-second deadline; no fabricated question or local expiry.
            awaitQuestion(window, 4, 34000);
            assertStableShell(window, shell, "Server timeout → question 4");
            // Server schedules against nanoTime; its wire epoch deadline is sampled separately.
            // Avoid a false failure from clock granularity or wall-clock adjustment, while allowing
            // only 100 ms for local TCP delivery/polling after the server started the 30 s clock.
            long observedWait = elapsed(thirdObservedNanos);
            check(observedWait >= third.durationSeconds() * 1000L - 100,
                    "The actual Client waits for the server's full thirty-second timeout (observed " + observedWait + " ms)");
            check(edt(() -> field(window, "questionTimer", Timer.class).isRunning()
                            && field(window, "skip", JButton.class).isEnabled()
                            && !field(window, "primary", JButton.class).isEnabled()),
                    "Timeout recovery starts a live countdown with clear answer actions on question 4");

            edt(() -> { field(window, "reducedMotionBox", JCheckBox.class).doClick(0); return null; });
            click(window, "skip"); awaitQuestion(window, 5);
            assertStableShell(window, shell, "Reduced motion → question 5");
            check(edt(() -> !hasAnimatingQuestionTransition(window)),
                    "Reduced motion changes the actual question immediately without a card timeline");
            edt(() -> { field(window, "reducedMotionBox", JCheckBox.class).doClick(0); return null; });
            for (int n = 5; n <= 10; n++) {
                final int number = n; awaitQuestion(window, number);
                if (n < 10) assertStableShell(window, shell, "Rapid real TCP question " + n);
                click(window, "skip");
            }
            waitFor("server-scored result", 6000, () -> screen(window, "RESULT"));
            ExamResult result = edt(() -> field(window, "lastResult", ExamResult.class));
            check(result.total() == 10 && result.reviews().size() == 10 && result.reviews().get(0).selected().isEmpty()
                            && !result.reviews().get(0).timedOut() && "B".equals(result.reviews().get(1).selected())
                            && result.reviews().get(2).selected().isEmpty() && result.reviews().get(2).timedOut(),
                    "The server result distinguishes the real skip, chosen B answer and authoritative timeout");
            check(server.completedCount() == 1 && server.activeCount() == 0 && server.results().size() == 1
                            && server.results().get(0).attemptId().equals(result.attemptId())
                            && result.correct() + result.incorrect() + result.skipped() == 10,
                    "Rapid card advances create one complete server result with consistent scoring");
            check(edt(() -> field(window, "questionTimer", Timer.class) == null && !shell.transition.isAnimating()
                            && !field(shell.transition, "timer", Timer.class).isRunning()),
                    "Leaving the exam for results clears the countdown and question-card animation");

            // Dispose only this test-owned Client while a second real question swap is active.
            edt(() -> { field(window, "reducedMotionBox", JCheckBox.class).doClick(0); return null; });
            click(window, "primary");
            waitFor("retake ready", 5000, () -> edt(() -> field(window, "primary", JButton.class).getText().startsWith("Bắt đầu")));
            click(window, "primary"); awaitQuestion(window, 1);
            edt(() -> { window.finishAnimations(); field(window, "reducedMotionBox", JCheckBox.class).doClick(0); return null; });
            click(window, "skip"); awaitQuestion(window, 2);
            List<Timer> activeTimers = edt(() -> questionTimers(window));
            edt(() -> { window.dispose(); return null; });
            waitFor("test Client disconnect", 5000, () -> server.activeCount() == 0 && server.connectedCount() == 0);
            check(edt(() -> !window.isDisplayable() && activeTimers.stream().noneMatch(Timer::isRunning)
                            && field(window, "questionTimer", Timer.class) == null),
                    "Disposing the test-owned Client during a swap stops its timers and closes only its TCP session");
        } finally { edt(() -> { window.setAlwaysOnTop(false); window.dispose(); return null; }); }
    }

    private static Shell shell(ClientWindow window) throws Exception {
        MotionPanel content = field(window, "content", MotionPanel.class);
        MotionTitle title = findType(content, MotionTitle.class);
        if (title == null) throw new AssertionError("Exam heading missing");
        JComponent clock = field(window, "clock", JComponent.class);
        RoundedPanel progress = ancestor(clock, RoundedPanel.class);
        Component timeTitle = findLabel(progress, "THỜI GIAN CÒN LẠI");
        JComponent sidebar = findRole(window.getContentPane(), "sidebar");
        if (timeTitle == null || sidebar == null) throw new AssertionError("Stationary exam chrome missing");
        QuestionTransition transition = findType(content, QuestionTransition.class);
        if (transition == null) throw new AssertionError("Question-card transition layer missing");
        return new Shell(content, content.getComponent(0), title, clock, progress, transition,
                field(window, "navigation", NavRail.class), sidebar, timeTitle,
                bounds(window, title), bounds(window, sidebar), bounds(window, timeTitle),
                bounds(window, clock), bounds(window, progress), window.getContentPane().getSize());
    }

    private static void assertStableShell(ClientWindow window, Shell shell, String label) throws Exception {
        List<String> drift = edt(() -> {
            List<String> failures = new ArrayList<>();
            if (field(window, "content", MotionPanel.class) != shell.pageMotion) failures.add("page motion replaced");
            if (shell.pageMotion.getComponent(0) != shell.page) failures.add("exam page replaced");
            if (findType(shell.pageMotion, MotionTitle.class) != shell.title) failures.add("title replaced");
            if (shell.title.isAnimating()) failures.add("title animating");
            if (shell.pageMotion.isAnimating()) failures.add("page animating");
            if (shell.navigation.isAnimating()) failures.add("navigation animating");
            if (field(window, "clock", JComponent.class) != shell.clock) failures.add("clock replaced");
            if (ancestor(shell.clock, RoundedPanel.class) != shell.progress) failures.add("progress replaced");
            geometryDrift(failures, window, "title", shell.title, shell.titleBounds);
            geometryDrift(failures, window, "sidebar", shell.sidebar, shell.sidebarBounds);
            geometryDrift(failures, window, "time title", shell.timeTitle, shell.timeTitleBounds);
            geometryDrift(failures, window, "clock", shell.clock, shell.clockBounds);
            geometryDrift(failures, window, "progress", shell.progress, shell.progressBounds);
            if (!failures.isEmpty()) failures.add("content=" + shell.pageMotion.getBounds() + "/preferred="
                    + shell.pageMotion.getPreferredSize() + ", question=" + shell.transition.getBounds()
                    + "/preferred=" + shell.transition.getPreferredSize());
            return failures;
        });
        check(drift.isEmpty(),
                label + " preserves the existing heading, exam page, sidebar, clock and progress bounds without entrance timelines"
                        + (drift.isEmpty() ? "" : ": " + String.join("; ", drift)));
    }

    private static void geometryDrift(List<String> failures, ClientWindow window, String name,
                                      Component component, Rectangle expected) {
        Rectangle actual = bounds(window, component);
        if (!actual.equals(expected)) failures.add(name + " expected=" + expected + " actual=" + actual);
    }

    private static boolean hasAnimatingQuestionTransition(Container parent) throws Exception {
        if (parent instanceof QuestionTransition transition) return transition.isAnimating();
        for (Component child : parent.getComponents())
            if (child instanceof Container c && hasAnimatingQuestionTransition(c)) return true;
        return false;
    }

    private static List<Timer> questionTimers(ClientWindow window) throws Exception {
        List<Timer> timers = new ArrayList<>();
        Timer countdown = field(window, "questionTimer", Timer.class); if (countdown != null) timers.add(countdown);
        collectQuestionTimers(window.getContentPane(), timers); return timers;
    }

    private static void collectQuestionTimers(Container parent, List<Timer> timers) throws Exception {
        if (parent.getClass().getSimpleName().equals("QuestionTransition")) {
            for (Field member : parent.getClass().getDeclaredFields()) if (member.getType() == Timer.class) {
                member.setAccessible(true); Timer timer = (Timer)member.get(parent); if (timer != null) timers.add(timer);
            }
        }
        for (Component child : parent.getComponents()) if (child instanceof Container c) collectQuestionTimers(c, timers);
    }

    private static BufferedImage captureNative(ClientWindow window) throws Exception {
        Rectangle rectangle = edt(() -> {
            JComponent content = (JComponent)window.getContentPane();
            content.paintImmediately(0, 0, content.getWidth(), content.getHeight());
            return new Rectangle(content.getLocationOnScreen(), content.getSize());
        });
        Toolkit.getDefaultToolkit().sync(); robot.waitForIdle();
        MultiResolutionImage capture = robot.createMultiResolutionScreenCapture(rectangle);
        Image largest = capture.getResolutionVariants().stream().max(Comparator.comparingLong(i -> (long)i.getWidth(null) * i.getHeight(null))).orElseThrow();
        if (largest instanceof BufferedImage image) return image;
        BufferedImage result = new BufferedImage(largest.getWidth(null), largest.getHeight(null), BufferedImage.TYPE_INT_RGB);
        Graphics graphics = result.getGraphics(); graphics.drawImage(largest, 0, 0, null); graphics.dispose(); return result;
    }

    private static double mismatch(BufferedImage before, BufferedImage after, Rectangle logical, Dimension rootSize) {
        if (before.getWidth() != after.getWidth() || before.getHeight() != after.getHeight()) return 1;
        double sx = before.getWidth() / (double)rootSize.width, sy = before.getHeight() / (double)rootSize.height;
        Rectangle area = new Rectangle((int)Math.ceil(logical.x * sx), (int)Math.ceil(logical.y * sy),
                Math.max(1, (int)Math.floor(logical.width * sx)), Math.max(1, (int)Math.floor(logical.height * sy)))
                .intersection(new Rectangle(0, 0, before.getWidth(), before.getHeight()));
        int wrong = 0, total = 0;
        for (int y = area.y; y < area.y + area.height; y++) for (int x = area.x; x < area.x + area.width; x++) {
            int a = before.getRGB(x, y), b = after.getRGB(x, y); total++;
            if (Math.abs((a & 255) - (b & 255)) + Math.abs(((a >>> 8) & 255) - ((b >>> 8) & 255))
                    + Math.abs(((a >>> 16) & 255) - ((b >>> 16) & 255)) > 35) wrong++;
        }
        return total == 0 ? 1 : wrong / (double)total;
    }

    private static Rectangle bounds(ClientWindow window, Component component) {
        return SwingUtilities.convertRectangle(component.getParent(), component.getBounds(), window.getContentPane());
    }
    private static JComponent findRole(Container container, String role) {
        if (container instanceof JComponent component && role.equals(component.getClientProperty("motion.wrapper"))) return component;
        for (Component child : container.getComponents()) if (child instanceof Container c) {
            JComponent found = findRole(c, role); if (found != null) return found;
        }
        return null;
    }
    private static JLabel findLabel(Container parent, String text) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JLabel label && text.equals(label.getText())) return label;
            if (child instanceof Container c) { JLabel found = findLabel(c, text); if (found != null) return found; }
        }
        return null;
    }
    private static <T extends Component> T findType(Container parent, Class<T> type) {
        for (Component child : parent.getComponents()) {
            if (type.isInstance(child)) return type.cast(child);
            if (child instanceof Container c) { T found = findType(c, type); if (found != null) return found; }
        }
        return null;
    }
    private static <T extends Component> T ancestor(Component component, Class<T> type) {
        for (Component c = component.getParent(); c != null; c = c.getParent()) if (type.isInstance(c)) return type.cast(c);
        throw new AssertionError("Missing ancestor " + type.getSimpleName());
    }
    private static boolean screen(ClientWindow window, String name) throws Exception { return edt(() -> field(window, "screen", Object.class).toString().equals(name)); }
    private static QuestionEvent current(ClientWindow window) throws Exception { return edt(() -> field(window, "currentQuestion", QuestionEvent.class)); }
    private static void click(ClientWindow window, String name) throws Exception { edt(() -> { field(window, name, JButton.class).doClick(0); return null; }); }
    private static void awaitQuestion(ClientWindow window, int number) throws Exception { awaitQuestion(window, number, 6000); }
    private static void awaitQuestion(ClientWindow window, int number, long timeout) throws Exception {
        waitFor("question " + number, timeout, () -> { QuestionEvent question = current(window); return question != null && question.number() == number; });
    }
    private static <T> T field(Object target, String name, Class<T> type) throws Exception {
        Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); return type.cast(field.get(target));
    }
    private static void set(Object target, String name, Object value) throws Exception {
        Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target, value);
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) return action.call();
        AtomicReference<T> value = new AtomicReference<>(); AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> { try { value.set(action.call()); } catch (Throwable error) { failure.set(error); } });
        Throwable error = failure.get(); if (error instanceof Exception exception) throw exception;
        if (error instanceof Error assertion) throw assertion; return value.get();
    }
    private static void waitFor(String label, long millis, Callable<Boolean> condition) throws Exception {
        long end = System.nanoTime() + millis * 1_000_000;
        while (System.nanoTime() < end) { if (condition.call()) return; Thread.sleep(5); }
        throw new AssertionError("Timed out: " + label);
    }
    private static long elapsed(long started) { return (System.nanoTime() - started) / 1_000_000; }
    private static void check(boolean result, String label) {
        if (!result) throw new AssertionError(label); System.out.println("PASS QUESTION MOTION " + (++passed) + ": " + label);
    }
    private record Shell(MotionPanel pageMotion, Component page, MotionTitle title, JComponent clock, RoundedPanel progress, QuestionTransition transition,
                         NavRail navigation, JComponent sidebar, Component timeTitle, Rectangle titleBounds,
                         Rectangle sidebarBounds, Rectangle timeTitleBounds, Rectangle clockBounds,
                         Rectangle progressBounds, Dimension rootSize) { }
}
