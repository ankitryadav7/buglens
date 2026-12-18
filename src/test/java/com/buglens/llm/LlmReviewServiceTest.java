package com.buglens.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.buglens.analysis.Finding;
import com.buglens.analysis.Severity;
import com.buglens.diff.DiffParserService;
import com.buglens.diff.FileDiff;
import com.fasterxml.jackson.databind.ObjectMapper;

class LlmReviewServiceTest {

    private static final String DIFF = """
            diff --git a/src/main/java/Repo.java b/src/main/java/Repo.java
            --- a/src/main/java/Repo.java
            +++ b/src/main/java/Repo.java
            @@ -1,2 +1,4 @@
             class Repo {
            +    String find(Map<String, String> m, String k) { return m.get(k).trim(); }
            +    int size;
             }
            """;

    private final List<FileDiff> files = new DiffParserService().parse(DIFF);

    /** Fake LLM: records prompts and returns a canned reply. */
    private static class FakeLlm implements LlmClient {
        final List<String> prompts = new ArrayList<>();
        final String reply;

        FakeLlm(String reply) {
            this.reply = reply;
        }

        @Override
        public String complete(String prompt) {
            prompts.add(prompt);
            return reply;
        }
    }

    private List<Finding> reviewWith(String reply) {
        return new LlmReviewService(new FakeLlm(reply), new ObjectMapper()).review(files);
    }

    @Test
    void promptListsAddedLinesWithNumbers() {
        FakeLlm llm = new FakeLlm("[]");
        new LlmReviewService(llm, new ObjectMapper()).review(files);

        assertThat(llm.prompts).hasSize(1);
        assertThat(llm.prompts.get(0))
                .contains("src/main/java/Repo.java")
                .contains("2:     String find(")
                .contains("3:     int size;")
                .doesNotContain("1: class Repo"); // context line, not added
    }

    @Test
    void validReplyBecomesFinding() {
        List<Finding> findings = reviewWith("""
                [{"line": 2, "severity": "error",
                  "message": "m.get(k) can return null, then trim() throws NPE.",
                  "fix": "String v = m.get(k); return v == null ? null : v.trim();"}]
                """);

        assertThat(findings).singleElement().satisfies(f -> {
            assertThat(f.ruleId()).isEqualTo(LlmReviewService.RULE_ID);
            assertThat(f.severity()).isEqualTo(Severity.ERROR);
            assertThat(f.line()).isEqualTo(2);
            assertThat(f.suggestion()).contains("v == null");
            assertThat(f.code()).startsWith("String find(");
        });
    }

    @Test
    void inventedOrContextLineNumbersAreDropped() {
        List<Finding> findings = reviewWith("""
                [{"line": 1, "message": "context line, not added"},
                 {"line": 99, "message": "line does not exist"},
                 {"line": 3, "message": "real one"}]
                """);

        assertThat(findings).extracting(Finding::line).containsExactly(3);
    }

    @Test
    void markdownFencedJsonIsAccepted() {
        List<Finding> findings = reviewWith("""
                ```json
                [{"line": 3, "severity": "INFO", "message": "x"}]
                ```
                """);

        assertThat(findings).extracting(Finding::line, Finding::severity)
                .containsExactly(tuple(3, Severity.INFO));
    }

    @Test
    void garbageReplyGivesNoFindings() {
        assertThat(reviewWith("Sure! Here are some bugs I found...")).isEmpty();
        assertThat(reviewWith("{\"line\": 2}")).isEmpty(); // object, not array
        assertThat(reviewWith("")).isEmpty();
    }

    @Test
    void emptyMessageDuplicateAndUnknownSeverityHandled() {
        List<Finding> findings = reviewWith("""
                [{"line": 2, "message": ""},
                 {"line": 3, "severity": "CRITICAL", "message": "first"},
                 {"line": 3, "message": "duplicate"}]
                """);

        assertThat(findings).extracting(Finding::line, Finding::severity, Finding::message)
                .containsExactly(tuple(3, Severity.WARNING, "first"));
    }

    @Test
    void atMostFiveFindingsPerFile() {
        String many = "[" + "{\"line\": 2, \"message\": \"a\"},{\"line\": 3, \"message\": \"b\"},".repeat(5)
                + "{\"line\": 2, \"message\": \"c\"}]";
        // only 2 distinct added lines exist, so duplicates collapse to 2
        assertThat(reviewWith(many)).hasSize(2);
    }

    @Test
    void nonJavaFilesAreNotSentToTheModel() {
        FakeLlm llm = new FakeLlm("[]");
        List<FileDiff> md = new DiffParserService().parse("""
                diff --git a/README.md b/README.md
                --- a/README.md
                +++ b/README.md
                @@ -1 +1 @@
                -a
                +b
                """);
        new LlmReviewService(llm, new ObjectMapper()).review(md);

        assertThat(llm.prompts).isEmpty();
    }

    @Test
    void apiErrorSkipsFileInsteadOfFailingReview() {
        LlmClient failing = prompt -> {
            throw new IllegalStateException("429 Too Many Requests");
        };

        assertThat(new LlmReviewService(failing, new ObjectMapper()).review(files)).isEmpty();
    }
}
