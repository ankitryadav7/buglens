package com.buglens.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.buglens.analysis.StaticAnalysisService;
import com.buglens.analysis.rules.SystemOutRule;
import com.buglens.diff.DiffParserService;
import com.buglens.llm.LlmClient;
import com.buglens.llm.LlmReviewService;
import com.buglens.verify.FixApplier;
import com.buglens.verify.FixVerificationService;
import com.buglens.verify.TestRunner;
import com.buglens.verify.TestRunner.TestRunResult;
import com.fasterxml.jackson.databind.ObjectMapper;

class PrReviewServiceTest {

    @TempDir
    Path repo;

    @Test
    void postsOnlyVerifiedLlmFixesAsSuggestionsAndOthersAsPlainComments() throws IOException {
        Path file = repo.resolve("src/App.java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                class App {
                    int add(int a, int b) { return a - b; }
                    int sub(int a, int b) { return a + b; }
                    void log() { System.out.println("hi"); }
                }
                """);

        String diff = """
                diff --git a/src/App.java b/src/App.java
                --- a/src/App.java
                +++ b/src/App.java
                @@ -1,2 +1,5 @@
                 class App {
                +    int add(int a, int b) { return a - b; }
                +    int sub(int a, int b) { return a + b; }
                +    void log() { System.out.println("hi"); }
                 }
                """;

        LlmClient fakeLlm = prompt -> """
                [
                  {"line": 2, "severity": "ERROR", "message": "add subtracts", "fix": "int add(int a, int b) { return a + b; }"},
                  {"line": 3, "severity": "ERROR", "message": "sub adds", "fix": "int sub(int a, int b) { return 0; }"}
                ]
                """;

        // Pass tests only when line 2 was fixed; fail when line 3 was replaced with "return 0;"
        TestRunner fakeRunner = tempDir -> {
            try {
                String content = Files.readString(tempDir.resolve("src/App.java"));
                if (content.contains("return a + b; }") && content.contains("int add(int a, int b) { return a + b; }")) {
                    return new TestRunResult(true, 0, false, "ok");
                }
                return new TestRunResult(false, 1, false, "test failed");
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        };

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://github.test/repos/ankit/buglens/pulls/7"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(diff, MediaType.TEXT_PLAIN));
        server.expect(requestTo("https://github.test/repos/ankit/buglens/pulls/7/reviews"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.body").value(
                        "BugLens posted 3 comment(s): 1 JUnit-verified fix(es), 2 plain comment(s)."))
                // 0: static SYSTEM_OUT finding (plain comment)
                .andExpect(jsonPath("$.comments[0].line").value(4))
                .andExpect(jsonPath("$.comments[0].side").value("RIGHT"))
                .andExpect(jsonPath("$.comments[0].body").value(not(containsString("```suggestion"))))
                // 1: LLM line 2 VERIFIED (gets suggestion block)
                .andExpect(jsonPath("$.comments[1].line").value(2))
                .andExpect(jsonPath("$.comments[1].body").value(containsString("```suggestion")))
                // 2: LLM line 3 FAILED (plain comment)
                .andExpect(jsonPath("$.comments[2].line").value(3))
                .andExpect(jsonPath("$.comments[2].body").value(not(containsString("```suggestion"))))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        GitHubClient gitHub = new GitHubClient(builder, "https://github.test", "tok");
        PrReviewService service = new PrReviewService(
                gitHub,
                new DiffParserService(),
                new StaticAnalysisService(List.of(new SystemOutRule())),
                new LlmReviewService(fakeLlm, new ObjectMapper()),
                new FixVerificationService(new FixApplier(), fakeRunner),
                new ReviewCommentFormatter());

        int posted = service.reviewPullRequest("ankit", "buglens", 7, repo);

        assertThat(posted).isEqualTo(3);
        server.verify();
    }
}
