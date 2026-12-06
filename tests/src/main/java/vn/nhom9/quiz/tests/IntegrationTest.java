package vn.nhom9.quiz.tests;

import vn.nhom9.quiz.common.Message;
import vn.nhom9.quiz.common.Models.ExamResult;
import vn.nhom9.quiz.common.Models.QuestionEvent;
import vn.nhom9.quiz.common.Models.Review;
import vn.nhom9.quiz.common.Wire;
import vn.nhom9.quiz.server.ExamServer;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Real TCP tests with an explicitly in-memory DEMO repository. No SQL claim. */
public final class IntegrationTest {
    private static int passed;
    private static int failed;
    private static final List<String> failures = new ArrayList<>();
    private static final Set<String> attempts = new HashSet<>();

    private IntegrationTest() {}

    public static void main(String[] args) throws Exception {
        long begin = System.nanoTime();
        System.out.println("ExamFlow TCP integration tests — DEMO repository, not SQL Server");
        // Two seconds keeps the timeout test quick without racing normal requests.
        try (ExamServer server = new ExamServer(0, true, 2, ignored -> {})) {
            server.start();
            int port = server.port();
            check(port > 0, "Server did not bind an ephemeral port");
            run("HELLO negotiates version and explicitly identifies DEMO", () -> hello(port));
            run("State and input validation allow correction on the same connection", () -> validation(port));
            run("Ten unique questions yield a consistent ten-answer result", () -> complete(port));
            run("A completed session can start another independent attempt", () -> retake(port));
            run("A duplicate old answer cannot advance the current question", () -> duplicate(port));
            run("The server advances an unanswered question at its deadline", () -> timeout(port));
            run("Three concurrent clients have independent attempts and results", () -> concurrent(port));
            run("Malformed stream envelopes do not take down the listener", () -> malformed(port));
            run("Silent pre-HELLO sockets expire and release their server slot", () -> silentHelloTimeout(server, port));
            run("Disconnecting an active candidate releases session resources", () -> disconnect(server, port));
            run("Same student ID cannot run two concurrent active exams", () -> duplicateActiveStudent(server, port));
            run("Unknown commands return errors while the connection stays usable", () -> unknown(port));
            run("Completed DEMO attempts release their temporary answer maps", () -> demoCleanup(server, port));
        }
        run("A delayed question write does not extend the server deadline", IntegrationTest::delayedQuestion);
        run("Server shutdown releases a blocked socket writer", IntegrationTest::blockedWriterShutdown);
        run("JDBC transactions roll back safely and preserve failures without a database", IntegrationTest::jdbcFailures);
        double seconds = (System.nanoTime() - begin) / 1_000_000_000.0;
        System.out.printf("RESULT: %d passed, %d failed (%.2f s)%n", passed, failed, seconds);
        if (failed != 0) throw new AssertionError(String.join(System.lineSeparator(), failures));
    }

    private static void hello(int port) throws Exception {
        try (Peer peer = new Peer(port)) {
            peer.hello();
            Message pong = peer.request("CMD_PING");
            check(pong.type().equals("OK") && pong.field(0).equals("PONG"), "PING failed");
        }
    }

    private static void validation(int port) throws Exception {
        try (Peer peer = new Peer(port)) {
            error(peer.request("CMD_PING"), "PING before handshake accepted");
            error(peer.request("CMD_HELLO", "unexpected"), "Malformed handshake accepted");
            peer.hello();
            error(peer.request("CMD_START_EXAM"), "Exam before database configuration");
            error(peer.request("CMD_STUDENT_INFO", "N24DTCN901", "Sinh viên kiểm thử", "0901234567"),
                    "Student registration before database configuration");
            error(peer.request("CMD_SQL_CONFIG", "localhost", "0", "QuizTcpNhom9", "demo", "demo", "true"),
                    "Invalid SQL port accepted");
            error(peer.request("CMD_SQL_CONFIG", "localhost", "1433"), "Truncated SQL config accepted");
            peer.configure();
            error(peer.request("CMD_START_EXAM"), "Exam before student registration");
            error(peer.request("CMD_STUDENT_INFO", "", "Sinh viên kiểm thử", "0901234567"), "Empty id accepted");
            error(peer.request("CMD_STUDENT_INFO", "N24DTCN901", "", "0901234567"), "Empty name accepted");
            error(peer.request("CMD_STUDENT_INFO", "N24DTCN901", "Sinh viên kiểm thử", "bad-phone"), "Invalid phone accepted");
            error(peer.request("CMD_STUDENT_INFO", "N24DTCN901", "A".repeat(121), "0901234567"), "Overlong name accepted");
            error(peer.request("CMD_STUDENT_INFO", "N24DTCN901", "Sinh\nviên", "0901234567"), "Control character accepted in name");
            error(peer.request("CMD_STUDENT_INFO", "N24DTCN901", "Sinh viên kiểm thử", "1234567890123456"), "Overlong phone accepted");
            peer.student("N24DTCN901");
            QuestionEvent question = peer.start();
            check(question.number() == 1, "Validation errors damaged the session state");
            error(peer.request("CMD_STUDENT_INFO", "N24DTCN999", "Sinh viên khác", "0901234567"), "Active candidate changed");
            error(peer.request("CMD_SQL_CONFIG", "localhost", "1433", "QuizTcpNhom9", "demo", "demo", "true"), "Active repository changed");
            error(peer.request("CMD_START_EXAM"), "Active exam restarted");
        }
    }

