package com.buglens.analysis.rules;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.buglens.analysis.CodeLine;
import com.buglens.analysis.Finding;
import com.buglens.analysis.Rule;
import com.buglens.analysis.Severity;

/**
 * password = "hunter2" committed to git.
 *
 * To keep false positives low it skips:
 *  - names that describe a secret rather than hold one (passwordLabel, apiKeyEnvVar, ...)
 *  - values with spaces (UI text) and Spring placeholders like "${DB_PASSWORD}"
 *  - values shorter than 4 chars
 * The secret itself is masked in the finding so it does not leak into logs or PR comments.
 */
@Component
public class HardcodedSecretRule implements Rule {

    private static final Pattern ASSIGNMENT = Pattern.compile(
            "(?i)\\b(\\w*(password|passwd|pwd|secret|api_?key|access_?token|auth_?token|private_?key)(\\w*))"
                    + "\\s*=\\s*\"([^\"]*)\"");

    private static final Pattern DESCRIPTIVE_SUFFIX = Pattern.compile(
            "(?i).*(label|column|name|header|regex|pattern|env|envvar|property|prop|field|param|path|url|hint|prompt|message|msg)$");

    @Override
    public String id() {
        return "HARDCODED_SECRET";
    }

    @Override
    public Optional<Finding> check(String path, int line, CodeLine code) {
        // match on the unmasked text: we need to see the literal's value
        Matcher m = ASSIGNMENT.matcher(code.text());
        while (m.find()) {
            String name = m.group(1);
            String value = m.group(4);
            if (DESCRIPTIVE_SUFFIX.matcher(name).matches()
                    || value.length() < 4
                    || value.contains(" ")
                    || value.startsWith("${")) {
                continue;
            }
            String shown = code.text().trim().replace("\"" + value + "\"", "\"" + mask(value) + "\"");
            return Optional.of(new Finding(id(), Severity.ERROR, path, line,
                    "Looks like a secret written directly in the code.",
                    "Read it from an environment variable or Spring config, e.g. @Value(\"${app.api-key}\").",
                    shown));
        }
        return Optional.empty();
    }

    /** "sk-live-123" -> "sk*********" */
    static String mask(String value) {
        return value.substring(0, 2) + "*".repeat(value.length() - 2);
    }
}
