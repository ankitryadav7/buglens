package com.buglens.analysis.rules;

import org.springframework.stereotype.Component;

import com.buglens.analysis.RegexRule;
import com.buglens.analysis.Severity;

/**
 * new BigDecimal(0.1) is 0.1000000000000000055511151231257827...
 * Flags a numeric literal that is a double/float: has a '.', an exponent, or a d/f suffix.
 * new BigDecimal(10) or new BigDecimal(10L) are exact and not flagged.
 */
@Component
public class BigDecimalDoubleRule extends RegexRule {

    private static final String NUMBER = "[-+]?(\\d[\\d_]*)?\\.?\\d[\\d_]*([eE][-+]?\\d+)?[dDfF]?";

    public BigDecimalDoubleRule() {
        super("BIGDECIMAL_DOUBLE", Severity.ERROR,
                "new\\s+(java\\.math\\.)?BigDecimal\\s*\\(\\s*(?=[^)]*[.eEdDfF])" + NUMBER + "\\s*\\)",
                "BigDecimal built from a double literal keeps the binary rounding error.",
                "Use new BigDecimal(\"0.1\") or BigDecimal.valueOf(0.1).");
    }
}
