package com.buglens.github;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import com.buglens.analysis.StaticAnalysisService;
import com.buglens.diff.DiffParserService;
import com.buglens.llm.LlmReviewService;
import com.buglens.verify.FixVerificationService;

/**
 * GitHub PR integration is active only when GITHUB_TOKEN is set.
 * Without a token, the web server and unit tests run normally with no GitHub dependency.
 */
@Configuration
@ConditionalOnExpression("!'${buglens.github.token:}'.isBlank()")
public class GitHubConfig {

    @Bean
    GitHubClient gitHubClient(RestClient.Builder builder,
                              @Value("${buglens.github.base-url}") String baseUrl,
                              @Value("${buglens.github.token}") String token) {
        return new GitHubClient(builder, baseUrl, token);
    }

    @Bean
    ReviewCommentFormatter reviewCommentFormatter() {
        return new ReviewCommentFormatter();
    }

    @Bean
    PrReviewService prReviewService(GitHubClient gitHub,
                                    DiffParserService diffParser,
                                    StaticAnalysisService staticAnalysis,
                                    ObjectProvider<LlmReviewService> llmReviewProvider,
                                    FixVerificationService verifier,
                                    ReviewCommentFormatter formatter) {
        return new PrReviewService(
                gitHub, diffParser, staticAnalysis, llmReviewProvider.getIfAvailable(), verifier, formatter);
    }
}
