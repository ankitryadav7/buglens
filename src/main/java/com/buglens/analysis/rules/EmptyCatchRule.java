package com.buglens.analysis.rules;

import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.buglens.analysis.CodeLine;
import com.buglens.analysis.RegexRule;
import com.buglens.analysis.Severity;

/**
 * catch (Exception e) {} hides failures. Catches both
 *   catch (E e) {}            on one line, and
 *   catch (E e) {             followed by a line that is just "}".
 */
@Component
public class EmptyCatchRule extends RegexRule {

    private static final Pattern CATCH_OPEN = Pattern.compile("catch\\s*\\([^)]*\\)\\s*\\{\\s*$");
    private static final Pattern ONLY_CLOSE = Pattern.compile("^\\s*;?\\s*}");

    public EmptyCatchRule() {
        super("EMPTY_CATCH", Severity.WARNING,
                "catch\\s*\\([^)]*\\)\\s*\\{\\s*;?\\s*}",
                "Empty catch block. The exception is silently ignored.",
                "Log the exception, rethrow it, or add a comment saying why ignoring it is safe.");
    }

    @Override
    protected boolean matches(CodeLine code) {
        return super.matches(code)
                || (CATCH_OPEN.matcher(code.masked()).find() && ONLY_CLOSE.matcher(code.next()).find());
    }
}
