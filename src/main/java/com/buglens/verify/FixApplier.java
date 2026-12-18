package com.buglens.verify;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.buglens.analysis.Finding;

/**
 * Applies a Finding's suggested fix by replacing line N of the target file.
 *
 * Safety checks:
 *  - refuses paths that escape the repository root (e.g. "../../etc/passwd")
 *  - refuses to edit if line N no longer matches Finding.code (stale diff)
 */
@Component
public class FixApplier {

    public record ApplyResult(boolean applied, String reason) {
        static ApplyResult ok(String reason) {
            return new ApplyResult(true, reason);
        }

        static ApplyResult notApplied(String reason) {
            return new ApplyResult(false, reason);
        }
    }

    public ApplyResult apply(Path repoRoot, Finding finding) {
        if (finding == null) {
            return ApplyResult.notApplied("Finding is null");
        }
        if (finding.path() == null || finding.path().isBlank()) {
            return ApplyResult.notApplied("Finding path is blank");
        }
        if (finding.line() < 1) {
            return ApplyResult.notApplied("Invalid line number: " + finding.line());
        }
        if (finding.code() == null) {
            return ApplyResult.notApplied("Expected code is missing");
        }
        if (finding.suggestion() == null || finding.suggestion().isBlank()) {
            return ApplyResult.notApplied("Suggested fix is blank");
        }

        Path root = repoRoot.toAbsolutePath().normalize();
        Path target = root.resolve(finding.path()).normalize();
        if (!target.startsWith(root)) {
            return ApplyResult.notApplied("Path escapes repository root: " + finding.path());
        }
        if (!Files.isRegularFile(target)) {
            return ApplyResult.notApplied("File not found: " + finding.path());
        }

        try {
            String content = Files.readString(target, StandardCharsets.UTF_8);
            String eol = content.contains("\r\n") ? "\r\n" : "\n";
            boolean trailingNewline = content.endsWith("\n");

            List<String> lines = new ArrayList<>(Arrays.asList(content.split("\r?\n", -1)));
            if (trailingNewline && !lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
                lines.remove(lines.size() - 1);
            }

            int index = finding.line() - 1;
            if (index >= lines.size()) {
                return ApplyResult.notApplied(
                        "Line " + finding.line() + " is past end of file (" + lines.size() + " lines)");
            }

            String currentLine = lines.get(index);
            if (!currentLine.trim().equals(finding.code().trim())) {
                return ApplyResult.notApplied(
                        "Stale diff: line " + finding.line() + " no longer matches expected code");
            }

            String indent = leadingWhitespace(currentLine);
            String replacement = applyIndent(finding.suggestion(), indent, eol);
            lines.set(index, replacement);

            String updated = String.join(eol, lines) + (trailingNewline ? eol : "");
            Files.writeString(target, updated, StandardCharsets.UTF_8);
            return ApplyResult.ok("Applied fix at line " + finding.line());
        } catch (IOException e) {
            return ApplyResult.notApplied("Failed to update file: " + e.getMessage());
        }
    }

    private static String leadingWhitespace(String line) {
        int i = 0;
        while (i < line.length() && (line.charAt(i) == ' ' || line.charAt(i) == '\t')) {
            i++;
        }
        return line.substring(0, i);
    }

    private static String applyIndent(String suggestion, String indent, String eol) {
        return Arrays.stream(suggestion.split("\r?\n", -1))
                .map(part -> part.isBlank() ? "" : indent + part.stripLeading())
                .collect(Collectors.joining(eol));
    }
}
