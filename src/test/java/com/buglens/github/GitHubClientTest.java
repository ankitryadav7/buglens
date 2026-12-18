package com.buglens.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** No real network: MockRestServiceServer plays the GitHub REST API. */
class GitHubClientTest {

    private MockRestServiceServer server;
    private GitHubClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new GitHubClient(builder, "https://github.test", "test-token");
    }

    @Test
    void fetchesPullRequestDiffWithDiffAcceptHeader() {
        server.expect(requestTo("https://github.test/repos/ankit/demo/pulls/42"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer test-token"))
                .andExpect(header("Accept", "application/vnd.github.diff"))
                .andRespond(withSuccess("diff --git a/A.java b/A.java\n", MediaType.TEXT_PLAIN));

        String diff = client.fetchPullRequestDiff("ankit", "demo", 42);

        assertThat(diff).startsWith("diff --git a/A.java b/A.java");
        server.verify();
    }

    @Test
    void postsOneReviewWithInlineCommentsOnRightSide() {
        PrComment comment = new PrComment("src/App.java", 12, "RIGHT", "Looks buggy");
        server.expect(requestTo("https://github.test/repos/ankit/demo/pulls/42/reviews"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-token"))
                .andExpect(jsonPath("$.event").value("COMMENT"))
                .andExpect(jsonPath("$.body").value("Summary"))
                .andExpect(jsonPath("$.comments[0].path").value("src/App.java"))
                .andExpect(jsonPath("$.comments[0].line").value(12))
                .andExpect(jsonPath("$.comments[0].side").value("RIGHT"))
                .andExpect(jsonPath("$.comments[0].body").value("Looks buggy"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        client.postReview("ankit", "demo", 42, "Summary", List.of(comment));
        server.verify();
    }

    @Test
    void httpErrorIsThrown() {
        server.expect(requestTo("https://github.test/repos/ankit/demo/pulls/99"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> client.fetchPullRequestDiff("ankit", "demo", 99))
                .isInstanceOf(HttpClientErrorException.class);
    }
}
