# BugLens

AI-assisted code reviewer for Java pull requests. Java 21 + Spring Boot 3.5.

Built step by step (131 JUnit 5 tests passing):

- [x] Step 1: Spring Boot skeleton, health endpoint, GitHub Actions CI
- [x] Step 2: `DiffParserService` — parses a unified diff into files, hunks and line numbers
- [x] Step 3: `StaticAnalysisService` — 6 line-based rules (`String ==`, empty catch, `printStackTrace`, `System.out`, hard-coded secret, `BigDecimal(double)`) on added Java lines; `POST /api/review/static`
- [x] Step 4: `LlmReviewService` + `GeminiClient` (Gemini free tier). Keeps only line numbers that were really added, ignores non-JSON replies, max 5 findings per file; `POST /api/review/full`
- [x] Step 5: `FixApplier`, `TestRunner`, `MavenTestRunner`, `FixVerificationService` — copies repo to a temp directory, applies the suggested fix if line N still matches (stale-diff check), runs `./mvnw -q test` with a timeout and with GITHUB_TOKEN / GEMINI_API_KEY removed from its environment, returns `VERIFIED` / `FAILED` / `NOT_APPLIED`
- [x] Step 6: `GitHubClient`, `ReviewCommentFormatter`, `PrReviewService`, `PrReviewRunner`, and `.github/workflows/buglens-pr.yml` — posts one inline review where only `VERIFIED` LLM fixes get a GitHub `suggestion` block
- [x] Step 7: Multi-stage `Dockerfile` (JDK 21 build, JRE 21 non-root runtime) + CI `docker build .` job

## Run

```bash
./mvnw test             # run JUnit 5 tests
./mvnw spring-boot:run  # start on http://localhost:8080
```

Health check: `curl localhost:8080/actuator/health`

Parse or statically review a diff:

```bash
git diff > my.diff
curl -X POST "localhost:8080/api/diff/parse?javaOnly=true" \
     -H "Content-Type: text/plain" --data-binary @my.diff
curl -X POST localhost:8080/api/review/static \
     -H "Content-Type: text/plain" --data-binary @my.diff
```

## Layout

```
src/main/java/com/buglens/
  BugLensApplication.java   Spring Boot entry point
  analysis/                 static analysis service, code/comment helpers + 6 rules/
  diff/                     diff model (FileDiff, Hunk, DiffLine) + DiffParserService
  llm/                      GeminiClient, LlmClient interface + LlmReviewService
  verify/                   FixApplier, TestRunner, MavenTestRunner + FixVerificationService
  github/                   GitHubClient, ReviewCommentFormatter, PrReviewService + CLI runner
  web/                      REST controllers (DiffController, ReviewController) + error handler
src/test/java/com/buglens/  JUnit 5 tests
```

## LLM review (optional)

Get a free key at Google AI Studio, then:

```bash
export GEMINI_API_KEY=...        # never commit this
./mvnw spring-boot:run
curl -X POST localhost:8080/api/review/full -H "Content-Type: text/plain" --data-binary @my.diff
```

Without the key, `/api/review/static` still works and `/api/review/full` returns 503.
Tests never call external APIs (`MockRestServiceServer` + fake `LlmClient` / `TestRunner`).

## GitHub PR workflow

`.github/workflows/buglens-pr.yml` runs on `pull_request` events using `GITHUB_TOKEN` (and optional `GEMINI_API_KEY`).
It fetches the PR diff, runs static rules and optional LLM review, verifies LLM fixes in a temp copy of the repo, and posts one review with inline comments (`side=RIGHT`). Only `VERIFIED` LLM fixes get a GitHub ```` ```suggestion ```` block.

## Docker

```bash
docker build -t buglens .
docker run -p 8080:8080 -e GEMINI_API_KEY=... buglens
```
