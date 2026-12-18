package com.buglens.verify;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.buglens.analysis.Finding;
import com.buglens.analysis.Severity;
import com.buglens.verify.TestRunner.TestRunResult;

class FixVerificationServiceTest {

    @TempDir
    Path repo;

    private final FixApplier applier = new FixApplier();

    private static Finding finding(String path, int line, String code, String suggestion) {
        return new Finding("LLM_REVIEW", Severity.ERROR, path, line, "bug", suggestion, code);
    }

    @Test
    void returnsVerifiedWhenTestsPassWithoutModifyingOriginalRepo() throws IOException {
        Path file = repo.resolve("src/Calc.java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "class Calc {\n    int add(int a, int b) { return a - b; }\n}\n");

        AtomicReference<String> seenInTemp = new AtomicReference<>();
        AtomicReference<Path> tempDirRef = new AtomicReference<>();
        TestRunner fakeRunner = dir -> {
            tempDirRef.set(dir);
            try {
                seenInTemp.set(Files.readString(dir.resolve("src/Calc.java")));
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
            return new TestRunResult(true, 0, false, "ok");
        };

        FixVerificationService service = new FixVerificationService(applier, fakeRunner);
        VerificationResult result = service.verify(repo,
                finding("src/Calc.java", 2,
                        "int add(int a, int b) { return a - b; }",
                        "int add(int a, int b) { return a + b; }"));

        assertThat(result.status()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(seenInTemp.get()).contains("return a + b;");
        // Original repo must remain untouched
        assertThat(Files.readString(file)).contains("return a - b;");
        // Temp workspace must be deleted after verification
        assertThat(tempDirRef.get()).doesNotExist();
    }

    @Test
    void returnsFailedWhenTestsFail() throws IOException {
        Path file = repo.resolve("src/Calc.java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "int x = 1;\n");

        TestRunner fakeRunner = dir -> new TestRunResult(false, 1, false, "assertion failed");
        FixVerificationService service = new FixVerificationService(applier, fakeRunner);

        VerificationResult result = service.verify(repo,
                finding("src/Calc.java", 1, "int x = 1;", "int x = 2;"));

        assertThat(result.status()).isEqualTo(VerificationStatus.FAILED);
        assertThat(result.detail()).contains("exit code 1");
        assertThat(Files.readString(file)).isEqualTo("int x = 1;\n");
    }

    @Test
    void returnsNotAppliedOnStaleDiffAndSkipsTestRunner() throws IOException {
        Path file = repo.resolve("src/Calc.java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "int x = 10;\n");

        AtomicBoolean runnerCalled = new AtomicBoolean(false);
        TestRunner fakeRunner = dir -> {
            runnerCalled.set(true);
            return new TestRunResult(true, 0, false, "ok");
        };
        FixVerificationService service = new FixVerificationService(applier, fakeRunner);

        VerificationResult result = service.verify(repo,
                finding("src/Calc.java", 1, "int x = 1;", "int x = 2;"));

        assertThat(result.status()).isEqualTo(VerificationStatus.NOT_APPLIED);
        assertThat(runnerCalled.get()).isFalse();
    }

    @Test
    void skipsGitAndTargetDirectoriesWhenCopying() throws IOException {
        Path file = repo.resolve("App.java");
        Files.writeString(file, "old();\n");
        Files.createDirectories(repo.resolve(".git"));
        Files.writeString(repo.resolve(".git/HEAD"), "ref: refs/heads/main\n");
        Files.createDirectories(repo.resolve("target"));
        Files.writeString(repo.resolve("target/old.jar"), "stale");

        AtomicBoolean hasGit = new AtomicBoolean(true);
        AtomicBoolean hasTarget = new AtomicBoolean(true);
        TestRunner fakeRunner = dir -> {
            hasGit.set(Files.exists(dir.resolve(".git")));
            hasTarget.set(Files.exists(dir.resolve("target")));
            return new TestRunResult(true, 0, false, "ok");
        };
        FixVerificationService service = new FixVerificationService(applier, fakeRunner);

        VerificationResult result = service.verify(repo, finding("App.java", 1, "old();", "new();"));

        assertThat(result.status()).isEqualTo(VerificationStatus.VERIFIED);
        assertThat(hasGit.get()).isFalse();
        assertThat(hasTarget.get()).isFalse();
    }

    @Test
    void returnsNotAppliedImmediatelyWhenSuggestionIsBlank() {
        AtomicBoolean runnerCalled = new AtomicBoolean(false);
        TestRunner fakeRunner = dir -> {
            runnerCalled.set(true);
            return new TestRunResult(true, 0, false, "ok");
        };
        FixVerificationService service = new FixVerificationService(applier, fakeRunner);

        VerificationResult result = service.verify(repo, finding("App.java", 1, "old();", ""));

        assertThat(result.status()).isEqualTo(VerificationStatus.NOT_APPLIED);
        assertThat(runnerCalled.get()).isFalse();
    }
}