    private static void complete(int port) throws Exception {
        try (Peer peer = ready(port, "N24DTCN902")) {
            Transcript transcript = new Transcript("N24DTCN902");
            ExamResult result = finish(peer, peer.start(), transcript, "ABCD");
            verify(result, transcript, 0);
            check(result.reviews().stream().noneMatch(Review::timedOut), "Normal answers marked as timed out");
        }
    }

    private static void retake(int port) throws Exception {
        try (Peer peer = ready(port, "N24DTCN903")) {
            Transcript first = new Transcript("N24DTCN903");
            ExamResult result1 = finish(peer, peer.start(), first, "A");
            verify(result1, first, 0);
            Transcript second = new Transcript("N24DTCN903");
            // The empty selection is an explicit skip, as defined by the protocol.
            ExamResult result2 = finish(peer, peer.start(), second, "");
            verify(result2, second, 10);
            check(!result1.attemptId().equals(result2.attemptId()), "Retake reused an attempt id");
            check(result2.correct() == 0 && result2.incorrect() == 0, "Explicit skips were graded as answers");
        }
    }

    private static void duplicate(int port) throws Exception {
        try (Peer peer = ready(port, "N24DTCN904")) {
            Transcript transcript = new Transcript("N24DTCN904");
            QuestionEvent first = peer.start();
            transcript.record(first, "A");
            Message next = peer.answer(first, "A");
            QuestionEvent second = question(next);
            check(second.number() == 2, "First answer did not advance to question two");
            Message duplicate = peer.request("CMD_SUBMIT_ANSWER", first.attemptId(), "" + first.question().id(), "B");
            check(duplicate.type().equals("CMD_ANSWER_ACK"), "Duplicate did not receive ACK");
            check(!Boolean.parseBoolean(duplicate.field(0)), "Duplicate answer was accepted");
            // A stray question event would arrive before this PONG and fail the request-id check.
            Message pong = peer.request("CMD_PING");
            check(pong.type().equals("OK") && pong.field(0).equals("PONG"), "Duplicate advanced exam unexpectedly");
            ExamResult result = finish(peer, second, transcript, "C");
            verify(result, transcript, 0);
            check(result.reviews().get(0).selected().equals("A"), "Duplicate changed the stored first answer");
        }
    }

    private static void timeout(int port) throws Exception {
        try (Peer peer = ready(port, "N24DTCN905")) {
            Transcript transcript = new Transcript("N24DTCN905");
            QuestionEvent first = peer.start();
            transcript.record(first, "");
            // Deliberately send nothing. Receiving question two proves authority is on Server.
            Message event = peer.next();
            check(event.requestId() == 0, "Timeout advance must be a server event");
            QuestionEvent second = question(event);
            check(second.number() == 2, "Server failed to advance exactly one question after timeout");
            Message late = peer.request("CMD_SUBMIT_ANSWER", first.attemptId(), "" + first.question().id(), "A");
            check(late.type().equals("CMD_ANSWER_ACK") && !Boolean.parseBoolean(late.field(0)),
                    "An answer after the timeout was accepted");
            ExamResult result = finish(peer, second, transcript, "D");
            verify(result, transcript, 1);
            check(result.reviews().get(0).timedOut(), "Timed-out question not recorded in review");
            check(result.reviews().get(0).selected().isEmpty(), "Late answer overwrote the timeout");
        }
    }

