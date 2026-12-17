package com.buglens.analysis;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;

import com.buglens.diff.DiffLine;
import com.buglens.diff.FileDiff;
import com.buglens.diff.Hunk;

/**
 * Runs every Rule on every ADDED line of every main-code .java file in a diff.
 * Only added lines are checked: BugLens reviews the change, not the whole file.
 * Test code is skipped: tests often contain fake secrets and System.out on purpose.
 */
@Service
public class StaticAnalysisService {

    private final List<Rule> rules;

    // Spring injects every @Component that implements Rule
    public StaticAnalysisService(List<Rule> rules) {
        this.rules = List.copyOf(rules);
    }

    public List<Finding> analyze(List<FileDiff> files) {
        List<Finding> findings = new ArrayList<>();
        for (FileDiff file : files) {
            if (!file.isJava() || file.binary() || isTestCode(file.path())) {
                continue;
            }
            for (Hunk hunk : file.hunks()) {
                analyzeHunk(file.path(), hunk, findings);
            }
        }
        findings.sort(Comparator.comparing(Finding::path)
                .thenComparingInt(Finding::line)
                .thenComparing(Finding::ruleId));
        return findings;
    }

    private void analyzeHunk(String path, Hunk hunk, List<Finding> findings) {
        List<DiffLine> lines = hunk.lines();
        for (int i = 0; i < lines.size(); i++) {
            DiffLine line = lines.get(i);
            if (line.type() != DiffLine.Type.ADDED) {
                continue;
            }
            String text = CodeText.stripComments(line.content());
            if (text.isBlank()) {
                continue;
            }
            CodeLine code = new CodeLine(text, CodeText.maskStrings(text), nextAddedLine(lines, i));
            for (Rule rule : rules) {
                rule.check(path, line.newLine(), code).ifPresent(findings::add);
            }
        }
    }

    /** Masked text of the line right after index i, if it is also an added line. */
    private static String nextAddedLine(List<DiffLine> lines, int i) {
        if (i + 1 < lines.size() && lines.get(i + 1).type() == DiffLine.Type.ADDED) {
            return CodeText.maskStrings(CodeText.stripComments(lines.get(i + 1).content()));
        }
        return "";
    }

    static boolean isTestCode(String path) {
        return path.startsWith("src/test/") || path.contains("/src/test/");
    }
}
