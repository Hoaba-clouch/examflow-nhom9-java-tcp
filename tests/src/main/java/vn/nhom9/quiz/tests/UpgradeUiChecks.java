package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.server.*;
import vn.nhom9.quiz.ui.Theme;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** Headless export/filter regressions. --native additionally opens ONLY test-owned DEMO windows. */
public final class UpgradeUiChecks {
    private static int passed;
    private static final Instant TIME = Instant.parse("2026-12-06T07:08:09Z");
    private static final Path EVIDENCE = Path.of(".build", "upgrade-ui");
    private UpgradeUiChecks() { }

    public static void main(String[] args) throws Exception {
        boolean nativeOnly = Arrays.asList(args).contains("--native-only"), nativeRun = nativeOnly || Arrays.asList(args).contains("--native");
        if (!nativeOnly) { filters(); csv(); viewSnapshot(); noticeValidation(); }
        if (nativeRun) nativeChecks();
        System.out.println("UPGRADE UI: " + passed + " passed; " + (nativeRun ? "DEMO-only native evidence=" + EVIDENCE.toAbsolutePath() : "headless logic only; no native UI or SQL persistence run"));
    }

    private static void filters() {
        check(ResultsFilter.matches("SV-01", "ĐẶNG Thị Ánh", 5, "dang thi anh", ResultsFilter.Score.PASS), "Search folds Vietnamese accents and case, including Đ");
        check(ResultsFilter.matches("SV-01", "Nguyễn", 4.9, "sv-01", ResultsFilter.Score.BELOW_PASS), "Search matches student ID with below-pass boundary");
        check(!ResultsFilter.matches("SV-01", "Đặng", 4.9, "dang", ResultsFilter.Score.PASS), "Pass filter excludes scores below five");
        check(!ResultsFilter.matches("SV-01", "Đặng", 5, "dang", ResultsFilter.Score.BELOW_PASS), "Below-pass filter excludes exactly five");
        check(ResultsFilter.matches("[ID].*", "Mai", 0, "[ID].*", ResultsFilter.Score.ALL), "Search treats regex punctuation literally");
        check(ResultsFilter.matches("ID", "Nguye\u0302\u0303n", 10, "NGUYỄN", ResultsFilter.Score.ALL), "Search supports decomposed Unicode names");
        check(!ResultsFilter.matches("ID", "Mai", Double.NaN, "", ResultsFilter.Score.PASS), "Invalid numeric values cannot pass a score filter");
    }

    private static void csv() throws Exception {
        List<ResultCsv.Row> rows = List.of(new ResultCsv.Row("=1+1", "Đặng, \"An\"\nDòng hai", 5, 4, 1, 5.0, TIME));
        byte[] encoded = ResultCsv.encode(rows); String text = new String(encoded, StandardCharsets.UTF_8);
        check(encoded.length > 3 && (encoded[0] & 255) == 239 && (encoded[1] & 255) == 187 && (encoded[2] & 255) == 191, "CSV starts with a UTF-8 BOM");
        check(text.startsWith("\uFEFF\"Mã sinh viên\"") && text.endsWith("\r\n"), "CSV has Vietnamese headers and CRLF records");
        check(text.contains("\"'=1+1\"") && text.contains("\"Đặng, \"\"An\"\"\nDòng hai\""), "CSV escapes commas, double quotes and embedded line breaks");
        check(text.contains("\"5.0\",\"06/12/2026 14:08:09\""), "CSV preserves numeric scores and labeled Bangkok timestamps");
        for (String dangerous : List.of("=SUM(A1)", "+1", "-1", "@A1", " =1", "\t=1", "\r=1", "\n+1", "\u00a0=1", "\uFEFF=1"))
            check(ResultCsv.safeText(dangerous).equals("'" + dangerous), "Formula-like or whitespace-prefixed text is neutralized: " + dangerous.replaceAll("\\s", "_"));
        check(ResultCsv.safeText("Nguyễn An").equals("Nguyễn An") && ResultCsv.safeText(null).isEmpty(), "Ordinary names and null values remain safe text");
        Path directory = Files.createTempDirectory("examflow-csv-check-"); Path target = directory.resolve("results.csv");
        try {
            Files.writeString(target, "old data"); ResultCsv.writeAtomic(target, rows);
            check(Arrays.equals(encoded, Files.readAllBytes(target)), "Atomic export replaces the destination with the complete snapshot");
            Path existingDirectory = directory.resolve("cannot-replace-directory"); Files.createDirectory(existingDirectory); Files.writeString(existingDirectory.resolve("keep.txt"), "keep");
            boolean failed = false; try { ResultCsv.writeAtomic(existingDirectory, rows); } catch (java.io.IOException expected) { failed = true; }
            check(failed && Files.readString(existingDirectory.resolve("keep.txt")).equals("keep"), "A failed replacement preserves the existing destination");
            try (var files = Files.list(directory)) { check(files.noneMatch(path -> path.getFileName().toString().endsWith(".tmp")), "Temporary exports are cleaned after success and failure"); }
            Files.delete(existingDirectory.resolve("keep.txt")); Files.delete(existingDirectory);
        } finally { Files.deleteIfExists(target); Files.deleteIfExists(directory); }
    }

