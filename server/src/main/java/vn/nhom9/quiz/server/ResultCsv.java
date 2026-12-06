package vn.nhom9.quiz.server;

import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Immutable view snapshots and Excel-friendly, safely escaped result exports. */
public final class ResultCsv {
    public record Row(String studentId, String fullName, int correct, int incorrect, int skipped,
                      double score, Instant finishedAt) { }
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")
            .withZone(ZoneId.of("Asia/Bangkok"));

    private ResultCsv() { }

    /** Capture the current filtered AND sorted view before the file chooser can pump more events. */
    public static List<Row> snapshot(JTable table) {
        if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("Snapshot results on EDT.");
        List<Row> rows = new ArrayList<>();
        for (int view = 0; view < table.getRowCount(); view++) {
            int row = table.convertRowIndexToModel(view);
            var model = table.getModel();
            rows.add(new Row(String.valueOf(model.getValueAt(row, 0)), String.valueOf(model.getValueAt(row, 1)),
                    ((Number) model.getValueAt(row, 2)).intValue(), ((Number) model.getValueAt(row, 3)).intValue(),
                    ((Number) model.getValueAt(row, 4)).intValue(), ((Number) model.getValueAt(row, 5)).doubleValue(),
                    (Instant) model.getValueAt(row, 6)));
        }
        return List.copyOf(rows);
    }

    public static byte[] encode(List<Row> rows) {
        StringBuilder csv = new StringBuilder("\uFEFF");
        line(csv, "Mã sinh viên", "Họ và tên", "Đúng", "Sai", "Bỏ trống", "Điểm", "Hoàn tất (UTC+07:00)");
        for (Row row : List.copyOf(rows)) line(csv, safeText(row.studentId()), safeText(row.fullName()),
                Integer.toString(row.correct()), Integer.toString(row.incorrect()), Integer.toString(row.skipped()),
                String.format(Locale.ROOT, "%.1f", row.score()), TIME.format(row.finishedAt()));
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Text values are never allowed to become spreadsheet formulas, including whitespace prefixes. */
    public static String safeText(String value) {
        if (value == null || value.isEmpty()) return value == null ? "" : value;
        int first = value.codePointAt(0);
        boolean unsafe = first == '=' || first == '+' || first == '-' || first == '@'
                || Character.isWhitespace(first) || Character.isSpaceChar(first)
                || Character.isISOControl(first) || Character.getType(first) == Character.FORMAT;
        return unsafe ? "'" + value : value;
    }

    private static void line(StringBuilder csv, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) csv.append(',');
            csv.append('"').append(cells[i].replace("\"", "\"\"")).append('"');
        }
        csv.append("\r\n");
    }

    /** Write beside the destination and replace only once the complete export has been closed. */
    public static void writeAtomic(Path target, List<Row> rows) throws IOException {
        Path absolute = target.toAbsolutePath();
        Path parent = absolute.getParent();
        Path temporary = Files.createTempFile(parent, ".examflow-results-", ".tmp");
        try {
            Files.write(temporary, encode(rows));
            try { Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally { Files.deleteIfExists(temporary); }
    }
}
