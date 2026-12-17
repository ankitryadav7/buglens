package com.buglens.diff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class DiffParserServiceTest {

    private final DiffParserService parser = new DiffParserService();

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\n\n"})
    void emptyInputGivesNoFiles(String input) {
        assertThat(parser.parse(input)).isEmpty();
    }

    @Test
    @DisplayName("modified file: paths, hunk header and line numbers")
    void modifiedFile() {
        String diff = """
                diff --git a/src/main/java/Calc.java b/src/main/java/Calc.java
                index 3b18e51..a9c2f04 100644
                --- a/src/main/java/Calc.java
                +++ b/src/main/java/Calc.java
                @@ -10,4 +10,5 @@ public class Calc {
                     int divide(int a, int b) {
                -        return a / b;
                +        if (b == 0) throw new IllegalArgumentException("b is 0");
                +        return a / b;
                     }
                 }
                """;

        List<FileDiff> files = parser.parse(diff);

        assertThat(files).hasSize(1);
        FileDiff file = files.get(0);
        assertThat(file.oldPath()).isEqualTo("src/main/java/Calc.java");
        assertThat(file.newPath()).isEqualTo("src/main/java/Calc.java");
        assertThat(file.changeType()).isEqualTo(FileDiff.ChangeType.MODIFIED);
        assertThat(file.isJava()).isTrue();

        Hunk hunk = file.hunks().get(0);
        assertThat(hunk.oldStart()).isEqualTo(10);
        assertThat(hunk.oldCount()).isEqualTo(4);
        assertThat(hunk.newStart()).isEqualTo(10);
        assertThat(hunk.newCount()).isEqualTo(5);
        assertThat(hunk.lines()).hasSize(6);

        // context line: both numbers set
        assertThat(hunk.lines().get(0))
                .isEqualTo(new DiffLine(DiffLine.Type.CONTEXT, "    int divide(int a, int b) {", 10, 10));
        // removed line: only old number
        assertThat(hunk.lines().get(1))
                .isEqualTo(new DiffLine(DiffLine.Type.REMOVED, "        return a / b;", 11, null));
        // added lines: only new numbers, counting from where context left off
        assertThat(file.addedLines())
                .extracting(DiffLine::newLine)
                .containsExactly(11, 12);
        // trailing context lines continue both counters
        assertThat(hunk.lines().get(5)).isEqualTo(new DiffLine(DiffLine.Type.CONTEXT, "}", 13, 14));
    }

    @Test
    void newFile() {
        String diff = """
                diff --git a/src/Hello.java b/src/Hello.java
                new file mode 100644
                index 0000000..e69de29
                --- /dev/null
                +++ b/src/Hello.java
                @@ -0,0 +1,3 @@
                +public class Hello {
                +    String name;
                +}
                """;

        FileDiff file = parser.parse(diff).get(0);

        assertThat(file.changeType()).isEqualTo(FileDiff.ChangeType.ADDED);
        assertThat(file.oldPath()).isNull();
        assertThat(file.path()).isEqualTo("src/Hello.java");
        assertThat(file.addedLines()).extracting(DiffLine::newLine).containsExactly(1, 2, 3);
    }

    @Test
    void deletedFile() {
        String diff = """
                diff --git a/src/Old.java b/src/Old.java
                deleted file mode 100644
                --- a/src/Old.java
                +++ /dev/null
                @@ -1,2 +0,0 @@
                -class Old {
                -}
                """;

        FileDiff file = parser.parse(diff).get(0);

        assertThat(file.changeType()).isEqualTo(FileDiff.ChangeType.DELETED);
        assertThat(file.newPath()).isNull();
        assertThat(file.path()).isEqualTo("src/Old.java");
        assertThat(file.addedLines()).isEmpty();
        assertThat(file.hunks().get(0).lines()).extracting(DiffLine::oldLine).containsExactly(1, 2);
    }

    @Test
    void renameWithoutContentChange() {
        String diff = """
                diff --git a/src/A.java b/src/B.java
                similarity index 100%
                rename from src/A.java
                rename to src/B.java
                """;

        FileDiff file = parser.parse(diff).get(0);

        assertThat(file.changeType()).isEqualTo(FileDiff.ChangeType.RENAMED);
        assertThat(file.oldPath()).isEqualTo("src/A.java");
        assertThat(file.newPath()).isEqualTo("src/B.java");
        assertThat(file.hunks()).isEmpty();
    }

    @Test
    void binaryFileIsFlaggedWithNoHunks() {
        String diff = """
                diff --git a/logo.png b/logo.png
                new file mode 100644
                index 0000000..1b2c3d4
                Binary files /dev/null and b/logo.png differ
                """;

        FileDiff file = parser.parse(diff).get(0);

        assertThat(file.binary()).isTrue();
        assertThat(file.changeType()).isEqualTo(FileDiff.ChangeType.ADDED);
        assertThat(file.hunks()).isEmpty();
        assertThat(file.isJava()).isFalse();
    }

    @Test
    void multipleFilesAndMultipleHunks() {
        String diff = """
                diff --git a/A.java b/A.java
                --- a/A.java
                +++ b/A.java
                @@ -1,2 +1,3 @@
                 line1
                +added at 2
                 line2
                @@ -50,2 +51,2 @@
                -old50
                +new51
                 line51
                diff --git a/B.java b/B.java
                --- a/B.java
                +++ b/B.java
                @@ -7 +7 @@
                -x
                +y
                """;

        List<FileDiff> files = parser.parse(diff);

        assertThat(files).extracting(FileDiff::path).containsExactly("A.java", "B.java");
        assertThat(files.get(0).hunks()).hasSize(2);
        assertThat(files.get(0).addedLines()).extracting(DiffLine::newLine).containsExactly(2, 51);
        // "@@ -7 +7 @@" has no counts: each count defaults to 1
        Hunk single = files.get(1).hunks().get(0);
        assertThat(single.oldCount()).isEqualTo(1);
        assertThat(single.newCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("a content line that looks like '--- x' is not read as a file header")
    void contentLookingLikeHeaderStaysInHunk() {
        String diff = """
                diff --git a/notes.txt b/notes.txt
                --- a/notes.txt
                +++ b/notes.txt
                @@ -1,1 +1,2 @@
                -- old dash line
                +++ new plus line
                +--- another
                """;

        FileDiff file = parser.parse(diff).get(0);

        assertThat(file.newPath()).isEqualTo("notes.txt");
        assertThat(file.addedLines()).extracting(DiffLine::content)
                .containsExactly("++ new plus line", "--- another");
        assertThat(file.hunks().get(0).lines().get(0).content()).isEqualTo("- old dash line");
    }

    @Test
    void noNewlineMarkerIsSkipped() {
        String diff = """
                diff --git a/A.java b/A.java
                --- a/A.java
                +++ b/A.java
                @@ -1 +1 @@
                -class A {}
                \\ No newline at end of file
                +class A { }
                \\ No newline at end of file
                """;

        FileDiff file = parser.parse(diff).get(0);

        assertThat(file.hunks().get(0).lines()).hasSize(2);
    }

    @Test
    void windowsLineEndingsAreHandled() {
        String diff = "diff --git a/A.java b/A.java\r\n--- a/A.java\r\n+++ b/A.java\r\n"
                + "@@ -1 +1 @@\r\n-a\r\n+b\r\n";

        FileDiff file = parser.parse(diff).get(0);

        assertThat(file.addedLines()).singleElement()
                .extracting(DiffLine::content).isEqualTo("b");
    }

    @Test
    void textBeforeFirstFileIsIgnored() {
        String diff = """
                From 1234 Mon Sep 17 00:00:00 2001
                Subject: [PATCH] fix

                diff --git a/A.java b/A.java
                --- a/A.java
                +++ b/A.java
                @@ -1 +1 @@
                -a
                +b
                """;

        assertThat(parser.parse(diff)).hasSize(1);
    }

    @Test
    void truncatedHunkThrows() {
        String diff = """
                diff --git a/A.java b/A.java
                --- a/A.java
                +++ b/A.java
                @@ -1,5 +1,5 @@
                 only
                 two
                diff --git a/B.java b/B.java
                """;

        assertThatThrownBy(() -> parser.parse(diff))
                .isInstanceOf(DiffParseException.class)
                .hasMessageContaining("truncated");
    }

    @Test
    void badHunkHeaderThrows() {
        String diff = """
                diff --git a/A.java b/A.java
                --- a/A.java
                +++ b/A.java
                @@ garbage @@
                """;

        assertThatThrownBy(() -> parser.parse(diff))
                .isInstanceOf(DiffParseException.class)
                .hasMessageContaining("Bad hunk header");
    }

    @Test
    @DisplayName("hunk short by exactly one line still throws (trailing newline is not a context line)")
    void truncatedByOneLineThrows() {
        String diff = """
                diff --git a/A.java b/A.java
                --- a/A.java
                +++ b/A.java
                @@ -1,2 +1,2 @@
                 only one
                """;

        assertThatThrownBy(() -> parser.parse(diff))
                .isInstanceOf(DiffParseException.class)
                .hasMessageContaining("truncated");
    }

    @Test
    @DisplayName("path containing ' b/' is read correctly from the git header")
    void pathWithSpaceBSlashInGitHeader() {
        String diff = """
                diff --git a/docs/a b/c.png b/docs/a b/c.png
                new file mode 100644
                Binary files /dev/null and b/docs/a b/c.png differ
                """;

        FileDiff file = parser.parse(diff).get(0);

        assertThat(file.path()).isEqualTo("docs/a b/c.png");
    }
}
