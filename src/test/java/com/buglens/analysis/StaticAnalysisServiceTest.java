package com.buglens.analysis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.buglens.analysis.rules.EmptyCatchRule;
import com.buglens.analysis.rules.StringEqualityRule;
import com.buglens.analysis.rules.SystemOutRule;
import com.buglens.diff.DiffParserService;

class StaticAnalysisServiceTest {

    private final DiffParserService parser = new DiffParserService();
    private final StaticAnalysisService service = new StaticAnalysisService(
            List.of(new StringEqualityRule(), new EmptyCatchRule(), new SystemOutRule()));

    private List<Finding> review(String diff) {
        return service.analyze(parser.parse(diff));
    }

    @Test
    void reportsOnlyAddedLinesWithNewLineNumbers() {
        String diff = """
                diff --git a/src/Login.java b/src/Login.java
                --- a/src/Login.java
                +++ b/src/Login.java
                @@ -10,3 +10,4 @@
                 void login(String role) {
                -    System.out.println("old line, removed");
                +    if (role == "admin") {
                +        System.out.println("hi");
                     }
                """;

        assertThat(review(diff))
                .extracting(Finding::ruleId, Finding::path, Finding::line)
                .containsExactly(
                        tuple("STRING_EQUALS", "src/Login.java", 11),
                        tuple("SYSTEM_OUT", "src/Login.java", 12));
    }

    @Test
    void nonJavaFilesAreSkipped() {
        String diff = """
                diff --git a/notes.md b/notes.md
                --- a/notes.md
                +++ b/notes.md
                @@ -1 +1 @@
                -x
                +System.out.println(1)
                """;

        assertThat(review(diff)).isEmpty();
    }

    @Test
    void commentsAreIgnored() {
        String diff = """
                diff --git a/A.java b/A.java
                --- a/A.java
                +++ b/A.java
                @@ -1 +1,4 @@
                 class A {
                +    // System.out.println("debug");
                +    /* if (s == "x") */
                +    int x = 1; // was: catch (Exception e) {}
                """;

        assertThat(review(diff)).isEmpty();
    }

    @Test
    void testCodeIsSkipped() {
        String diff = """
                diff --git a/src/test/java/LoginTest.java b/src/test/java/LoginTest.java
                --- a/src/test/java/LoginTest.java
                +++ b/src/test/java/LoginTest.java
                @@ -1 +1,2 @@
                 class LoginTest {
                +    void t() { System.out.println("debug"); }
                """;

        assertThat(review(diff)).isEmpty();
    }

    @Test
    void emptyCatchAcrossTwoAddedLines() {
        String diff = """
                diff --git a/A.java b/A.java
                --- a/A.java
                +++ b/A.java
                @@ -1,2 +1,5 @@
                 try { run(); }
                +catch (Exception e) {
                +}
                +catch (Error e) {
                +    log(e); }
                 class End {}
                """;

        assertThat(review(diff))
                .extracting(Finding::ruleId, Finding::line)
                .containsExactly(tuple("EMPTY_CATCH", 2));
    }
}
