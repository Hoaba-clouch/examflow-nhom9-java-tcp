package vn.nhom9.quiz.client;

import java.io.*;
import java.lang.reflect.Field;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import javax.swing.*;
import vn.nhom9.quiz.common.*;
import vn.nhom9.quiz.ui.Theme;

/** Hidden Swing windows and test-owned TCP peers; no Robot or real SQL Server. */
public final class ReviewHandshakeChecks {
    private static int passed;
    private ReviewHandshakeChecks() {}
    public static void main(String[] args) throws Exception {
        edt(() -> { Theme.install(); Theme.reducedMotion = true; return null; });
        try {
            handshake(Mode.RICH);
            handshake(Mode.LEGACY);
            handshake(Mode.REJECT);
            System.out.println("REVIEW HANDSHAKE CHECKS: " + passed + " passed (test TCP peers, hidden Swing windows; rejection timeout accelerated)");
        } finally { edt(() -> { Theme.reducedMotion = false; return null; }); }
    }

    private static void handshake(Mode mode) throws Exception {
        ClientWindow window = null;
        try (ScriptedPeer peer = new ScriptedPeer(mode)) {
            window = edt(() -> { ClientWindow w = new ClientWindow(); w.configureServer("127.0.0.1", peer.port()); member(w, "primary", JButton.class).doClick(0); return w; });
            ClientWindow w = window;
            check(peer.firstSeen.await(4, TimeUnit.SECONDS), mode + ": Client sends its first HELLO over TCP");
            check(peer.requests.get(0).type().equals("CMD_HELLO") && peer.requests.get(0).fields().equals(List.of("RESUME", "REVIEW_OPTIONS")),
                    mode + ": Client requests resume and option-text capabilities");
            javax.swing.Timer original = edt(() -> member(w, "handshakeTimer", javax.swing.Timer.class));
            check(original != null && edt(() -> original.isRunning() && !original.isRepeats() && original.getInitialDelay() == 8000),
                    mode + ": Initial handshake uses one finite 8000ms deadline");
            peer.releaseFirst.countDown();
            if (mode != Mode.RICH) {
                check(peer.secondSeen.await(4, TimeUnit.SECONDS), mode + ": Legacy rejection triggers one retry");
                Message retry = peer.requests.get(1);
                check(retry.type().equals("CMD_HELLO") && retry.fields().equals(List.of("RESUME"))
                        && retry.requestId() > peer.requests.get(0).requestId(), mode + ": Retry uses legacy RESUME with a fresh request id");
                check(edt(() -> member(w, "handshakeTimer", Object.class) == original && original.isRunning()),
                        mode + ": Fallback retains the original finite timer instead of granting another deadline");
                peer.releaseSecond.countDown();
            }
            if (mode == Mode.REJECT) {
                await("second HELLO rejection processed", 4000, () -> edt(() -> member(w, "pending", Map.class).isEmpty()
                        && member(w, "legacyReviewHandshake", Boolean.class)));
                check(edt(() -> !member(w, "connected", Boolean.class) && member(w, "handshakeTimer", Object.class) == original),
                        "REJECT: Second error does not mark a failed handshake connected");
                // Shorten this existing timer only after checking the real configured duration and identity.
                edt(() -> { original.setInitialDelay(120); original.restart(); return null; });
                await("bounded failure cleanup", 3000, () -> edt(() -> member(w, "handshakeTimer", Object.class) == null
                        && member(w, "connection", Object.class) == null));
                check(edt(() -> member(w, "screen", Object.class).toString().equals("CONNECT") && !member(w, "busy", Boolean.class)
                        && member(w, "heartbeatTimer", Object.class) == null && !original.isRunning()),
                        "REJECT: Existing deadline releases the socket, timer and busy state for manual retry");
                check(peer.ended.await(3, TimeUnit.SECONDS) && peer.requests.size() == 2,
                        "REJECT: Exactly two HELLO frames are sent; no endless capability loop remains");
            } else {
                await("database screen", 4000, () -> edt(() -> member(w, "screen", Object.class).toString().equals("DATABASE")));
                check(edt(() -> member(w, "connected", Boolean.class) && member(w, "handshakeTimer", Object.class) == null && !original.isRunning()),
                        mode + ": Accepted handshake enters DATABASE and stops its original timer");
                check(peer.requests.size() == (mode == Mode.RICH ? 1 : 2), mode + ": Accepted peer receives no extra HELLO retry");
            }
            edt(() -> { w.dispose(); return null; });
            await("disposed client transport", 3000, () -> peer.ended.getCount() == 0);
            check(edt(() -> !w.isDisplayable() && member(w, "connection", Object.class) == null
                    && member(w, "handshakeTimer", Object.class) == null && member(w, "heartbeatTimer", Object.class) == null),
                    mode + ": Test-owned hidden window and background lifecycle are disposed");
            peer.assertHealthy();
        } finally {
            if (window != null) { ClientWindow closing = window; edt(() -> { closing.dispose(); return null; }); }
        }
    }

