package com.buglens.github;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.buglens.analysis.Finding;
import com.buglens.analysis.Severity;
import com.buglens.llm.LlmReviewService;
import com.buglens.verify.VerificationResult;
import com.buglens.verify.VerificationStatus;

class ReviewCommentFormatterTest {

    private final ReviewCommentFormatter formatter = new ReviewCommentFormatter();

    @Test
    void verifiedLlmFixGetsSuggestionBlock() {
        Finding finding = new Finding(LlmReviewService.RULE_ID, Severity.ERROR,
                "src/Calc.java", 4, "Subtracts instead of adding.",
                "return a + b;", "return a - b;");
        VerificationResult result = new VerificationResult(
                finding, VerificationStatus.VERIFIED, "Tests passed (exit code 0)");

        PrComment comment = formatter.toPrComment(result);

        assertThat(comment.path()).isEqualTo("src/Calc.java");
        assertThat(comment.line()).isEqualTo(4);
        assertThat(comment.side()).isEqualTo("RIGHT");
        assertThat(comment.body()).contains("```suggestion\nreturn a + b;\n```");
    }

    @Test
    void failedLlmFixIsPlainCommentWithoutSuggestionBlock() {
        Finding finding = new Finding(LlmReviewService.RULE_ID, Severity.WARNING,
                "src/Calc.java", 4, "Possible bug.",
                "return 0;", "return a - b;");
        VerificationResult result = new VerificationResult(
                finding, VerificationStatus.FAILED, "Tests failed (exit code 1)");

        PrComment comment = formatter.toPrComment(result);

        assertThat(comment.body()).doesNotContain("```suggestion");
        assertThat(comment.body()).contains("FAILED").contains("exit code 1");
    }

    @Test
    void notAppliedLlmFixIsPlainComment() {
        Finding finding = new Finding(LlmReviewService.RULE_ID, Severity.WARNING,
                "src/Calc.java", 4, "Possible bug.",
                "return a + b;", "return a - b;");
        VerificationResult result = new VerificationResult(
                finding, VerificationStatus.NOT_APPLIED, "Stale diff");

        PrComment comment = formatter.toPrComment(result);

        assertThat(comment.body()).doesNotContain("```suggestion");
        assertThat(comment.body()).contains("NOT_APPLIED").contains("Stale diff");
    }

    @Test
    void staticFindingNeverGetsSuggestionBlock() {
        Finding staticFinding = new Finding("STRING_EQUALS", Severity.ERROR,
                "src/App.java", 7, "Use equals.",
                "Use \"ok\".equals(s).", "if (s == \"ok\")");

        PrComment plain = formatter.toPrComment(staticFinding);
        PrComment fromResult = formatter.toPrComment(
                new VerificationResult(staticFinding, VerificationStatus.VERIFIED, "ok"));

        assertThat(plain.body()).doesNotContain("```suggestion").contains("STRING_EQUALS");
        assertThat(fromResult.body()).doesNotContain("```suggestion");
    }
}
