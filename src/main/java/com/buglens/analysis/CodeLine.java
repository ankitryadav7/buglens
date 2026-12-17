package com.buglens.analysis;

/**
 * One added line, prepared for the rules.
 *
 * @param text   the line with comments removed
 * @param masked same as text, but every character inside "..." or '...' is replaced
 *               by '_', so rules don't fire on code-looking text inside strings
 * @param next   masked text of the next added line in the same hunk, or "" if none.
 *               Lets a rule see a two-line pattern like "catch (E e) {" + "}".
 */
public record CodeLine(String text, String masked, String next) {

    public static CodeLine of(String text) {
        return new CodeLine(text, CodeText.maskStrings(text), "");
    }
}