    private static void concurrent(int port) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch barrier = new CountDownLatch(3);
        try {
            List<Callable<ExamResult>> candidates = new ArrayList<>();
            for (int n = 0; n < 3; n++) {
                String studentId = "N24DTCN91" + n;
                String selected = "" + (char) ('A' + n);
                candidates.add(() -> {
                    try (Peer peer = ready(port, studentId)) {
                        barrier.countDown();
                        check(barrier.await(5, TimeUnit.SECONDS), "Concurrent candidates failed to reach the barrier");
                        Transcript transcript = new Transcript(studentId);
                        ExamResult result = finish(peer, peer.start(), transcript, selected);
                        verify(result, transcript, 0);
                        return result;
                    }
                });
            }
            List<Future<ExamResult>> futures = new ArrayList<>();
            for (Callable<ExamResult> candidate : candidates) futures.add(pool.submit(candidate));
            Set<String> ids = new HashSet<>();
            Set<String> students = new HashSet<>();
            for (Future<ExamResult> future : futures) {
                ExamResult result = future.get(12, TimeUnit.SECONDS);
                ids.add(result.attemptId());
                students.add(result.student().id());
            }
            check(ids.size() == 3 && students.size() == 3, "Concurrent session data overlapped");
        } finally {
            pool.shutdownNow();
            check(pool.awaitTermination(5, TimeUnit.SECONDS), "Candidate test workers failed to stop");
        }
    }

    private static void malformed(int port) throws Exception {
        for (int count : new int[] {-1, Wire.MAX_FIELDS + 1}) {
            try (Peer peer = new Peer(port)) {
                peer.output.writeUTF("CMD_PING");
                peer.output.writeLong(1L);
                peer.output.writeInt(count);
                peer.output.flush();
                boolean rejected = false;
                try {
                    Message response = peer.next();
                    rejected = response.type().equals("ERROR");
                } catch (EOFException | SocketException expected) {
                    rejected = true;
                }
                check(rejected, "Malformed field count was accepted: " + count);
            }
        }
        for (int kind = 0; kind < 3; kind++) {
            try (Peer peer = new Peer(port)) {
                peer.output.writeUTF(kind == 0 ? "invalid-type" : "CMD_PING");
                peer.output.writeLong(kind == 1 ? -1L : 1L);
                peer.output.writeInt(kind == 2 ? 1 : 0);
                if (kind == 2) peer.output.writeUTF("X".repeat(Wire.MAX_TEXT + 1));
                peer.output.flush();
                boolean rejected = false;
                try { rejected = peer.next().type().equals("ERROR"); }
                catch (EOFException | SocketException expected) { rejected = true; }
                check(rejected, "Malformed message type, request id or text length was accepted: " + kind);
            }
        }
        try (Peer peer = new Peer(port)) {
            Wire.write(peer.output, Message.of("CMD_HELLO", 0));
            error(peer.next(), "Client used reserved server-event request id zero");
            peer.hello();
        }
        hello(port);
    }

    private static void silentHelloTimeout(ExamServer server, int port) throws Exception {
        await(() -> server.connectedCount() == 0, Duration.ofSeconds(4), "Earlier peers did not clean up");
        try (Socket silent = new Socket()) {
            silent.setSoTimeout(8_000);
            silent.connect(new InetSocketAddress("127.0.0.1", port), 1_000);
            await(() -> server.connectedCount() == 1, Duration.ofSeconds(2), "Silent socket was not accepted");
            await(() -> server.connectedCount() == 0, Duration.ofSeconds(7), "Server retained a socket that never sent HELLO");
            check(silent.getInputStream().read() == -1, "Expired pre-HELLO socket did not receive server close");
        }
    }

    private static void disconnect(ExamServer server, int port) throws Exception {
        await(() -> server.activeCount() == 0, Duration.ofSeconds(4), "Earlier sessions did not clean up");
        Peer peer = ready(port, "N24DTCN920");
        try {
            peer.start();
            await(() -> server.activeCount() == 1, Duration.ofSeconds(2), "Active session was not counted");
        } finally {
            peer.close();
        }
        await(() -> server.activeCount() == 0, Duration.ofSeconds(4), "Disconnected exam remains active");
        await(() -> server.connectedCount() == 0, Duration.ofSeconds(4), "Disconnected socket remains registered");
        hello(port);
    }

    private static void duplicateActiveStudent(ExamServer server, int port) throws Exception {
        await(() -> server.activeCount() == 0, Duration.ofSeconds(4), "Earlier sessions did not clean up");
        try (Peer first = ready(port, "N24DTCN940"); Peer second = ready(port, "N24DTCN940")) {
            QuestionEvent q1 = first.start();
            check(q1.number() == 1 && server.activeCount() == 1, "First session did not start");
            error(second.request("CMD_START_EXAM"), "Second concurrent session for same student was allowed");
            check(server.activeCount() == 1, "Rejected duplicate attempt changed active session count");
            first.close();
            await(() -> server.activeCount() == 0, Duration.ofSeconds(4), "First session did not release student lock");
            QuestionEvent retried = second.start();
            check(retried.number() == 1 && server.activeCount() == 1, "Student could not start after previous attempt ended");
        }
        await(() -> server.activeCount() == 0, Duration.ofSeconds(4), "Duplicate-student test did not clean up");
    }

    private static void unknown(int port) throws Exception {
        try (Peer peer = new Peer(port)) {
            peer.hello();
            error(peer.request("CMD_NOT_SUPPORTED"), "Unknown command accepted");
            Message pong = peer.request("CMD_PING");
            check(pong.type().equals("OK") && pong.field(0).equals("PONG"), "Unknown command broke connection");
        }
    }

    private static void demoCleanup(ExamServer server, int port) throws Exception {
        await(() -> server.connectedCount() == 0, Duration.ofSeconds(4), "Earlier peers did not clean up");
        try (Peer peer = ready(port, "N24DTCN930")) {
            Object handler = handler(server);
            Transcript transcript = new Transcript("N24DTCN930");
            finish(peer, peer.start(), transcript, "A");
            Object repository = value(handler, "repository");
            synchronized (handler) {
                check(((Map<?, ?>) value(repository, "answers")).isEmpty(), "DEMO retains finished per-answer state");
                check(((ScheduledThreadPoolExecutor) value(server, "timers")).getQueue().isEmpty(),
                        "Cancelled question timers remain queued after completion");
            }
            // The retained result remains available independently of temporary answers.
            check(server.results().stream().anyMatch(result -> result.attemptId().equals(transcript.attemptId)),
                    "DEMO cleanup removed a completed result");
        }
    }

    private static void delayedQuestion() throws Exception {
        try (ExamServer server = new ExamServer(0, true, 2, ignored -> {})) {
            server.start();
            try (Peer peer = ready(server.port(), "N24DTCN931")) {
                Object handler = handler(server);
                DataOutputStream original = (DataOutputStream) value(handler, "output");
                OutputStream delayed = new OutputStream() {
                    private boolean first = true;
                    @Override public void write(int b) throws IOException { original.write(b); }
                    @Override public void write(byte[] bytes, int start, int length) throws IOException { original.write(bytes, start, length); }
                    @Override public void flush() throws IOException {
                        if (first) {
                            first = false;
                            try { Thread.sleep(750); }
                            catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IOException(error); }
                        }
                        original.flush();
                    }
                };
                synchronized (handler) { field(handler, "output").set(handler, new DataOutputStream(delayed)); }
                QuestionEvent first = peer.start();
                QuestionEvent second = question(peer.next());
                check(second.number() == 2, "Delayed write damaged timeout progression");
                check(System.currentTimeMillis() - first.deadlineEpochMillis() < 500,
                        "Question transmission time was added to the server deadline");
            }
        }
    }

    private static void blockedWriterShutdown() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        ExamServer server = new ExamServer(0, true, 2, ignored -> {});
        try (server) {
            server.start();
            try (Peer peer = new Peer(server.port())) {
                peer.hello();
                peer.socket.setReceiveBufferSize(1024);
                Object handler = handler(server);
                Socket remote = (Socket) value(handler, "socket");
                remote.setSendBufferSize(1024);
                DataOutputStream output = (DataOutputStream) value(handler, "output");
                Message large = new Message("OK", 0, java.util.Collections.nCopies(Wire.MAX_FIELDS, "X".repeat(Wire.MAX_TEXT)));
                CountDownLatch entered = new CountDownLatch(1);
                Future<?> writer = pool.submit(() -> {
                    synchronized (handler) {
                        entered.countDown();
                        try { Wire.write(output, large); }
                        catch (IOException expected) { /* Shutdown must break this blocked socket write. */ }
                    }
                });
                check(entered.await(2, TimeUnit.SECONDS), "Writer did not acquire the session lock");
                Thread.sleep(100);
                check(!writer.isDone(), "Test did not establish socket backpressure");
                Future<?> stopped = pool.submit(server::close);
                stopped.get(3, TimeUnit.SECONDS);
                writer.get(3, TimeUnit.SECONDS);
                check(remote.isClosed() && server.connectedCount() == 0, "Shutdown left a socket/session open");
            }
        } finally {
            pool.shutdownNow();
            check(pool.awaitTermination(4, TimeUnit.SECONDS), "Shutdown test workers did not stop");
        }
    }

    private static Object handler(ExamServer server) throws Exception {
        Map<?, ?> clients = (Map<?, ?>) value(server, "clients");
        check(clients.size() == 1, "Expected exactly one isolated candidate");
        return clients.values().iterator().next();
    }

    private static Field field(Object target, String name) throws Exception {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Object value(Object target, String name) throws Exception { return field(target, name).get(target); }

    private static void jdbcFailures() throws Exception {
        JdbcDouble good = new JdbcDouble();
        check(good.answer() == null && good.commits == 1 && good.rollbacks == 0 && good.resets == 1,
                "Successful answer did not commit and restore auto-commit");
        check(good.statementsClosed == 2, "Successful answer leaked statements");

        JdbcDouble failedUpdate = new JdbcDouble();
        failedUpdate.updateFailure = new SQLException("summary update failed");
        check(failedUpdate.answer() == failedUpdate.updateFailure && failedUpdate.commits == 0 && failedUpdate.rollbacks == 1
                        && failedUpdate.resets == 1 && failedUpdate.statementsClosed == 2,
                "SQL failure was not rolled back or statements were leaked");

        JdbcDouble failedRollback = new JdbcDouble();
        failedRollback.updateFailure = new SQLException("summary update failed");
        failedRollback.rollbackFailure = new SQLException("rollback failed");
        Throwable rollbackError = failedRollback.answer();
        check(rollbackError == failedRollback.updateFailure && failedRollback.closed && failedRollback.resets == 0,
                "Failed rollback restored auto-commit and could implicitly commit partial work");
        check(List.of(rollbackError.getSuppressed()).contains(failedRollback.rollbackFailure), "Rollback failure was lost");

        JdbcDouble failedReset = new JdbcDouble();
        failedReset.updateFailure = new SQLException("summary update failed");
        failedReset.resetFailure = new SQLException("auto-commit reset failed");
        Throwable resetError = failedReset.answer();
        check(resetError == failedReset.updateFailure && failedReset.closed
                        && List.of(resetError.getSuppressed()).contains(failedReset.resetFailure),
                "Reset failure replaced the operation error or kept an unsafe connection open");

        JdbcDouble resetAfterCommit = new JdbcDouble();
        resetAfterCommit.resetFailure = new SQLException("auto-commit reset failed");
        check(resetAfterCommit.answer() == resetAfterCommit.resetFailure && !resetAfterCommit.closed
                        && resetAfterCommit.commits == 1,
                "Post-commit reset failure closed the connection before reconciliation");
        check(resetAfterCommit.interrupt() == resetAfterCommit.resetFailure && !resetAfterCommit.closed
                        && resetAfterCommit.commits == 2 && resetAfterCommit.updates == 3,
                "A committed operation could not be marked interrupted after auto-commit reset failed");

        JdbcDouble failedTimeout = new JdbcDouble();
        failedTimeout.timeoutFailure = new SQLException("query timeout unsupported");
        check(failedTimeout.answer() == failedTimeout.timeoutFailure && failedTimeout.statementsClosed == 1
                        && failedTimeout.rollbacks == 1,
                "Query timeout setup leaked its prepared statement");

        JdbcDouble unchecked = new JdbcDouble();
        unchecked.updateFailure = new IllegalStateException("unexpected mapping failure");
        check(unchecked.answer() == unchecked.updateFailure && unchecked.rollbacks == 1 && unchecked.commits == 0,
                "Unchecked transaction failure allowed partial work to commit");

        JdbcDouble tooFewQuestions = new JdbcDouble();
        tooFewQuestions.questionCount = 9;
        Throwable countError = tooFewQuestions.verifySchema();
        check(countError instanceof SQLException sql && "QUESTION_COUNT".equals(sql.getSQLState())
                        && tooFewQuestions.statementsClosed == 5,
                "Schema verification accepted fewer than 10 active questions or leaked statements");

        JdbcDouble enoughQuestions = new JdbcDouble();
        enoughQuestions.questionCount = 30;
        check(enoughQuestions.verifySchema() == null && enoughQuestions.statementsClosed == 5,
                "Schema verification failed with 30 active questions or leaked statements");
    }

    /** JDBC fault injection only; never loads a driver or connects to SQL Server. */
    private static final class JdbcDouble {
        private Throwable updateFailure;
        private SQLException rollbackFailure;
        private SQLException resetFailure;
        private SQLException timeoutFailure;
        private int questionCount = 30;
        private int updates, commits, rollbacks, resets, statementsClosed;
        private boolean closed;
        private Object repository;
        private Throwable verifySchema() throws Exception {
            Connection connection = (Connection) Proxy.newProxyInstance(IntegrationTest.class.getClassLoader(),
                    new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                        if (method.getName().equals("prepareStatement")) return queryStatement((String) args[0]);
                        if (method.getName().equals("close")) { closed = true; return null; }
                        throw new UnsupportedOperationException(method.getName());
                    });
            Class<?> type = Class.forName("vn.nhom9.quiz.server.SqlRepository");
            Constructor<?> constructor = type.getDeclaredConstructor(Connection.class);
            constructor.setAccessible(true);
            repository = constructor.newInstance(connection);
            Method verify = type.getDeclaredMethod("verifySchema");
            verify.setAccessible(true);
            try { verify.invoke(repository); return null; }
            catch (InvocationTargetException error) { return error.getCause(); }
        }
        private PreparedStatement queryStatement(String sql) {
            return (PreparedStatement) Proxy.newProxyInstance(IntegrationTest.class.getClassLoader(),
                    new Class<?>[] {PreparedStatement.class}, (proxy, method, args) -> {
                        if (method.getName().equals("setQueryTimeout")) return null;
                        if (method.getName().equals("executeQuery")) return resultSet(sql.contains("COUNT(*)"));
                        if (method.getName().equals("close")) { statementsClosed++; return null; }
                        throw new UnsupportedOperationException(method.getName());
                    });
        }
        private java.sql.ResultSet resultSet(boolean countQuery) {
            final boolean[] moved = {false};
            return (java.sql.ResultSet) Proxy.newProxyInstance(IntegrationTest.class.getClassLoader(),
                    new Class<?>[] {java.sql.ResultSet.class}, (proxy, method, args) -> {
                        if (method.getName().equals("next")) {
                            if (countQuery && !moved[0]) { moved[0] = true; return true; }
                            return false;
                        }
                        if (method.getName().equals("getInt")) return questionCount;
                        if (method.getName().equals("close")) return null;
                        throw new UnsupportedOperationException(method.getName());
                    });
        }
        private Throwable answer() throws Exception {
            Connection connection = (Connection) Proxy.newProxyInstance(IntegrationTest.class.getClassLoader(),
                    new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "prepareStatement": return statement();
                            case "setAutoCommit": if (Boolean.TRUE.equals(args[0])) { resets++; if (resetFailure != null) throw resetFailure; } return null;
                            case "commit": commits++; return null;
                            case "rollback": rollbacks++; if (rollbackFailure != null) throw rollbackFailure; return null;
                            case "close": closed = true; return null;
                            default: throw new UnsupportedOperationException(method.getName());
                        }
                    });
            Class<?> type = Class.forName("vn.nhom9.quiz.server.SqlRepository");
            Constructor<?> constructor = type.getDeclaredConstructor(Connection.class);
            constructor.setAccessible(true);
            repository = constructor.newInstance(connection);
            Method answer = type.getDeclaredMethod("answer", String.class, int.class, String.class, boolean.class, boolean.class, long.class);
            answer.setAccessible(true);
            try { answer.invoke(repository, "test-attempt", 1, "A", true, false, 1L); return null; }
            catch (InvocationTargetException error) { return error.getCause(); }
        }
        private Throwable interrupt() throws Exception {
            Method method = repository.getClass().getDeclaredMethod("interrupt", String.class, long.class);
            method.setAccessible(true);
            try { method.invoke(repository, "test-attempt", 2L); return null; }
            catch (InvocationTargetException error) { return error.getCause(); }
        }
        private PreparedStatement statement() {
            return (PreparedStatement) Proxy.newProxyInstance(IntegrationTest.class.getClassLoader(),
                    new Class<?>[] {PreparedStatement.class}, (proxy, method, args) -> {
                        if (method.getName().equals("setQueryTimeout") && timeoutFailure != null) throw timeoutFailure;
                        if (method.getName().equals("executeUpdate")) {
                            if (++updates == 2 && updateFailure != null) throw updateFailure;
                            return 1;
                        }
                        if (method.getName().equals("close")) { statementsClosed++; return null; }
                        if (method.getName().startsWith("set")) return null;
                        throw new UnsupportedOperationException(method.getName());
                    });
        }
    }

    private static Peer ready(int port, String studentId) throws Exception {
        Peer peer = new Peer(port);
        try {
            peer.hello();
            peer.configure();
            peer.student(studentId);
            return peer;
        } catch (Throwable problem) {
            peer.close();
            throw problem;
        }
    }

    private static ExamResult finish(Peer peer, QuestionEvent first, Transcript transcript, String selections)
            throws Exception {
        QuestionEvent current = first;
        for (;;) {
            String selection = selections.isEmpty() ? "" : "" + selections.charAt((current.number() - 1) % selections.length());
            transcript.record(current, selection);
            Message next = peer.answer(current, selection);
            if (next.type().equals("CMD_RESULT")) return Wire.result(next);
            QuestionEvent following = question(next);
            check(following.number() == current.number() + 1, "Question number skipped or repeated");
            check(following.attemptId().equals(current.attemptId()), "Attempt id changed during an exam");
            current = following;
        }
    }

    private static QuestionEvent question(Message message) {
        check(message.type().equals("CMD_QUESTION"), "Expected a question, got " + describe(message));
        check(message.fields().size() == 11, "Question frame has unexpected extra fields / possible answer key");
        QuestionEvent question = Wire.question(message);
        check(question.number() >= 1 && question.number() <= 10 && question.total() == 10, "Invalid exam size");
        check(question.durationSeconds() == 2, "Server ignored the configured test question duration");
        check(question.question().id() > 0 && !question.question().text().isBlank(), "Empty question");
        check(question.question().options().size() == 4, "Question must have four options");
        check(question.question().options().stream().noneMatch(String::isBlank), "Blank option");
        check(question.deadlineEpochMillis() > System.currentTimeMillis() - 300, "Question arrived already expired");
        return question;
    }

    private static void verify(ExamResult result, Transcript transcript, int skipped) {
        check(result.student().id().equals(transcript.studentId), "Result belongs to another student");
        check(result.storageMode().equals("DEMO"), "DEMO results must be explicitly labelled");
        check(result.total() == 10 && result.reviews().size() == 10, "Incomplete result");
        check(transcript.seen.size() == 10, "Exam did not send ten distinct question ids");
        check(result.attemptId().equals(transcript.attemptId), "Result belongs to another attempt");
        check(result.correct() + result.incorrect() + result.skipped() == 10, "Counts do not add up");
        check(result.skipped() == skipped, "Wrong skipped count: " + result.skipped() + ", expected " + skipped);
        check(Math.abs(result.score() - result.correct()) < 0.00001, "Score is not one point per correct answer");
        check(result.finishedAt() >= result.startedAt() && result.startedAt() > 0, "Invalid timestamps");
        int correct = 0;
        int incorrect = 0;
        for (int i = 0; i < 10; i++) {
            Review review = result.reviews().get(i);
            int number = i + 1;
            check(review.number() == number, "Reviews not in exam order");
            check(review.questionText().equals(transcript.texts.get(number)), "Question snapshot changed");
            check(review.selected().equals(transcript.selections.get(number)), "Stored answer differs from submitted answer");
            check(review.correctAnswer().matches("[A-D]"), "Invalid correct option in final review");
            boolean expected = !review.selected().isEmpty() && review.selected().equals(review.correctAnswer());
            check(review.correct() == expected, "Inconsistent grading in review " + number);
            if (expected) correct++;
            else if (!review.selected().isEmpty()) incorrect++;
        }
        check(correct == result.correct() && incorrect == result.incorrect(), "Summary differs from individual reviews");
        synchronized (attempts) {
            check(attempts.add(result.attemptId()), "Different completed exams reused an attempt id");
        }
    }

    private static void await(BooleanSupplier condition, Duration timeout, String failure) throws Exception {
        long until = System.nanoTime() + timeout.toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() >= until) throw new AssertionError(failure);
            Thread.sleep(15);
        }
    }

    private static void error(Message message, String failure) {
        check(message.type().equals("ERROR") && message.fields().size() >= 2, failure + ": " + describe(message));
        check(!message.field(1).isBlank(), "Error lacks a user-readable message");
    }

    private static String describe(Message message) {
        return message.type() + " (request " + message.requestId() + ", " + message.fields().size() + " fields)";
    }

    private static void check(boolean condition, String failure) {
        if (!condition) throw new AssertionError(failure);
    }

    private static void run(String name, CheckedRunnable test) {
        try {
            test.run();
            System.out.printf("PASS %02d %s%n", ++passed, name);
        } catch (Throwable error) {
            failed++;
            String failure = name + ": " + error;
            failures.add(failure);
            System.err.println("FAIL " + failure);
            error.printStackTrace(System.err);
        }
    }

    @FunctionalInterface
    private interface CheckedRunnable { void run() throws Exception; }

    private static final class Transcript {
        private final String studentId;
        private String attemptId;
        private final Set<Integer> seen = new HashSet<>();
        private final Map<Integer, String> texts = new HashMap<>();
        private final Map<Integer, String> selections = new HashMap<>();
        private Transcript(String studentId) { this.studentId = studentId; }
        private void record(QuestionEvent question, String selected) {
            if (attemptId == null) attemptId = question.attemptId();
            check(attemptId.equals(question.attemptId()), "Session changed its attempt");
            check(seen.add(question.question().id()), "Question repeated within an exam");
            check(texts.put(question.number(), question.question().text()) == null, "Duplicate question number");
            selections.put(question.number(), selected);
        }
    }

    private static final class Peer implements AutoCloseable {
        private final Socket socket = new Socket();
        private final DataInputStream input;
        private final DataOutputStream output;
        private long requestId;
        private Peer(int port) throws IOException {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 2000);
            socket.setSoTimeout(4000);
            socket.setTcpNoDelay(true);
            input = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            output = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
        }
        private Message request(String type, String... fields) throws IOException {
            long id = ++requestId;
            Wire.write(output, Message.of(type, id, fields));
            Message response = next();
            check(response.requestId() == id, "Expected response for " + type + "#" + id + ", got " + describe(response));
            return response;
        }
        private Message next() throws IOException { return Wire.read(input); }
        private void hello() throws IOException {
            Message hello = request("CMD_HELLO");
            check(hello.type().equals("OK") && hello.fields().size() >= 4, "Invalid HELLO response");
            check(hello.field(0).equals("SERVER") && hello.intField(1) == Wire.VERSION, "Protocol mismatch");
            check(hello.field(2).equals("ExamFlow") && hello.field(3).equals("DEMO"), "Wrong app/mode");
        }
        private void configure() throws IOException {
            Message response = request("CMD_SQL_CONFIG", "localhost", "1433", "QuizTcpNhom9", "demo", "demo", "true");
            check(response.type().equals("OK") && response.field(0).equals("DATABASE"), "Database stage failed");
            check(response.field(2).equals("DEMO"), "Demo configuration misrepresented as SQL Server");
        }
        private void student(String id) throws IOException {
            Message response = request("CMD_STUDENT_INFO", id, "Sinh viên " + id, "0901234567");
            check(response.type().equals("OK") && response.field(0).equals("STUDENT"), "Student registration failed");
            check(response.field(1).equals(id), "Student response mismatch");
        }
        private QuestionEvent start() throws IOException { return question(request("CMD_START_EXAM")); }
        private Message answer(QuestionEvent question, String selected) throws IOException {
            Message ack = request("CMD_SUBMIT_ANSWER", question.attemptId(), "" + question.question().id(), selected);
            check(ack.type().equals("CMD_ANSWER_ACK") && Boolean.parseBoolean(ack.field(0)),
                    "Valid answer was not accepted: " + describe(ack));
            Message event = next();
            check(event.requestId() == 0, "Next question/result must be a server event");
            return event;
        }
        @Override public void close() throws IOException { socket.close(); }
    }
}
