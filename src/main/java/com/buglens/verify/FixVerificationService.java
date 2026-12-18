package com.buglens.verify;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;

import com.buglens.analysis.Finding;
import com.buglens.verify.FixApplier.ApplyResult;
import com.buglens.verify.TestRunner.TestRunResult;

/**
 * Verifies a suggested fix without touching the original repository:
 * copy repo to a temp directory -> apply fix -> run tests -> delete temp directory.
 */
@Service
public class FixVerificationService {

    private static final Set<String> SKIPPED_DIRS = Set.of(".git", "target");

    private final FixApplier fixApplier;
    private final TestRunner testRunner;

    public FixVerificationService(FixApplier fixApplier, TestRunner testRunner) {
        this.fixApplier = fixApplier;
        this.testRunner = testRunner;
    }

    public VerificationResult verify(Path repoRoot, Finding finding) {
        if (finding == null || finding.suggestion() == null || finding.suggestion().isBlank()) {
            return new VerificationResult(finding, VerificationStatus.NOT_APPLIED, "Suggested fix is blank");
        }

        Path tempRepo = null;
        try {
            tempRepo = Files.createTempDirectory("buglens-verify-");
            copyRepository(repoRoot, tempRepo);

            ApplyResult applied = fixApplier.apply(tempRepo, finding);
            if (!applied.applied()) {
                return new VerificationResult(finding, VerificationStatus.NOT_APPLIED, applied.reason());
            }

            TestRunResult testResult = testRunner.runTests(tempRepo);
            if (testResult.passed()) {
                return new VerificationResult(finding, VerificationStatus.VERIFIED, "Tests passed (exit code 0)");
            }
            if (testResult.timedOut()) {
                return new VerificationResult(finding, VerificationStatus.FAILED, testResult.output());
            }
            return new VerificationResult(
                    finding,
                    VerificationStatus.FAILED,
                    "Tests failed (exit code " + testResult.exitCode() + ")");
        } catch (IOException e) {
            return new VerificationResult(
                    finding,
                    VerificationStatus.NOT_APPLIED,
                    "Could not prepare temp workspace: " + e.getMessage());
        } finally {
            deleteRecursively(tempRepo);
        }
    }

    private static void copyRepository(Path sourceRoot, Path targetRoot) throws IOException {
        Files.walkFileTree(sourceRoot, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                if (!dir.equals(sourceRoot) && SKIPPED_DIRS.contains(dir.getFileName().toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                Path dest = targetRoot.resolve(sourceRoot.relativize(dir));
                Files.createDirectories(dest);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                if (Files.isSymbolicLink(file)) {
                    return FileVisitResult.CONTINUE;
                }
                Path dest = targetRoot.resolve(sourceRoot.relativize(file));
                Files.copy(file, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void deleteRecursively(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // best-effort cleanup
                }
            });
        } catch (IOException ignored) {
            // best-effort cleanup
        }
    }
}
