package vn.nhom9.quiz.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import vn.nhom9.quiz.common.Models.Question;

/** One editable, memory-only bank shared by the handlers of a DEMO server. */
public final class QuestionBankStore {
    public static final String DEFAULT_TOPIC = "Tổng hợp";

    /** A bank row, including its server-only answer key. Never sent as a question frame. */
    public record Entry(int id, String topic, String text, List<String> options, String answer, boolean active) {
        public Entry {
            if (id < 0) throw new IllegalArgumentException("Mã câu hỏi không hợp lệ.");
            if (topic != null && topic.chars().anyMatch(Character::isISOControl))
                throw new IllegalArgumentException("Chủ đề không được chứa ký tự điều khiển.");
            topic = topic == null || topic.isBlank() ? DEFAULT_TOPIC : topic.strip();
            topic = required(topic, 80, "Chủ đề");
            text = required(text, 2000, "Nội dung câu hỏi");
            if (options == null || options.size() != 4)
                throw new IllegalArgumentException("Câu hỏi phải có đúng 4 phương án.");
            List<String> validated = new ArrayList<>(4);
            for (int i = 0; i < 4; i++) validated.add(required(options.get(i), 500, "Phương án " + (char) ('A' + i)));
            options = List.copyOf(validated);
            answer = answer == null ? "" : answer.strip().toUpperCase(Locale.ROOT);
            if (!answer.matches("[A-D]")) throw new IllegalArgumentException("Đáp án đúng phải là A, B, C hoặc D.");
        }
        private static String required(String value, int max, String label) {
            if (value == null || value.isBlank()) throw new IllegalArgumentException(label + " không được để trống.");
            String clean = value.strip();
            if (clean.length() > max) throw new IllegalArgumentException(label + " không được quá " + max + " ký tự.");
            if (clean.chars().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t'))
                throw new IllegalArgumentException(label + " chứa ký tự điều khiển không hợp lệ.");
            return clean;
        }
        Entry withId(int allocatedId) { return new Entry(allocatedId, topic, text, options, answer, active); }
        QuestionBank.Item item() { return new QuestionBank.Item(new Question(id, text, options), answer, topic); }
    }

    private final Map<Integer, Entry> entries = new LinkedHashMap<>();
    private int nextId = 1;

    public QuestionBankStore() {
        for (QuestionBank.Item item : QuestionBank.seed()) {
            Question q = item.question();
            entries.put(q.id(), new Entry(q.id(), item.topic(), q.text(), q.options(), item.answer(), true));
            nextId = Math.max(nextId, q.id() + 1);
        }
    }

    /** Immutable value snapshots; a later edit cannot change an exam already in progress. */
    public synchronized List<Entry> list() { return List.copyOf(entries.values()); }

    public synchronized Entry save(Entry entry) {
        if (entry == null) throw new IllegalArgumentException("Thiếu câu hỏi.");
        if (entry.id() > 0 && !entries.containsKey(entry.id()))
            throw new IllegalArgumentException("Không tìm thấy câu hỏi cần cập nhật.");
        if (entry.id() == 0 && nextId == Integer.MAX_VALUE)
            throw new IllegalStateException("Đã hết mã câu hỏi.");
        Entry saved = entry.id() == 0 ? entry.withId(nextId++) : entry;
        entries.put(saved.id(), saved);
        return saved;
    }

    public synchronized void setActive(int id, boolean active) {
        Entry old = entries.get(id);
        if (old == null) throw new IllegalArgumentException("Không tìm thấy câu hỏi cần cập nhật.");
        entries.put(id, new Entry(id, old.topic(), old.text(), old.options(), old.answer(), active));
    }

    synchronized List<QuestionBank.Item> activeItems() {
        return entries.values().stream().filter(Entry::active).map(Entry::item).toList();
    }
}
