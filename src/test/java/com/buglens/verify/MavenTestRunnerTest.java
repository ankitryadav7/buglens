package com.buglens.verify;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.buglens.verify.TestRunner.TestRunResult;

class MavenTestRunnerTest {

    @TempDir
    Path workDir;

    @Test
    void exitZeroIsPass() {
        MavenTestRunner runner = new MavenTestRunner(List.of("sh", "-c", "exit 0"), Duration.ofSeconds(5));

        TestRunResult result = runner.runTests(workDir);

        assertThat(result.passed()).isTrue();
        assertThat(result.exitCode()).isEqualTo(0);
        assertThat(result.timedOut()).isFalse();
    }

    @Test
    void exitOneIsFail() {
        MavenTestRunner runner = new MavenTestRunner(List.of("sh", "-c", "exit 1"), Duration.ofSeconds(5));

        TestRunResult result = runner.runTests(workDir);

        assertThat(result.passed()).isFalse();
        assertThat(result.exitCode()).isEqualTo(1);
        assertThat(result.timedOut()).isFalse();
    }

    @Test
    void capturesStdoutAndStderr() {
        MavenTestRunner runner = new MavenTestRunner(
                List.of("sh", "-c", "echo out; echo err >&2; exit 1"),
                Duration.ofSeconds(5));

        TestRunResult result = runner.runTests(workDir);

        assertThat(result.passed()).isFalse();
        assertThat(result.output()).contains("out").contains("err");
    }

    @Test
    void timesOutAndMarksFailed() {
        MavenTestRunner runner = new MavenTestRunner(
                List.of("sh", "-c", "sleep 5"),
                Duration.ofMillis(200));

        TestRunResult result = runner.runTests(workDir);

        assertThat(result.passed()).isFalse();
        assertThat(result.timedOut()).isTrue();
        assertThat(result.output()).contains("timed out");
    }

    @Test
    void secretsAreRemovedFromChildEnvironment() {
        Map<String, String> env = new HashMap<>(Map.of(
                "GITHUB_TOKEN", "ghs_x", "GEMINI_API_KEY", "k", "PATH", "/usr/bin", "JAVA_HOME", "/jdk"));

        MavenTestRunner.removeSecrets(env);

        assertThat(env).containsOnlyKeys("PATH", "JAVA_HOME");
    }
}
