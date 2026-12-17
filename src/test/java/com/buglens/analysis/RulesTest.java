package com.buglens.analysis;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.buglens.analysis.rules.BigDecimalDoubleRule;
import com.buglens.analysis.rules.EmptyCatchRule;
import com.buglens.analysis.rules.HardcodedSecretRule;
import com.buglens.analysis.rules.PrintStackTraceRule;
import com.buglens.analysis.rules.StringEqualityRule;
import com.buglens.analysis.rules.SystemOutRule;

/** Each rule: lines it must flag, and similar lines it must NOT flag. */
class RulesTest {

    private static boolean flags(Rule rule, String code) {
        return rule.check("A.java", 1, CodeLine.of(code)).isPresent();
    }

    // ---- STRING_EQUALS ----

    @ParameterizedTest
    @ValueSource(strings = {
            "if (name == \"admin\") {",
            "if (\"admin\" != role) {",
            "return s==\"\";"})
    void stringEqualityFlagged(String code) {
        assertThat(flags(new StringEqualityRule(), code)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "if (\"admin\".equals(name)) {",
            "if (count == 0) {",
            "String s = \"a == b\";",
            "String msg = \"count == \" + x;",
            "log.info(\"flag != \" + f);",
            "boolean b = \"\" != null;"})
    void stringEqualityNotFlagged(String code) {
        assertThat(flags(new StringEqualityRule(), code)).isFalse();
    }

    // ---- EMPTY_CATCH ----

    @ParameterizedTest
    @ValueSource(strings = {
            "} catch (IOException e) {}",
            "catch (Exception ex) { }",
            "} catch (IOException e) { ; }"})
    void emptyCatchFlagged(String code) {
        assertThat(flags(new EmptyCatchRule(), code)).isTrue();
    }

    @Test
    void emptyCatchOverTwoLinesFlagged() {
        CodeLine line = new CodeLine("} catch (IOException e) {", "} catch (IOException e) {", "    }");
        assertThat(new EmptyCatchRule().check("A.java", 1, line)).isPresent();
    }

    @Test
    void catchFollowedByCodeNotFlagged() {
        CodeLine line = new CodeLine("} catch (IOException e) {", "} catch (IOException e) {", "    log.warn(\"x\", e);");
        assertThat(new EmptyCatchRule().check("A.java", 1, line)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "} catch (IOException e) {",
            "} catch (Exception e) { log.warn(\"x\", e); }",
            "String s = \"catch (Exception e) {}\";"})
    void emptyCatchNotFlagged(String code) {
        assertThat(flags(new EmptyCatchRule(), code)).isFalse();
    }

    // ---- PRINT_STACK_TRACE ----

    @ParameterizedTest
    @ValueSource(strings = {"e.printStackTrace();", "ex.printStackTrace( );", "e.printStackTrace(System.err);"})
    void printStackTraceFlagged(String code) {
        assertThat(flags(new PrintStackTraceRule(), code)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"e.printStackTrace(writer);", "log.error(\"x\", e);", "s = \"e.printStackTrace()\";"})
    void printStackTraceNotFlagged(String code) {
        assertThat(flags(new PrintStackTraceRule(), code)).isFalse();
    }

    // ---- SYSTEM_OUT ----

    @ParameterizedTest
    @ValueSource(strings = {
            "System.out.println(x);",
            "System.err.print(\"oops\");",
            "System.out.format(\"%d\", n);",
            "System.out.write(bytes);"})
    void systemOutFlagged(String code) {
        assertThat(flags(new SystemOutRule(), code)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"log.info(\"x\");", "PrintStream out = System.out;", "s = \"System.out.println(1)\";"})
    void systemOutNotFlagged(String code) {
        assertThat(flags(new SystemOutRule(), code)).isFalse();
    }

    // ---- HARDCODED_SECRET ----

    @ParameterizedTest
    @ValueSource(strings = {
            "String password = \"hunter2\";",
            "private static final String API_KEY = \"sk-123\";",
            "String dbPassword = \"xyz9\";",
            "accessToken = \"abcd\";",
            "String jwt_auth_token = \"eyJhbGci\";"})
    void secretFlagged(String code) {
        assertThat(flags(new HardcodedSecretRule(), code)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "String password = System.getenv(\"DB_PASSWORD\");",
            "String password = \"\";",
            "String name = \"bob\";",
            "String passwordLabel = \"Enter password\";",
            "String passwordColumn = \"user_password\";",
            "String apiKeyEnvVar = \"OPENAI_API_KEY\";",
            "String password = \"${DB_PASSWORD}\";",
            "String secretHeaderName = \"X-Webhook-Secret\";"})
    void secretNotFlagged(String code) {
        assertThat(flags(new HardcodedSecretRule(), code)).isFalse();
    }

    @Test
    void secretValueIsMaskedInFinding() {
        Finding f = new HardcodedSecretRule()
                .check("A.java", 1, CodeLine.of("String apiKey = \"sk-live-123\";")).orElseThrow();
        assertThat(f.code()).isEqualTo("String apiKey = \"sk*********\";");
        assertThat(f.code()).doesNotContain("live-123");
    }

    // ---- BIGDECIMAL_DOUBLE ----

    @ParameterizedTest
    @ValueSource(strings = {
            "new BigDecimal(0.1)",
            "new BigDecimal( 19.99d )",
            "new BigDecimal(-2.5)",
            "new BigDecimal(.1)",
            "new BigDecimal(1e-5)",
            "new BigDecimal(1d)",
            "new BigDecimal(10f)",
            "new BigDecimal(1_000.50)",
            "new java.math.BigDecimal(0.1)"})
    void bigDecimalDoubleFlagged(String code) {
        assertThat(flags(new BigDecimalDoubleRule(), code)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "new BigDecimal(\"0.1\")",
            "BigDecimal.valueOf(0.1)",
            "new BigDecimal(10)",
            "new BigDecimal(10L)",
            "s = \"avoid new BigDecimal(0.1)\";"})
    void bigDecimalDoubleNotFlagged(String code) {
        assertThat(flags(new BigDecimalDoubleRule(), code)).isFalse();
    }
}
