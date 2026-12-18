package com.buglens.verify;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

/**
 * Runs tests in a repository using ProcessBuilder.
 * By default executes {@code ./mvnw -q test} with a 2-minute timeout.
 * Output is redirected to a temp file so a large test log can never deadlock the pipe buffer.
 */
@Component
public class MavenTestRunner implements TestRunner {

    static final List<String> DEFAULT_COMMAND = List.of("./mvnw", "-q", "test");
    static final Duration DEFAULT_TIMEOUT = Duration.ofMinutes(2);
    private static final int MAX_OUTPUT_CHARS = 2000;

    /**
     * The tests we run come from the pull request, i.e. code we do not trust.
     * They must not see BugLens's own secrets, so these are removed from the
     * child process environment.
     */
    static final Set<String> SECRET_ENV_VARS = Set.of(
            "GITHUB_TOKEN", "GH_TOKEN", "GEMINI_API_KEY",
            "ACTIONS_RUNTIME_TOKEN", "ACTIONS_ID_TOKEN_REQUEST_TOKEN", "ACTIONS_ID_TOKEN_REQUEST_URL");

    private final List<String> command;
    private final Duration timeout;

    public MavenTestRunner() {
        this(DEFAULT_COMMAND, DEFAULT_TIMEOUT);
    }

    public MavenTestRunner(List<String> command, Duration timeout) {
        if (command == null || command.isEmpty()) {
            throw new IllegalArgumentException("command must not be empty");
        }
        if (timeout == null || timeout.isZero() || timeout.isNegative()) {
            throw new IllegalArgumentException("timeout must be positive");
        }
        this.command = List.copyOf(command);
        this.timeout = timeout;
    }

    @Override
    public TestRunResult runTests(Path repoDir) {
        Path outputFile = null;
        try {
            outputFile = Files.createTempFile("buglens-test-out-", ".log");
            ProcessBuilder builder = new ProcessBuilder(command)
                    .directory(repoDir.toFile())
                    .redirectErrorStream(true)
                    .redirectOutput(outputFile.toFile());
            removeSecrets(builder.environment());

            Process process = builder.start();
            boolean finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!finished) {
                process.destroyForcibly();
                process.waitFor(2, TimeUnit.SECONDS);
                return new TestRunResult(false, -1, true, "Tests timed out after " + timeout);
            }

            int exitCode = process.exitValue();
            String output = readTail(outputFile);
            return new TestRunResult(exitCode == 0, exitCode, false, output);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new TestRunResult(false, -1, false, "Test run interrupted");
        } catch (IOException e) {
            return new TestRunResult(false, -1, false, "Failed to run tests: " + e.getMessage());
        } finally {
            if (outputFile != null) {
                try {
                    Files.deleteIfExists(outputFile);
                } catch (IOException ignored) {
                    // best-effort cleanup
                }
            }
        }
    }

    static void removeSecrets(Map<String, String> env) {
        env.keySet().removeAll(SECRET_ENV_VARS);
    }

    private static String readTail(Path file) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8).trim();
        if (text.length() <= MAX_OUTPUT_CHARS) {
            return text;
        }
        return text.substring(text.length() - MAX_OUTPUT_CHARS);
    }
}
