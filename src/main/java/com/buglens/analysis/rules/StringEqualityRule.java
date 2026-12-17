package com.buglens.analysis.rules;

import org.springframework.stereotype.Component;

import com.buglens.analysis.RegexRule;
import com.buglens.analysis.Severity;

/**
 * s == "abc" compares references, not text.
 * Runs on the masked line, so "count == " + x (== inside a string) is not flagged.
 * Known limit: s1 == s2 with two String variables needs type info, left to the LLM step.
 */
@Component
public class StringEqualityRule extends RegexRule {

    public StringEqualityRule() {
        super("STRING_EQUALS", Severity.ERROR,
                "(==|!=)\\s*\"|\"\\s*(==|!=)(?!\\s*null\\b)",
                "String compared with == or !=. This checks object identity, not the text.",
                "Use \"text\".equals(value) (null-safe) or Objects.equals(a, b).");
    }
}
