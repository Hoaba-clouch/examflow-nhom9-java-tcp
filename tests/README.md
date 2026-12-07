# TCP integration tests

## Incoming merge regressions — 6 December 2026

The default build test run now includes `ServerResponsiveChecks`: actual test-owned Server windows at 760×500, 1040×720 and 1320×880 in light/dark themes, integrated control/statistic bounds, scroll reachability and navigation entrances. Captures explicitly report when a window extends beyond the physical desktop. `QuestionTransitionChecks --layout` also checks the clock/progress beside the question at 1040×720 and reachable stacked content at 760×500, while retaining the exam page and scroll position on question replacement.

Focused TCP regressions can be run with `vn.nhom9.quiz.client.ClientConnectionChecks --pong-only`, `vn.nhom9.quiz.client.ClientUpgradeChecks --heartbeat-only` and `vn.nhom9.quiz.tests.UpgradeNetworkChecks --duplicate-student-only`. They check delivered PONG frames, the actual hidden Client window's liveness/pending-request state, and duplicate-student admission while an authoritative resumable attempt is detached. These use ephemeral TCP DEMO peers, not real SQL persistence. Run native Robot suites sequentially.

## Upgrade1.4

`scripts/build.ps1 -Test` also runs `vn.nhom9.quiz.server.BankCatalogChecks` (shared DEMO catalog + JDBC doubles), `UpgradeNetworkChecks` (real TCP DEMO: push notices, topics, retained attempts, writer backpressure, expiry/capacity and simulated repository cleanup failures), `UpgradeUiChecks` (headless filtering/CSV) and `vn.nhom9.quiz.client.ClientUpgradeChecks` (Swing over a test-owned TCP relay with dropped connections). Normal application launch stays at10questions/30seconds; some focused deadline tests override duration to finish deterministically.

Run `UpgradeUiChecks --native` separately on an interactive desktop for test-owned light/dark results, announcement and question-bank screenshots. Do not run native Robot suites concurrently. Default catalog/network/CSV tests do not verify real SQL persistence.

Real SQL checks are opt-in: `BankCatalogChecks --sql`, `SqlResumeChecks`, and `scripts/verify-sql.ps1`. They use Windows authentication and dedicated QA rows; real SQL prerequisites/migrations and each executed result are recorded in `docs/VERIFICATION.md`.

## Result review 1.4.2

After compiling the application and test sources, focused checks are available:

```powershell
java -cp ".build/classes;.build/tests" vn.nhom9.quiz.tests.ReviewProtocolChecks
java -cp ".build/classes;.build/tests" vn.nhom9.quiz.client.ReviewHandshakeChecks
java '-Djava.awt.headless=true' -cp ".build/classes;.build/tests" vn.nhom9.quiz.client.ResultReviewChecks --logic-only
java -cp ".build/classes;.build/tests" vn.nhom9.quiz.client.ResultReviewChecks --native-only
```

Protocol checks use actual TCP DEMO and an edited bank to verify immutable option snapshots, legacy/rich framing, malformed payloads, four answer states and completed-result recovery. Handshake checks use test-owned peers and hidden Swing windows, including a timed legacy fallback with no retry loop. Result UI fixtures verify states, filters, literal text, long-content wrapping and native light/dark screenshots at standard/minimum sizes; they are not SQL persistence evidence. Run native Robot suites sequentially and dispose only their test-owned windows.

For the animated bank editor, run `vn.nhom9.quiz.tests.BankModalChecks` on an interactive desktop. Its focused `--alpha-only` mode checks that a native snapshot composites once at half opacity; `--minimum-only` checks the 1040×720 editor using real mouse/keyboard input and a Save click in a private DEMO store. The default mode covers open/close motion, owner blocking/restoration, SQL-settings cancellation, reduced motion, native DPI and nested-buffer protection. No mode verifies real SQL persistence.

`vn.nhom9.quiz.tests.BankSurfaceChecks` checks actual native perimeter pixels after saving in a private DEMO store, rather than only checking `JSplitPane.getBorder()`. Use `--light-only` or `--dark-only` for a scoped run. To verify packaged output, compile this test separately and put only its output directory followed by `dist/ExamFlow-server-1.4.2.jar` on the runtime classpath; stale application classes earlier on the classpath can otherwise invalidate screenshots.

`IntegrationTest` starts a real Java TCP server on an ephemeral local port with an explicitly labelled **DEMO / in-memory** repository. These tests do **not** verify SQL Server persistence or SQL credentials.

Compile the application and this source with Java 17 or later, then run:

```powershell
java -cp ".build/classes;.build/tests" vn.nhom9.quiz.tests.IntegrationTest
```

The 14 suites cover protocol handshake/version; stage and input validation/retry; ten unique questions and internally consistent grading; retake; duplicate/stale answers; automatic server timeout; three simultaneous candidates; malformed envelopes; disconnect cleanup; unknown commands followed by a valid request; DEMO detail cleanup; deadlines despite delayed outbound writes; shutdown despite blocked socket writes; and fault-injected JDBC transaction/statement cleanup. JDBC failure tests use Java proxies, not a real SQL Server. A short question duration is used only inside the tests. The ordinary application remains configured for 30 seconds.

Failures print a stack trace and cause a non-zero exit through `AssertionError`. All reads and candidate futures have finite timeouts.
