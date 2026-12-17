package com.buglens.analysis;

/**
 * One problem found on one added line.
 *
 * @param ruleId   short id like "STRING_EQUALS", used in tests and in PR comments
 * @param path     file path from the diff
 * @param line     line number in the NEW file (what GitHub needs to place a comment)
 * @param code     the line text, trimmed
 */
public record Finding(String ruleId, Severity severity, String path, int line,
                      String message, String suggestion, String code) {
}
