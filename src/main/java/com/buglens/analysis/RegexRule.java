package com.buglens.analysis;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Base class for rules that are just "if this regex matches, report this message".
 * The regex runs on the masked line, so text inside string literals never matches.
 */
public abstract class RegexRule implements Rule {

    private final String id;
    private final Severity severity;
    private final Pattern pattern;
    private final String message;
    private final String suggestion;

    protected RegexRule(String id, Severity severity, String regex, String message, String suggestion) {
        this.id = id;
        this.severity = severity;
        this.pattern = Pattern.compile(regex);
        this.message = message;
        this.suggestion = suggestion;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public Optional<Finding> check(String path, int line, CodeLine code) {
        if (matches(code)) {
            return Optional.of(finding(path, line, code.text().trim()));
        }
        return Optional.empty();
    }

    protected boolean matches(CodeLine code) {
        return pattern.matcher(code.masked()).find();
    }

    protected Finding finding(String path, int line, String shownCode) {
        return new Finding(id, severity, path, line, message, suggestion, shownCode);
    }
}
