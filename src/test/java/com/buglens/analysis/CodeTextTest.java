package com.buglens.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CodeTextTest {

    @Test
    void stripsTrailingLineComment() {
        assertThat(CodeText.stripComments("int x = 1; // note")).isEqualTo("int x = 1; ");
    }

    @Test
    void keepsSlashesInsideStrings() {
        assertThat(CodeText.stripComments("String u = \"http://x\"; // note"))
                .isEqualTo("String u = \"http://x\"; ");
        assertThat(CodeText.stripComments("String q = \"a\\\"//b\";"))
                .isEqualTo("String q = \"a\\\"//b\";");
    }

    @Test
    void charLiteralWithQuoteDoesNotOpenAString() {
        assertThat(CodeText.stripComments("char c = '\"'; // System.out.println()"))
                .isEqualTo("char c = '\"'; ");
    }

    @Test
    void removesInlineBlockComment() {
        assertThat(CodeText.stripComments("int x = 1; /* System.out.println(); */ int y;"))
                .isEqualTo("int x = 1;   int y;");
    }

    @Test
    void commentOnlyLinesBecomeEmpty() {
        assertThat(CodeText.stripComments("   // hi")).isEmpty();
        assertThat(CodeText.stripComments("   * javadoc")).isEmpty();
        assertThat(CodeText.stripComments("/* start")).isEmpty();
    }

    @Test
    void masksStringAndCharContents() {
        assertThat(CodeText.maskStrings("a(\"x == y\", 'c')")).isEqualTo("a(\"______\", '_')");
        assertThat(CodeText.maskStrings("s = \"a\\\"b\";")).isEqualTo("s = \"____\";");
    }
}
