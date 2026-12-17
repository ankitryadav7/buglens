package com.buglens.analysis.rules;

import org.springframework.stereotype.Component;

import com.buglens.analysis.RegexRule;
import com.buglens.analysis.Severity;

/** printStackTrace() and printStackTrace(System.err/out) both bypass logging. */
@Component
public class PrintStackTraceRule extends RegexRule {

    public PrintStackTraceRule() {
        super("PRINT_STACK_TRACE", Severity.WARNING,
                "\\.printStackTrace\\s*\\(\\s*(System\\.(err|out))?\\s*\\)",
                "printStackTrace() writes to stderr/stdout and bypasses the application's logging.",
                "Use a logger: log.error(\"what failed\", e);");
    }
}
