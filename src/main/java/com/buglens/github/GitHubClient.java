package com.buglens.github;

import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Minimal GitHub REST API client for reading a PR diff and posting one review
 * with inline comments. The token goes in the Authorization header, never in URLs.
 */
public class GitHubClient {

    private final RestClient http;

    public GitHubClient(RestClient.Builder builder, String baseUrl, String token) {
        this.http = builder
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + token)
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
                .defaultHeader("User-Agent", "buglens")
                .build();
    }

    public String fetchPullRequestDiff(String owner, String repo, int pullNumber) {
        String diff = http.get()
                .uri("/repos/{owner}/{repo}/pulls/{pullNumber}", owner, repo, pullNumber)
                .header("Accept", "application/vnd.github.diff")
                .retrieve()
                .body(String.class);
        return diff == null ? "" : diff;
    }

    public void postReview(String owner, String repo, int pullNumber,
                           String summaryBody, List<PrComment> comments) {
        Map<String, Object> body = Map.of(
                "event", "COMMENT",
                "body", summaryBody,
                "comments", comments);

        http.post()
                .uri("/repos/{owner}/{repo}/pulls/{pullNumber}/reviews", owner, repo, pullNumber)
                .header("Accept", "application/vnd.github+json")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }
}
