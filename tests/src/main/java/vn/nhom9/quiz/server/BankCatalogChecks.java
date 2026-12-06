package vn.nhom9.quiz.server;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import vn.nhom9.quiz.common.Models.Student;
import vn.nhom9.quiz.server.QuestionBankStore.Entry;

/** Default: memory + deterministic JDBC doubles. --sql explicitly opts into real persistence. */
public final class BankCatalogChecks {
    private BankCatalogChecks() {}

    public static void main(String[] args) throws Exception {
        demoCatalog();
        validation();
        concurrentIds();
        simulatedJdbc();
        System.out.println("PASS BankCatalogChecks: shared DEMO catalog, immutable snapshots, topics, validation, concurrent IDs, simulated JDBC CRUD/failures (no database).");
        if (List.of(args).contains("--sql")) realSql();
    }

    private static void demoCatalog() throws Exception {
        QuestionBankStore store = new QuestionBankStore();
        try (DemoRepository first = new DemoRepository(store); DemoRepository second = new DemoRepository(store);
             QuestionBankAdmin editor = QuestionBankAdmin.demo(store)) {
            check(store.list().size() == 30, "Existing authored seed questions lost");
            check(new HashSet<>(store.list().stream().map(Entry::id).toList()).size() == 30, "Seed IDs repeated");
            Map<String, Long> topics = store.list().stream().collect(java.util.stream.Collectors.groupingBy(Entry::topic, java.util.stream.Collectors.counting()));
            check(topics.size() >= 2 && topics.values().stream().allMatch(count -> count >= 10), "Seed topics cannot start a ten-question exam");
            for (String topic : topics.keySet()) check(first.questions(" " + topic + " ").size() == topics.get(topic), "Topic filter mixed questions");
            check(first.questions("missing topic").isEmpty(), "Unknown topic falls back to all questions");
            check(first.questions("").size() == 30, "Blank topic no longer chooses the whole bank");
            List<QuestionBank.Item> attempt = first.questions().subList(0, 10);
            QuestionBank.Item original = attempt.get(0);
            Entry before = editor.list().get(0);
            Entry changed = new Entry(before.id(), "QA catalog", "Edited question", List.of("one", "two", "three", "four"), "D", true);
            editor.save(changed);
            check(second.questions("QA catalog").get(0).question().text().equals("Edited question"), "A second handler sees an old bank");
            check(attempt.get(0).equals(original) && !original.question().text().equals("Edited question"), "Active attempt snapshot changed after edit");
            editor.setActive(changed.id(), false);
            check(second.questions().size() == 29 && editor.list().size() == 30, "Disable deleted a bank row or still allows it in exams");
            check(attempt.get(0).answer().equals(before.answer()), "Disable changed an existing answer key");
            editor.setActive(changed.id(), true);
            Entry added = editor.save(entry(0, "QA catalog", "New question"));
            check(added.id() == 31 && first.questions().size() == 31, "Shared add did not allocate next ID");
            check(editor.list().stream().anyMatch(row -> row.id() == added.id()), "Saved row missing");
            expect(UnsupportedOperationException.class, () -> editor.list().clear());
            expect(UnsupportedOperationException.class, () -> added.options().set(0, "mutated"));
            editor.close();
            check(first.questions().size() == 31, "Closing editor cleared the server-owned bank");
            expect(SQLException.class, editor::list);
            first.close();
            check(second.questions().size() == 31, "Closing one handler cleared the shared bank");
        }
    }

    private static void validation() throws Exception {
        ArrayList<String> choices = new ArrayList<>(List.of("A", "B", "C", "D"));
        Entry row = new Entry(0, " ", " Question ", choices, " b ", true);
        choices.set(0, "later");
        check(row.topic().equals(QuestionBankStore.DEFAULT_TOPIC) && row.text().equals("Question")
                && row.answer().equals("B") && row.options().get(0).equals("A"), "Entry normalization or defensive copy failed");
        expect(IllegalArgumentException.class, () -> entry(-1, "Topic", "Question"));
        expect(IllegalArgumentException.class, () -> entry(0, "T".repeat(81), "Question"));
        expect(IllegalArgumentException.class, () -> entry(0, "Topic\ninvalid", "Question"));
        expect(IllegalArgumentException.class, () -> entry(0, "\t", "Question"));
        expect(IllegalArgumentException.class, () -> entry(0, "Topic", "Question\u0000invalid"));
        expect(IllegalArgumentException.class, () -> entry(0, "Topic", " "));
        expect(IllegalArgumentException.class, () -> entry(0, "Topic", "Q".repeat(2001)));
        expect(IllegalArgumentException.class, () -> new Entry(0, "Topic", "Question", List.of("A", "B", "C"), "A", true));
        expect(IllegalArgumentException.class, () -> new Entry(0, "Topic", "Question", List.of(" ", "B", "C", "D"), "A", true));
        expect(IllegalArgumentException.class, () -> new Entry(0, "Topic", "Question", List.of("A".repeat(501), "B", "C", "D"), "A", true));
        expect(IllegalArgumentException.class, () -> new Entry(0, "Topic", "Question", List.of("A", "B", "C", "D"), "E", true));
        QuestionBankStore store = new QuestionBankStore();
        expect(IllegalArgumentException.class, () -> store.save(entry(9999, "Topic", "Question")));
        expect(IllegalArgumentException.class, () -> store.setActive(9999, false));
        check(store.list().size() == 30, "Rejected edit changed the bank");
    }

