package com.buglens.analysis;

/** Small helpers that read one line of Java source. No full parser on purpose. */
public final class CodeText {

    private CodeText() {
    }

    /**
     * Removes // comments and block comments that open and close on the same line, but not when they are
     * inside a string or char literal. Lines that are inside a block or Javadoc
     * comment (start with /*, * or //) become "".
     * Known limit: text blocks (""") and block comments without a leading * are not tracked.
     */
    public static String stripComments(String line) {
        String trimmed = line.trim();
        if (trimmed.startsWith("//") || trimmed.startsWith("/*") || trimmed.startsWith("*")) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        char quote = 0; // 0 = not in a literal, otherwise the quote char we are inside
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            char nextChar = i + 1 < line.length() ? line.charAt(i + 1) : 0;
            if (quote != 0) {
                out.append(c);
                if (c == '\\' && nextChar != 0) {
                    out.append(nextChar); // escaped char, e.g. \" or \'
                    i++;
                } else if (c == quote) {
                    quote = 0;
                }
            } else if (c == '"' || c == '\'') {
                quote = c;
                out.append(c);
            } else if (c == '/' && nextChar == '/') {
                break;
            } else if (c == '/' && nextChar == '*') {
                int end = line.indexOf("*/", i + 2);
                if (end < 0) {
                    break; // comment runs to the next line
                }
                out.append(' ');
                i = end + 1;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Replaces the inside of every "..." and '...' literal with '_', keeping the quotes. */
    public static String maskStrings(String code) {
        StringBuilder out = new StringBuilder(code.length());
        char quote = 0;
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (quote == 0) {
                if (c == '"' || c == '\'') {
                    quote = c;
                }
                out.append(c);
            } else if (c == '\\' && i + 1 < code.length()) {
                out.append("__");
                i++;
            } else if (c == quote) {
                quote = 0;
                out.append(c);
            } else {
                out.append('_');
            }
        }
        return out.toString();
    }
}
