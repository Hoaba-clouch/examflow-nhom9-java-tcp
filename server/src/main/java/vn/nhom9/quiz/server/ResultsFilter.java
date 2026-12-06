package vn.nhom9.quiz.server;

import javax.swing.RowFilter;
import javax.swing.table.TableModel;
import java.text.Normalizer;
import java.util.Locale;

/** Literal, accent-insensitive matching without changing the table's typed model. */
public final class ResultsFilter {
    public enum Score { ALL, PASS, BELOW_PASS }

    private ResultsFilter() { }

    public static String normalize(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(Locale.ROOT).strip();
    }

    public static boolean matches(String id, String name, double score, String query, Score selected) {
        String needle = normalize(query);
        boolean nameMatches = normalize(id).contains(needle) || normalize(name).contains(needle);
        return nameMatches && switch (selected == null ? Score.ALL : selected) {
            case ALL -> true;
            case PASS -> Double.isFinite(score) && score >= 5;
            case BELOW_PASS -> Double.isFinite(score) && score < 5;
        };
    }

    public static RowFilter<TableModel, Integer> create(String query, Score score) {
        return new RowFilter<>() {
            @Override public boolean include(Entry<? extends TableModel, ? extends Integer> entry) {
                Object value = entry.getValue(5);
                return matches(entry.getStringValue(0), entry.getStringValue(1),
                        value instanceof Number number ? number.doubleValue() : Double.NaN, query, score);
            }
        };
    }
}