    private static void concurrentIds() throws Exception {
        QuestionBankStore store = new QuestionBankStore();
        var workers = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Integer>> additions = new ArrayList<>();
            for (int i = 0; i < 80; i++) additions.add(() -> store.save(entry(0, "Concurrent", "Question")).id());
            var ids = new HashSet<Integer>();
            for (var future : workers.invokeAll(additions)) check(ids.add(future.get()), "Concurrent saves reused an ID");
            check(store.list().size() == 110, "Concurrent saves lost rows");
        } finally { workers.shutdownNow(); }
    }

    private static void simulatedJdbc() throws Exception {
        JdbcDouble jdbc = new JdbcDouble();
        try (QuestionBankAdmin admin = new QuestionBankAdmin(jdbc.connection())) {
            Entry added = admin.save(entry(0, "QA ' chủ đề", "Question ? ' ;"));
            check(added.id() == 91 && jdbc.sql.startsWith("INSERT INTO dbo.CauHoi") && jdbc.sql.contains("OUTPUT INSERTED.MaCau"), "SQL insert lost generated identity");
            check(jdbc.parameters.get(1).equals("QA ' chủ đề") && jdbc.parameters.get(2).equals("Question ? ' ;")
                    && !jdbc.sql.contains("QA ' chủ đề"), "SQL content interpolated instead of parameterized");
            admin.save(added);
            check(jdbc.sql.endsWith("WHERE MaCau=?") && jdbc.parameters.get(9).equals(91), "SQL update can affect the wrong row");
            admin.setActive(91, false);
            check(jdbc.sql.equals("UPDATE dbo.CauHoi SET HoatDong=? WHERE MaCau=?") && jdbc.parameters.get(1).equals(false)
                    && jdbc.parameters.get(2).equals(91), "Disable does not preserve question rows");
            List<Entry> rows = admin.list();
            check(rows.size() == 1 && rows.get(0).topic().equals("SQL topic") && !rows.get(0).active(), "SQL admin lost topic/activity data");
            check(!jdbc.sql.contains("WHERE HoatDong=1"), "Editor hides disabled questions");
            jdbc.updateCount = 0;
            expect(SQLException.class, () -> admin.save(added));
            expect(SQLException.class, () -> admin.setActive(9999, false));
            jdbc.updateCount = 1;
            jdbc.executionFailure = new SQLException("simulated write denial");
            check(expect(SQLException.class, () -> admin.save(added)) == jdbc.executionFailure, "SQL failure replaced or hidden");
            jdbc.executionFailure = null;
            jdbc.timeoutFailure = new SQLException("simulated timeout setup failure");
            int closedBefore = jdbc.statementsClosed;
            check(expect(SQLException.class, admin::list) == jdbc.timeoutFailure && jdbc.statementsClosed == closedBefore + 1,
                    "SQL timeout setup leaked its statement");
        }
        check(jdbc.closed && jdbc.statementsClosed == jdbc.statementsOpened && jdbc.resultSetsClosed == jdbc.resultSetsOpened,
                "Admin leaked SQL resources");
        JdbcDouble read = new JdbcDouble();
        try (SqlRepository repository = new SqlRepository(read.connection())) {
            check(repository.questions("SQL topic").size() == 1 && read.sql.contains("WHERE HoatDong=1"), "SQL exam catalog missing active filter/topic");
            check(repository.questions("unknown").isEmpty(), "SQL unknown topic fell back to whole catalog");
        }
    }

    /** Real committed CRUD and immutable attempt snapshots; only this run's QA rows are changed. */
    private static void realSql() throws Exception {
        String host = System.getProperty("quiz.sql.host", "localhost");
        int port = Integer.parseInt(System.getProperty("quiz.sql.port", "1433"));
        String database = System.getProperty("quiz.sql.database", "QuizTcpNhom9");
        String marker = "QA_BANK_" + Long.toString(System.currentTimeMillis(), 36).toUpperCase();
        List<Integer> created = new ArrayList<>();
        try (QuestionBankAdmin admin = QuestionBankAdmin.sql(host, port, database, "", "", true, true);
             Connection inspector = SqlRepository.openConnection(host, port, database, "", "", true, true);
             SqlRepository repository = new SqlRepository(SqlRepository.openConnection(host, port, database, "", "", true, true))) {
            String attemptId = UUID.randomUUID().toString();
            try {
                for (int i = 0; i < 10; i++) created.add(admin.save(entry(0, marker, marker + " original " + i)).id());
                List<QuestionBank.Item> selected = repository.questions(marker);
                check(selected.size() == 10, "Real SQL topic did not return ten committed rows");
                repository.begin(attemptId, new Student(marker, "Kiểm thử ngân hàng câu hỏi", "0901234567"), selected, System.currentTimeMillis());
                QuestionBank.Item original = selected.get(0);
                Entry edited = new Entry(original.question().id(), marker + " moved", marker + " edited",
                        List.of("Edited A", "Edited B", "Edited C", "Edited D"), "D", true);
                admin.save(edited);
                admin.setActive(created.get(1), false);
                check(repository.questions(marker).size() == 8, "Real SQL update/disable not visible across connections");
                check(repository.questions(marker + " moved").size() == 1, "Real SQL topic move did not persist");
                Entry persisted = admin.list().stream().filter(e -> e.id() == edited.id()).findFirst().orElseThrow();
                check(persisted.equals(edited), "Real SQL save did not preserve Unicode content/options/answer");
                try (PreparedStatement query = inspector.prepareStatement("SELECT NoiDung,PhuongAnA,DapAnDung FROM dbo.ChiTietLuotThi WHERE MaLuot=? AND MaCau=?")) {
                    query.setString(1, attemptId); query.setInt(2, original.question().id());
                    try (ResultSet rows = query.executeQuery()) {
                        check(rows.next() && rows.getString(1).equals(original.question().text())
                                && rows.getString(2).equals(original.question().options().get(0))
                                && rows.getString(3).equals(original.answer()), "Bank edit rewrote an existing SQL exam snapshot");
                    }
                }
                repository.interrupt(attemptId, System.currentTimeMillis());
                admin.setActive(created.get(1), true);
                check(repository.questions(marker).size() == 9, "Real SQL re-enable failed");
            } finally {
                SQLException cleanupFailure = null;
                try { repository.interrupt(attemptId, System.currentTimeMillis()); }
                catch (SQLException error) { cleanupFailure = error; }
                for (int id : created) try { admin.setActive(id, false); }
                catch (SQLException error) { if (cleanupFailure == null) cleanupFailure = error; else cleanupFailure.addSuppressed(error); }
                if (cleanupFailure != null) throw cleanupFailure;
            }
            check(repository.questions(marker).isEmpty() && repository.questions(marker + " moved").isEmpty(), "QA rows left active after cleanup");
            System.out.println("PASS REAL SQL_SERVER bank CRUD/topic/snapshot checks: " + marker + "; 10 QA questions retained inactive; one interrupted QA attempt retained; existing rows preserved.");
        }
    }

    private static Entry entry(int id, String topic, String text) { return new Entry(id, topic, text, List.of("A", "B", "C", "D"), "A", true); }

    private static final class JdbcDouble {
        String sql;
        Map<Integer, Object> parameters = new HashMap<>();
        int updateCount = 1, statementsOpened, statementsClosed, resultSetsOpened, resultSetsClosed;
        SQLException executionFailure, timeoutFailure;
        boolean closed;
        Connection connection() {
            return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "prepareStatement": sql = (String) args[0]; parameters = new HashMap<>(); statementsOpened++; return statement();
                    case "close": closed = true; return null;
                    default: throw new UnsupportedOperationException(method.getName());
                }
            });
        }
        PreparedStatement statement() {
            return (PreparedStatement) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{PreparedStatement.class}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "setQueryTimeout": if (timeoutFailure != null) throw timeoutFailure; check(args[0].equals(5), "Missing bounded SQL query timeout"); return null;
                    case "executeUpdate": if (executionFailure != null) throw executionFailure; return updateCount;
                    case "executeQuery": if (executionFailure != null) throw executionFailure; resultSetsOpened++; return rows();
                    case "close": statementsClosed++; return null;
                    default: if (method.getName().startsWith("set")) { parameters.put((Integer) args[0], args[1]); return null; }
                        throw new UnsupportedOperationException(method.getName());
                }
            });
        }
        ResultSet rows() {
            boolean admin = sql.startsWith("SELECT MaCau, ChuDe");
            Object[] values = sql.startsWith("INSERT") ? new Object[]{91}
                    : admin ? new Object[]{91, "SQL topic", "SQL question", "A", "B", "C", "D", "B", false}
                    : new Object[]{91, "SQL question", "A", "B", "C", "D", "B", "SQL topic"};
            boolean[] next = {true};
            return (ResultSet) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{ResultSet.class}, (proxy, method, args) -> {
                switch (method.getName()) {
                    case "next": boolean result = next[0]; next[0] = false; return result;
                    case "getInt": return ((Number) values[(Integer) args[0] - 1]).intValue();
                    case "getString": return (String) values[(Integer) args[0] - 1];
                    case "getBoolean": return (Boolean) values[(Integer) args[0] - 1];
                    case "close": resultSetsClosed++; return null;
                    default: throw new UnsupportedOperationException(method.getName());
                }
            });
        }
    }

    @FunctionalInterface private interface Checked { void run() throws Exception; }
    private static <T extends Throwable> T expect(Class<T> type, Checked work) throws Exception {
        try { work.run(); }
        catch (Throwable error) { if (type.isInstance(error)) return type.cast(error); throw new AssertionError("Expected " + type.getSimpleName(), error); }
        throw new AssertionError("Expected " + type.getSimpleName());
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