    private enum Mode { RICH, LEGACY, REJECT }
    private static final class ScriptedPeer implements AutoCloseable {
        final Mode mode;
        final ServerSocket listener;
        final List<Message> requests = new CopyOnWriteArrayList<>();
        final CountDownLatch firstSeen = new CountDownLatch(1), secondSeen = new CountDownLatch(1);
        final CountDownLatch releaseFirst = new CountDownLatch(1), releaseSecond = new CountDownLatch(1), ended = new CountDownLatch(1);
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        volatile Socket socket; volatile boolean closing;
        final Thread worker;
        ScriptedPeer(Mode mode) throws IOException {
            this.mode = mode; listener = new ServerSocket(0, 1, InetAddress.getLoopbackAddress()); listener.setSoTimeout(5000);
            worker = new Thread(this::serve, "review-handshake-test-" + mode); worker.setDaemon(true); worker.start();
        }
        int port() { return listener.getLocalPort(); }
        private void serve() {
            try (Socket accepted = listener.accept()) {
                socket = accepted; accepted.setSoTimeout(5000);
                DataInputStream input = new DataInputStream(new BufferedInputStream(accepted.getInputStream()));
                DataOutputStream output = new DataOutputStream(new BufferedOutputStream(accepted.getOutputStream()));
                Message first = Wire.read(input); requests.add(first); firstSeen.countDown();
                if (!releaseFirst.await(4, TimeUnit.SECONDS)) throw new AssertionError("First response was not released");
                if (mode == Mode.RICH) accept(output, first);
                else {
                    reject(output, first); Message second = Wire.read(input); requests.add(second); secondSeen.countDown();
                    if (!releaseSecond.await(4, TimeUnit.SECONDS)) throw new AssertionError("Second response was not released");
                    if (mode == Mode.LEGACY) accept(output, second); else reject(output, second);
                }
                while (!closing) {
                    Message next = Wire.read(input); requests.add(next);
                    if (next.type().equals("CMD_QUIT")) break;
                    if (next.type().equals("CMD_PING")) Wire.write(output, Message.of("OK", next.requestId(), "PONG"));
                }
            } catch (EOFException | SocketException expected) {
                // EOF is the assertion target for bounded rejection/disposal.
            } catch (Throwable error) { if (!closing) failure.set(error); }
            finally { ended.countDown(); }
        }
        private void accept(DataOutputStream output, Message request) throws IOException {
            Wire.write(output, Message.of("OK", request.requestId(), "SERVER", "1", "ExamFlow", "DEMO"));
        }
        private void reject(DataOutputStream output, Message request) throws IOException {
            Wire.write(output, Message.of("ERROR", request.requestId(), "INVALID_INPUT", "Số trường dữ liệu không đúng giao thức."));
        }
        void assertHealthy() { if (failure.get() != null) throw new AssertionError("Test TCP peer failed", failure.get()); }
        @Override public void close() throws Exception {
            closing = true; releaseFirst.countDown(); releaseSecond.countDown(); listener.close();
            Socket accepted = socket; if (accepted != null) accepted.close(); worker.join(1500);
            if (worker.isAlive()) throw new AssertionError("Test TCP peer worker did not stop");
        }
    }
    private static <T> T member(Object owner, String name, Class<T> type) throws Exception {
        Field field = owner.getClass().getDeclaredField(name); field.setAccessible(true); return type.cast(field.get(owner));
    }
    private static <T> T edt(Callable<T> action) throws Exception {
        if (SwingUtilities.isEventDispatchThread()) return action.call();
        AtomicReference<T> value = new AtomicReference<>(); AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> { try { value.set(action.call()); } catch (Throwable error) { failure.set(error); } });
        if (failure.get() != null) throw new Exception(failure.get()); return value.get();
    }
    private static void await(String label, long milliseconds, Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(milliseconds);
        while (!condition.call()) { if (System.nanoTime() >= deadline) throw new AssertionError("Timed out: " + label); Thread.sleep(15); }
    }
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message); System.out.println("PASS REVIEW HELLO " + (++passed) + ": " + message);
    }
}
