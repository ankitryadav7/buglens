package com.buglens.github;

import com.buglens.analysis.Finding;
import com.buglens.llm.LlmReviewService;
import com.buglens.verify.VerificationResult;
import com.buglens.verify.VerificationStatus;

/**
 * Turns BugLens findings into GitHub inline PR comments.
 *
 * Only LLM fixes whose JUnit verification returned VERIFIED get a GitHub
 * ```suggestion block. Unverified LLM fixes and prose static-rule hints are
 * posted as plain comments so BugLens never suggests broken code.
 */
public class ReviewCommentFormatter {

    public PrComment toPrComment(Finding staticFinding) {
        StringBuilder body = new StringBuilder();
        body.append("**[").append(staticFinding.severity()).append("] ")
                .append(staticFinding.ruleId()).append("** — ")
                .append(staticFinding.message());
        if (staticFinding.suggestion() != null && !staticFinding.suggestion().isBlank()) {
            body.append("\n\nHint: ").append(staticFinding.suggestion());
        }
        return new PrComment(staticFinding.path(), staticFinding.line(), "RIGHT", body.toString());
    }

    public PrComment toPrComment(VerificationResult result) {
        Finding finding = result.finding();
        StringBuilder body = new StringBuilder();
        body.append("**[").append(finding.severity()).append("] ")
                .append(finding.ruleId()).append("** — ")
                .append(finding.message());

        if (isVerifiedLlmFix(result)) {
            body.append("\n\nVerified fix (JUnit tests passed):\n")
                    .append("```suggestion\n")
                    .append(finding.suggestion())
                    .append("\n```");
        } else {
            body.append("\n\nFix not auto-suggested (")
                    .append(result.status())
                    .append(": ")
                    .append(result.detail())
                    .append(").");
        }
        return new PrComment(finding.path(), finding.line(), "RIGHT", body.toString());
    }

    public static boolean isVerifiedLlmFix(VerificationResult result) {
        if (result == null || result.finding() == null) {
            return false;
        }
        Finding finding = result.finding();
        return result.status() == VerificationStatus.VERIFIED
                && LlmReviewService.RULE_ID.equals(finding.ruleId())
                && finding.suggestion() != null
                && !finding.suggestion().isBlank();
    }
}
