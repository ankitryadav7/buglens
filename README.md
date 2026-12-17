# BugLens

AI-assisted code reviewer for Java pull requests. Java 21 + Spring Boot 3.

Work in progress. Built step by step:

- [x] Step 1: Spring Boot skeleton, health endpoint, GitHub Actions CI
- [x] Step 2: `DiffParserService` — parses a unified diff into files, hunks and line numbers
- [x] Step 3: `StaticAnalysisService` — 6 line-based rules (String ==, empty catch, printStackTrace, System.out, hard-coded secret, BigDecimal(double)) on added Java lines; `POST /api/review/static`
- [x] Step 4: `LlmReviewService` + `GeminiClient` (Gemini free tier). Keeps only line numbers that were really added, ignores non-JSON replies, max 5 findings per file; `POST /api/review/full`
- [ ] Step 5: verify fix with JUnit before commenting
- [ ] Step 6: GitHub PR integration
- [ ] Step 7: Docker

## Run

```bash
./mvnw test             # run JUnit 5 tests
./mvnw spring-boot:run  # start on http://localhost:8080
```

Health check: `curl localhost:8080/actuator/health`

Parse a diff:

```bash
git diff > my.diff
curl -X POST "localhost:8080/api/diff/parse?javaOnly=true" \
     -H "Content-Type: text/plain" --data-binary @my.diff
```

## Layout

```
src/main/java/com/buglens/
  BugLensApplication.java   Spring Boot entry point
  analysis/                 static analysis service, code/comment helpers + 6 rules/
  diff/                     diff model (FileDiff, Hunk, DiffLine) + DiffParserService
  llm/                      GeminiClient, LlmClient interface + LlmReviewService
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
Tests never call the real API (MockRestServiceServer + a fake `LlmClient`).
