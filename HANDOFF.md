# BugLens handoff (Steps 1-4 done, 104 tests)

Run: `./mvnw test`. Optional LLM: `export GEMINI_API_KEY=...` then `POST /api/review/full`.

## Step 5: verify a suggested fix with JUnit
- `FixApplier`: replace line N of a file with `Finding.suggestion`; refuse if line N no longer equals `Finding.code` (stale diff).
- `TestRunner` interface + `MavenTestRunner` (ProcessBuilder `./mvnw -q test`, timeout, exit code 0 = pass).
- `FixVerificationService`: copy repo to a @TempDir, apply fix, run tests, return VERIFIED / FAILED / NOT_APPLIED.
- Tests: fake TestRunner; MavenTestRunner tested with `sh -c "exit 0"` / `"exit 1"`.

## Step 6: GitHub PR
- Run BugLens as a CLI step inside a PR workflow (`on: pull_request`), diff from `GET /repos/{o}/{r}/pulls/{n}` with `Accept: application/vnd.github.diff`.
- Post one review with inline comments (`POST /repos/{o}/{r}/pulls/{n}/reviews`, `comments[].path/line/side=RIGHT`) using `GITHUB_TOKEN`.
- Only LLM fixes with status VERIFIED get a "suggested fix"; others are plain comments. Tests use MockRestServiceServer.

## Step 7: Docker
- Multi-stage Dockerfile: `eclipse-temurin:21-jdk` build with `./mvnw -B package -DskipTests`, run on `eclipse-temurin:21-jre`, non-root user, `EXPOSE 8080`.
- CI job: `docker build .`

Rules: Ankit must be able to explain every line; no fake numbers in README/resume.
