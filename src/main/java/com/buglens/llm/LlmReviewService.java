package com.buglens.llm;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.buglens.analysis.Finding;
import com.buglens.analysis.Severity;
import com.buglens.diff.DiffLine;
import com.buglens.diff.FileDiff;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Asks an LLM to review the added lines of each Java file and turns its JSON
 * answer into Findings.
 *
 * Guard rails, because model output cannot be trusted as-is:
 *  - only line numbers that were actually ADDED in this diff are kept
 *    (a model can invent line numbers; those would put comments in the wrong place)
 *  - a reply that is not valid JSON gives no findings instead of crashing the review
 *  - at most MAX_FINDINGS_PER_FILE per file, so one noisy reply can't flood a PR
 *  - if the API call fails for one file, that file is skipped; static findings still get posted
 */
public class LlmReviewService {

    public static final String RULE_ID = "LLM_REVIEW";
    static final int MAX_FINDINGS_PER_FILE = 5;

    private final LlmClient client;
    private final ObjectMapper json;

    public LlmReviewService(LlmClient client, ObjectMapper json) {
        this.client = client;
        this.json = json;
    }

    public List<Finding> review(List<FileDiff> files) {
        List<Finding> findings = new ArrayList<>();
        for (FileDiff file : files) {
            if (!file.isJava() || file.binary() || file.addedLines().isEmpty()) {
                continue;
            }
            String reply;
            try {
                reply = client.complete(buildPrompt(file));
            } catch (RuntimeException e) {
                // rate limit (429), network error, etc.: skip this file, keep the rest of the review
                continue;
            }
            findings.addAll(parseReply(file, reply));
        }
        return findings;
    }

    static String buildPrompt(FileDiff file) {
        StringBuilder sb = new StringBuilder();
        sb.append("""
                You are reviewing a Java pull request. Below are the lines ADDED to %s,
                each prefixed with its line number in the new file.

                Report only real bugs: wrong logic, null pointer risks, resource leaks,
                concurrency problems, security issues, wrong exception handling.
                Do not report style or formatting.
                If there are no bugs, return [].

                Reply with ONLY a JSON array, no markdown, in this form:
                [{"line": <number from the list below>, "severity": "ERROR|WARNING|INFO",
                  "message": "<what is wrong, one sentence>",
                  "fix": "<the corrected line(s) of Java>"}]

                Added lines:
                """.formatted(file.path()));
        for (DiffLine line : file.addedLines()) {
            sb.append(line.newLine()).append(": ").append(line.content()).append('\n');
        }
        return sb.toString();
    }

    List<Finding> parseReply(FileDiff file, String reply) {
        JsonNode array;
        try {
            array = json.readTree(stripMarkdownFence(reply));
        } catch (JsonProcessingException | IllegalArgumentException e) {
            return List.of();
        }
        if (array == null || !array.isArray()) {
            return List.of();
        }

        Map<Integer, DiffLine> added = file.addedLines().stream()
                .collect(Collectors.toMap(DiffLine::newLine, Function.identity()));
        Set<Integer> seen = new java.util.HashSet<>();
        List<Finding> result = new ArrayList<>();

        for (JsonNode item : array) {
            if (result.size() >= MAX_FINDINGS_PER_FILE) {
                break;
            }
            int line = item.path("line").asInt(-1);
            String message = item.path("message").asText("").trim();
            if (!added.containsKey(line) || message.isEmpty() || !seen.add(line)) {
                continue; // invented line number, empty message, or duplicate
            }
            result.add(new Finding(RULE_ID, parseSeverity(item.path("severity").asText()),
                    file.path(), line, message, item.path("fix").asText("").trim(),
                    added.get(line).content().trim()));
        }
        return result;
    }

    /** Models often wrap JSON in ```json ... ``` even when told not to. */
    static String stripMarkdownFence(String reply) {
        if (reply == null) {
            return "";
        }
        String s = reply.trim();
        if (s.startsWith("```")) {
            int firstNewline = s.indexOf('\n');
            int lastFence = s.lastIndexOf("```");
            if (firstNewline > 0 && lastFence > firstNewline) {
                s = s.substring(firstNewline + 1, lastFence).trim();
            }
        }
        return s;
    }

    static Severity parseSeverity(String s) {
        try {
            return Severity.valueOf(s.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return Severity.WARNING;
        }
    }
}
