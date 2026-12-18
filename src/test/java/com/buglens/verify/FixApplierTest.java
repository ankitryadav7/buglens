package com.buglens.verify;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.buglens.analysis.Finding;
import com.buglens.analysis.Severity;
import com.buglens.verify.FixApplier.ApplyResult;

class FixApplierTest {

    private final FixApplier applier = new FixApplier();

    @TempDir
    Path repo;

    private static Finding finding(String path, int line, String code, String suggestion) {
        return new Finding("LLM_REVIEW", Severity.ERROR, path, line, "bug", suggestion, code);
    }

    @Test
    void replacesMatchingLineAndKeepsIndentation() throws IOException {
        Path file = repo.resolve("src/App.java");
        Files.createDirectories(file.getParent());
        String original = "class App {\n    boolean check(String s) {\n        return s == \"ok\";\n    }\n}\n";
        Files.writeString(file, original);

        ApplyResult result = applier.apply(repo,
                finding("src/App.java", 3, "return s == \"ok\";", "return \"ok\".equals(s);"));

        assertThat(result.applied()).isTrue();
        assertThat(Files.readString(file))
                .isEqualTo("class App {\n    boolean check(String s) {\n        return \"ok\".equals(s);\n    }\n}\n");
    }

    @Test
    void preservesWindowsLineEndings() throws IOException {
        Path file = repo.resolve("Win.java");
        Files.writeString(file, "line1\r\n    oldCode();\r\nline3\r\n");

        ApplyResult result = applier.apply(repo,
                finding("Win.java", 2, "oldCode();", "newCode();"));

        assertThat(result.applied()).isTrue();
        assertThat(Files.readString(file)).isEqualTo("line1\r\n    newCode();\r\nline3\r\n");
    }

    @Test
    void replacesWithMultiLineSuggestionUsingOriginalIndent() throws IOException {
        Path file = repo.resolve("Multi.java");
        Files.writeString(file, "void f() {\n    bad();\n}\n");

        ApplyResult result = applier.apply(repo,
                finding("Multi.java", 2, "bad();", "if (ok) {\n    good();\n}"));

        assertThat(result.applied()).isTrue();
        assertThat(Files.readString(file))
                .isEqualTo("void f() {\n    if (ok) {\n    good();\n    }\n}\n");
    }

    @Test
    void refusesStaleDiffAndLeavesFileUnchanged() throws IOException {
        Path file = repo.resolve("A.java");
        String original = "int x = 1;\nint y = 2;\n";
        Files.writeString(file, original);

        ApplyResult result = applier.apply(repo,
                finding("A.java", 2, "int y = 999;", "int y = 3;"));

        assertThat(result.applied()).isFalse();
        assertThat(result.reason()).contains("Stale diff");
        assertThat(Files.readString(file)).isEqualTo(original);
    }

    @Test
    void refusesMissingFile() {
        ApplyResult result = applier.apply(repo,
                finding("Missing.java", 1, "a();", "b();"));

        assertThat(result.applied()).isFalse();
        assertThat(result.reason()).contains("File not found");
    }

    @Test
    void refusesOutOfRangeLineNumbers() throws IOException {
        Path file = repo.resolve("Short.java");
        Files.writeString(file, "only one line\n");

        assertThat(applier.apply(repo, finding("Short.java", 0, "only one line", "x")).applied()).isFalse();
        assertThat(applier.apply(repo, finding("Short.java", 2, "only one line", "x")).applied()).isFalse();
    }

    @Test
    void refusesBlankSuggestion() throws IOException {
        Path file = repo.resolve("A.java");
        Files.writeString(file, "a();\n");

        ApplyResult result = applier.apply(repo, finding("A.java", 1, "a();", "   "));

        assertThat(result.applied()).isFalse();
        assertThat(Files.readString(file)).isEqualTo("a();\n");
    }

    @Test
    void refusesPathTraversalOutsideRepo() throws IOException {
        Path parent = repo.getParent();
        Path outside = parent.resolve("outside.txt");
        Files.writeString(outside, "secret\n");
        try {
            ApplyResult result = applier.apply(repo,
                    finding("../outside.txt", 1, "secret", "hacked"));

            assertThat(result.applied()).isFalse();
            assertThat(result.reason()).contains("escapes repository root");
            assertThat(Files.readString(outside)).isEqualTo("secret\n");
        } finally {
            Files.deleteIfExists(outside);
        }
    }
}
