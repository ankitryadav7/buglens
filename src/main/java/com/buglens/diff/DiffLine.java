package com.buglens.diff;

/**
 * One line inside a hunk.
 *
 * @param type    ADDED (+), REMOVED (-) or CONTEXT (space)
 * @param content line text without the leading +, - or space
 * @param oldLine line number in the old file, null for ADDED lines
 * @param newLine line number in the new file, null for REMOVED lines
 */
public record DiffLine(Type type, String content, Integer oldLine, Integer newLine) {

    public enum Type { ADDED, REMOVED, CONTEXT }
}
