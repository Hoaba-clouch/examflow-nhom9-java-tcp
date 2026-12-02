# TCP integration tests

`IntegrationTest` starts a real Java TCP server on an ephemeral local port with an explicitly labelled **DEMO / in-memory** repository. These tests do **not** verify SQL Server persistence or SQL credentials.

Compile the application and this source with Java 17 or later, then run:

```powershell
java -cp ".build/classes;.build/tests" vn.nhom9.quiz.tests.IntegrationTest
```

The 14 suites cover protocol handshake/version; stage and input validation/retry; ten unique questions and internally consistent grading; retake; duplicate/stale answers; automatic server timeout; three simultaneous candidates; malformed envelopes; disconnect cleanup; unknown commands followed by a valid request; DEMO detail cleanup; deadlines despite delayed outbound writes; shutdown despite blocked socket writes; and fault-injected JDBC transaction/statement cleanup. JDBC failure tests use Java proxies, not a real SQL Server. A short question duration is used only inside the tests. The ordinary application remains configured for 30 seconds.

Failures print a stack trace and cause a non-zero exit through `AssertionError`. All reads and candidate futures have finite timeouts.