    private static void viewSnapshot() throws Exception {
        edt(() -> {
            DefaultTableModel model = resultModel(); JTable table = new JTable(model); TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model); table.setRowSorter(sorter);
            fixtures(model); sorter.setSortKeys(List.of(new RowSorter.SortKey(5, SortOrder.DESCENDING))); sorter.setRowFilter(ResultsFilter.create("dang", ResultsFilter.Score.PASS));
            List<ResultCsv.Row> snapshot = ResultCsv.snapshot(table);
            check(snapshot.size() == 2 && snapshot.get(0).score() == 10 && snapshot.get(1).score() == 5, "Snapshot exports only filtered rows in typed numeric sort order");
            model.addRow(new Object[]{"NEW", "Đặng Thêm", 9, 1, 0, 9.0, TIME});
            check(snapshot.size() == 2 && table.getRowCount() == 3, "Export snapshot stays immutable while live rows arrive");
            sorter.setRowFilter(ResultsFilter.create("nothing", ResultsFilter.Score.ALL)); check(ResultCsv.snapshot(table).isEmpty(), "An empty view produces no export rows");
            check(sorter.getSortKeys().get(0).getColumn() == 5 && model.getColumnClass(5) == Double.class, "Filtering retains sorter keys and typed model columns");
            return null;
        });
    }

    private static void noticeValidation() throws Exception {
        Method valid = ServerWindow.class.getDeclaredMethod("validNotice", String.class); valid.setAccessible(true);
        Method clean = ServerWindow.class.getDeclaredMethod("noticeText", String.class); clean.setAccessible(true);
        check((boolean) valid.invoke(null, "X".repeat(1000)) && !(boolean) valid.invoke(null, "X".repeat(1001)), "Notice length accepts exactly 1000 and rejects 1001 characters");
        check(!(boolean) valid.invoke(null, "  ") && !(boolean) valid.invoke(null, "A\tB") && (boolean) valid.invoke(null, "A\nB"), "Notice validation rejects blanks/control characters and permits LF");
        check(clean.invoke(null, " A\r\nB\rC ").equals("A\nB\nC"), "Notice paste normalizes Windows and legacy newlines before validation");
    }

    private static void nativeChecks() throws Exception {
        Files.createDirectories(EVIDENCE); Robot robot = new Robot();
        ExamServer server = new ExamServer(0, true, 30, ignored -> { }); server.start();
        ServerWindow window = edt(() -> {
            Theme.install(); Theme.setDark(false); Theme.reducedMotion = true;
            ServerWindow frame = new ServerWindow(5000, true, 30); frame.setTitle("UpgradeUiChecks — test-owned DEMO window"); frame.setSize(1200, 840); frame.setLocation(28, 24);
            field(frame, "refresher", Timer.class).stop(); set(frame, "server", server); frame.setAlwaysOnTop(true); frame.setVisible(true); frame.finishAnimations(); return frame;
        });
        try {
            for (boolean dark : new boolean[]{false, true}) {
                String mode = dark ? "dark" : "light";
                edt(() -> { Theme.setDark(dark); Theme.applyTo(window.getContentPane()); field(window, "nav", JButton[].class)[1].doClick(0); window.finishAnimations(); fixtures(field(window, "resultModel", DefaultTableModel.class)); field(window, "resultSearch", JTextField.class).setText("dang"); field(window, "scoreFilter", JComboBox.class).setSelectedIndex(1); field(window, "resultTable", JTable.class).getRowSorter().setSortKeys(List.of(new RowSorter.SortKey(5, SortOrder.DESCENDING))); return null; });
                capture(window, robot, mode + "-filtered-results.png");
                check(edt(() -> field(window, "resultCount", JLabel.class).getText().equals("Hiển thị 2 / 3 kết quả")), mode + " native result counter matches combined filters");
                check(edt(() -> resultRowsFit(window)), mode + " results retain at least two complete visible rows at 1200x840");
                edt(() -> { window.setSize(1040, 720); return null; }); capture(window, robot, mode + "-filtered-results-minimum.png");
                check(edt(() -> resultRowsFit(window)), mode + " results retain at least two complete visible rows at the supported 1040x720 minimum");
                edt(() -> { window.setSize(1200, 840); return null; });
                SwingUtilities.invokeLater(() -> { try { invoke(window, "composeNotice"); } catch (Exception error) { throw new RuntimeException(error); } });
                await(() -> field(window, "noticeDialog", JDialog.class) != null && field(window, "noticeDialog", JDialog.class).isShowing());
                JDialog notice = edt(() -> field(window, "noticeDialog", JDialog.class));
                edt(() -> { named(notice, "notice-text", JTextArea.class).setText("Phòng thi lưu ý:\nVui lòng kiểm tra kết nối và tiếp tục làm bài."); return null; });
                capture(notice, robot, mode + "-notice-compose.png");
                edt(() -> { JTextArea text = named(notice, "notice-text", JTextArea.class); text.setText("X".repeat(1001)); check(!named(notice, "notice-send", JButton.class).isEnabled(), "Notice submit is disabled above the character limit"); text.setText("Thông báo thử nghiệm DEMO."); named(notice, "notice-send", JButton.class).doClick(0); return null; });
                await(() -> !notice.isDisplayable());
                QuestionBankDialog bank = edt(() -> { QuestionBankDialog dialog = new QuestionBankDialog(window, true, server.questionBank()); dialog.setAlwaysOnTop(true); dialog.setVisible(true); return dialog; });
                try {
                    await(() -> !field(bank, "busy", Boolean.class)); int before = server.questionBank().list().size();
                    edt(() -> { bankAppearance(bank, mode); return null; });
                    edt(() -> { ((JComboBox<?>) named(bank, "bank-topic", JComboBox.class)).getEditor().setItem("Chủ đề QA " + mode); named(bank, "bank-question", JTextArea.class).setText("QA · Câu hỏi thử nghiệm quản trị ngân hàng?"); for (char option = 'A'; option <= 'D'; option++) named(bank, "bank-option-" + option, JTextArea.class).setText("Phương án " + option); named(bank, "bank-save", JButton.class).doClick(0); return null; });
                    await(() -> !field(bank, "busy", Boolean.class));
                    check(server.questionBank().list().size() == before + 1, mode + " DEMO editor creates a question in the server-shared store");
                    check(edt(() -> named(bank, "bank-topic-warning", JLabel.class).getText().contains("1/10")), mode + " bank warns when a topic has fewer than ten active questions");
                    capture(bank, robot, mode + "-bank-created.png");
                    check(edt(() -> { JTable browser = named(bank, "bank-table", JTable.class); return browser.getSelectedRow() >= 0 && browser.getVisibleRect().contains(browser.getCellRect(browser.getSelectedRow(), 0, true)); }), mode + " saved question selection scrolls fully into the browser viewport");
                    int createdId = edt(() -> field(bank, "editingId", Integer.class));
                    edt(() -> { field(bank, "edit", JButton.class).doClick(0); named(bank, "bank-question", JTextArea.class).setText("QA · Câu hỏi đã sửa trong cùng chủ đề?"); named(bank, "bank-save", JButton.class).doClick(0); return null; }); await(() -> !field(bank, "busy", Boolean.class));
                    check(server.questionBank().list().size() == before + 1 && server.questionBank().list().stream().anyMatch(row -> row.id() == createdId && row.text().contains("đã sửa")), mode + " DEMO editor updates the selected ID without adding a duplicate");
                    edt(() -> { field(bank, "toggle", JButton.class).doClick(0); return null; }); await(() -> !field(bank, "busy", Boolean.class));
                    int savedId = edt(() -> field(bank, "editingId", Integer.class));
                    check(server.questionBank().list().stream().anyMatch(row -> row.id() == savedId && !row.active()), mode + " DEMO editor disables the selected question without deletion");
                    capture(bank, robot, mode + "-bank-disabled.png");
                } finally { edt(() -> { bank.dispose(); return null; }); }
                QuestionBankDialog sqlBank = edt(() -> { QuestionBankDialog dialog = new QuestionBankDialog(window, false, server.questionBank()); dialog.setAlwaysOnTop(true); dialog.setVisible(true); return dialog; });
                try {
                    SwingUtilities.invokeLater(() -> { try { invoke(sqlBank, "configureSql"); } catch (Exception error) { throw new RuntimeException(error); } });
                    await(() -> Arrays.stream(sqlBank.getOwnedWindows()).anyMatch(child -> "bank-sql-dialog".equals(child.getName()) && child.isShowing()));
                    JDialog config = edt(() -> (JDialog) Arrays.stream(sqlBank.getOwnedWindows()).filter(child -> "bank-sql-dialog".equals(child.getName()) && child.isShowing()).findFirst().orElseThrow());
                    edt(() -> { named(config, "bank-sql-password", JPasswordField.class).setText("test-owned-placeholder"); named(config, "bank-sql-windows-auth", JCheckBox.class).doClick(0); check(!named(config, "bank-sql-password", JPasswordField.class).isEnabled() && named(config, "bank-sql-password", JPasswordField.class).getPassword().length == 0, mode + " Windows auth disables and clears the independent SQL password field"); check(named(config, "bank-sql-database", JTextField.class).getText().equals("QuizTcpNhom9"), "Independent SQL settings use the project database default"); return null; });
                    capture(config, robot, mode + "-bank-sql-settings.png"); edt(() -> { config.dispose(); return null; });
                } finally { edt(() -> { sqlBank.dispose(); return null; }); }
            }
        } finally { edt(() -> { window.setAlwaysOnTop(false); window.dispose(); Theme.setDark(false); Theme.reducedMotion = false; return null; }); server.close(); }
    }

    private static boolean resultRowsFit(ServerWindow window) throws Exception { JTable table = field(window, "resultTable", JTable.class); return table.getVisibleRect().height >= 2 * table.getRowHeight(); }
    private static void bankAppearance(QuestionBankDialog bank, String mode) {
        JTable table = named(bank, "bank-table", JTable.class); var header = table.getTableHeader();
        Component label = header.getDefaultRenderer().getTableCellRendererComponent(table, "Chủ đề", false, false, -1, 1);
        check(label instanceof JComponent widget && !widget.isOpaque() && widget.getBorder() instanceof javax.swing.border.EmptyBorder, mode + " bank header uses a quiet transparent renderer without native bevel borders");
        BufferedImage image = new BufferedImage(header.getWidth(), header.getHeight(), BufferedImage.TYPE_INT_RGB); Graphics2D graphics = image.createGraphics(); graphics.setColor(Theme.CARD); graphics.fillRect(0, 0, image.getWidth(), image.getHeight()); header.paint(graphics); graphics.dispose();
        int boundary = 0; boolean quiet = true;
        for (int column = 0; column < table.getColumnCount() - 1; column++) { boundary += table.getColumnModel().getColumn(column).getWidth(); if (boundary > 8 && boundary < image.getWidth() - 8) { Color pixel = new Color(image.getRGB(boundary, 3)); quiet &= Math.abs(pixel.getRed() - Theme.WELL.getRed()) + Math.abs(pixel.getGreen() - Theme.WELL.getGreen()) + Math.abs(pixel.getBlue() - Theme.WELL.getBlue()) < 12; } }
        check(quiet, mode + " bank header paints continuous themed fill across column boundaries");
        JTextField editor = (JTextField) named(bank, "bank-topic", JComboBox.class).getEditor().getEditorComponent(); Insets insets = editor.getBorder().getBorderInsets(editor);
        check(!editor.isOpaque() && insets.top == 0 && insets.left == 0 && insets.bottom == 0 && insets.right == 0, mode + " editable topic uses the combo surface with no nested text-field outline");
    }

    private static DefaultTableModel resultModel() { return new DefaultTableModel(new String[]{"ID", "Name", "Correct", "Incorrect", "Skipped", "Score", "Time"}, 0) { public Class<?> getColumnClass(int column) { return switch (column) { case 2, 3, 4 -> Integer.class; case 5 -> Double.class; case 6 -> Instant.class; default -> String.class; }; } }; }
    private static void fixtures(DefaultTableModel model) { model.setRowCount(0); model.addRow(new Object[]{"QA-001", "Đặng Minh An", 5, 4, 1, 5.0, TIME}); model.addRow(new Object[]{"QA-002", "ĐẶNG Thị Ánh", 10, 0, 0, 10.0, TIME.plusSeconds(30)}); model.addRow(new Object[]{"QA-003", "Nguyễn Bình", 2, 7, 1, 2.0, TIME.plusSeconds(60)}); }
    private static void capture(Window window, Robot robot, String name) throws Exception { robot.waitForIdle(); robot.delay(140); Rectangle bounds = edt(() -> new Rectangle(window.getLocationOnScreen(), window.getSize())); var captured = robot.createMultiResolutionScreenCapture(bounds); Image image = captured.getResolutionVariants().stream().max(java.util.Comparator.comparingLong(value -> (long) value.getWidth(null) * value.getHeight(null))).orElseThrow(); BufferedImage rendered = image instanceof BufferedImage value ? value : new BufferedImage(image.getWidth(null), image.getHeight(null), BufferedImage.TYPE_INT_RGB); if (image != rendered) { Graphics g = rendered.getGraphics(); g.drawImage(image, 0, 0, null); g.dispose(); } ImageIO.write(rendered, "png", EVIDENCE.resolve(name).toFile()); }
    private static <T extends Component> T named(Container root, String name, Class<T> type) { for (Component child : root.getComponents()) { if (name.equals(child.getName()) && type.isInstance(child)) return type.cast(child); if (child instanceof Container container) { T found = named(container, name, type); if (found != null) return found; } } return null; }
    private static <T> T field(Object target, String name, Class<T> type) throws Exception { Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); return type.cast(field.get(target)); }
    private static void set(Object target, String name, Object value) throws Exception { Field field = target.getClass().getDeclaredField(name); field.setAccessible(true); field.set(target, value); }
    private static void invoke(Object target, String name) throws Exception { Method method = target.getClass().getDeclaredMethod(name); method.setAccessible(true); method.invoke(target); }
    private static void check(boolean okay, String message) { if (!okay) throw new AssertionError(message); passed++; System.out.println("PASS UPGRADE UI: " + message); }
    private static void await(Callable<Boolean> ready) throws Exception { for (int i = 0; i < 240; i++) { if (edt(ready)) return; Thread.sleep(25); } throw new AssertionError("Timed out waiting for the test-owned UI worker"); }
    private static <T> T edt(Callable<T> task) throws Exception { AtomicReference<T> value = new AtomicReference<>(); AtomicReference<Throwable> failure = new AtomicReference<>(); SwingUtilities.invokeAndWait(() -> { try { value.set(task.call()); } catch (Throwable error) { failure.set(error); } }); if (failure.get() instanceof Exception error) throw error; if (failure.get() instanceof Error error) throw error; return value.get(); }
}
