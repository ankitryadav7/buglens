package com.buglens.github;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * CLI entry point used by GitHub Actions on pull requests.
 * Runs only when buglens.github.pr-review-enabled=true (and GITHUB_TOKEN is set).
 */
@Component
@ConditionalOnProperty(name = "buglens.github.pr-review-enabled", havingValue = "true")
public class PrReviewRunner implements ApplicationRunner {

    private final PrReviewService prReviewService;
    private final String repository;
    private final int pullNumber;
    private final String repoPath;

    public PrReviewRunner(PrReviewService prReviewService,
                          @Value("${buglens.github.repository:}") String repository,
                          @Value("${buglens.github.pr-number:0}") int pullNumber,
                          @Value("${buglens.github.repo-path:.}") String repoPath) {
        this.prReviewService = prReviewService;
        this.repository = repository;
        this.pullNumber = pullNumber;
        this.repoPath = repoPath;
    }

    @Override
    public void run(ApplicationArguments args) {
        String[] parts = repository.split("/", 2);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank() || pullNumber < 1) {
            throw new IllegalStateException(
                    "Set GITHUB_REPOSITORY=owner/repo and GITHUB_PR_NUMBER=<number> to run PR review.");
        }
        prReviewService.reviewPullRequest(parts[0], parts[1], pullNumber, Path.of(repoPath));
    }
}
