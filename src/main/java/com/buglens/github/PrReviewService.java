package com.buglens.github;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.buglens.analysis.Finding;
import com.buglens.analysis.StaticAnalysisService;
import com.buglens.diff.DiffParserService;
import com.buglens.diff.FileDiff;
import com.buglens.llm.LlmReviewService;
import com.buglens.verify.FixVerificationService;
import com.buglens.verify.VerificationResult;
import com.buglens.verify.VerificationStatus;

/**
 * End-to-end PR review flow:
 * fetch PR diff -> parse -> static rules -> optional LLM review ->
 * verify LLM fixes with JUnit -> post one GitHub review with inline comments.
 */
public class PrReviewService {

    /** Each verification runs the whole test suite, so cap it to keep CI time sane. */
    static final int MAX_VERIFICATIONS = 5;

    private final GitHubClient gitHub;
    private final DiffParserService diffParser;
    private final StaticAnalysisService staticAnalysis;
    private final LlmReviewService llmReview; // nullable when GEMINI_API_KEY is not set
    private final FixVerificationService verifier;
    private final ReviewCommentFormatter formatter;

    public PrReviewService(GitHubClient gitHub,
                           DiffParserService diffParser,
                           StaticAnalysisService staticAnalysis,
                           LlmReviewService llmReview,
                           FixVerificationService verifier,
                           ReviewCommentFormatter formatter) {
        this.gitHub = gitHub;
        this.diffParser = diffParser;
        this.staticAnalysis = staticAnalysis;
        this.llmReview = llmReview;
        this.verifier = verifier;
        this.formatter = formatter;
    }

    public int reviewPullRequest(String owner, String repo, int pullNumber, Path repoRoot) {
        String diff = gitHub.fetchPullRequestDiff(owner, repo, pullNumber);
        List<FileDiff> files = diffParser.parse(diff);

        List<PrComment> comments = new ArrayList<>();
        int verifiedCount = 0;

        for (Finding finding : staticAnalysis.analyze(files)) {
            comments.add(formatter.toPrComment(finding));
        }

        if (llmReview != null) {
            int verificationsRun = 0;
            for (Finding finding : llmReview.review(files)) {
                VerificationResult result;
                if (verificationsRun < MAX_VERIFICATIONS) {
                    result = verifier.verify(repoRoot, finding);
                    verificationsRun++;
                } else {
                    result = new VerificationResult(finding, VerificationStatus.NOT_APPLIED,
                            "verification limit of " + MAX_VERIFICATIONS + " reached");
                }
                if (ReviewCommentFormatter.isVerifiedLlmFix(result)) {
                    verifiedCount++;
                }
                comments.add(formatter.toPrComment(result));
            }
        }

        String summary = buildSummary(comments.size(), verifiedCount);
        gitHub.postReview(owner, repo, pullNumber, summary, comments);
        return comments.size();
    }

    private static String buildSummary(int totalComments, int verifiedFixes) {
        if (totalComments == 0) {
            return "BugLens found no issues in this pull request.";
        }
        int plainComments = totalComments - verifiedFixes;
        return "BugLens posted %d comment(s): %d JUnit-verified fix(es), %d plain comment(s)."
                .formatted(totalComments, verifiedFixes, plainComments);
    }
}
