# Project workflow

- Preserve the Java17 Swing → TCP Server → SQL Server architecture and the10-question/30-second exam contract. Server deadlines and scoring are authoritative.
- For each change, review related state, failure paths, resource cleanup and UX. Fix concrete defects within scope; preserve the established Marlo-inspired layout, fonts and motion unless asked to redesign.
- Keep consecutive-question updates quiet: retain the exam heading, page, sidebar, clock and progress surfaces; animate only the question card (6px/160ms, no fade/scale/stagger). Reserve page/title entrances for a different screen or explicit replay.
- Run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts/build.ps1 -Test` after application changes. GUI checks need an interactive desktop; use only test-owned windows and keep the user's exam processes running.
- Add focused regressions for material bugs. Distinguish TCP DEMO tests, simulated JDBC failures and real SQL persistence tests. Never claim an unrun check passed.
- Inspect affected native screenshots when changing visual behavior. Keep animated text at native DPI and retain the nested-buffer protection in MotionRendering.
- Keep credentials, local course notes, downloaded libraries and generated build/release outputs out of Git. Preserve bundled font licenses. Use scripts/setup-jdbc.ps1 for optional SQL dependencies.
- Before publishing, verify a clean checkout builds and review the staged files. Report tested behavior and remaining limits honestly.
