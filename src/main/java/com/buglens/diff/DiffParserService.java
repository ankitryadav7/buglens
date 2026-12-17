package com.buglens.diff;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

/**
 * Turns a unified diff (the text GitHub returns for a pull request with
 * "Accept: application/vnd.github.diff") into a list of FileDiff objects.
 *
 * Only the parts BugLens needs are read: file paths, change type, hunks and
 * the line numbers of each added/removed/context line.
 */
@Service
public class DiffParserService {

    // @@ -12,7 +12,9 @@ optional section heading
    // The ",count" part is optional; a missing count means 1.
    private static final Pattern HUNK_HEADER =
            Pattern.compile("^@@ -(\\d+)(?:,(\\d+))? \\+(\\d+)(?:,(\\d+))? @@.*$");

    // diff --git a/src/Foo.java b/src/Foo.java
    private static final Pattern GIT_HEADER = Pattern.compile("^diff --git a/(.+) b/(.+)$");

    public List<FileDiff> parse(String diff) {
        if (diff == null || diff.isBlank()) {
            return List.of();
        }

        List<FileDiff> files = new ArrayList<>();
        FileBuilder file = null;
        HunkBuilder hunk = null;

        // split on \n and drop a trailing \r so Windows line endings also work.
        // A diff that ends with \n gives one extra "" at the end: skip it, otherwise
        // it would count as an empty context line and hide a hunk cut short by one line.
        String[] rawLines = diff.split("\n", -1);
        int end = rawLines.length;
        if (end > 0 && rawLines[end - 1].isEmpty()) {
            end--;
        }
        for (int i = 0; i < end; i++) {
            String raw = rawLines[i];
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;

            if (line.startsWith("diff --git ")) {
                closeHunk(file, hunk);
                hunk = null;
                if (file != null) {
                    files.add(file.build());
                }
                file = new FileBuilder();
                setPathsFromGitHeader(file, line);
                continue;
            }

            if (file == null) {
                continue; // text before the first "diff --git" (e.g. email headers) is ignored
            }

            // Inside a hunk: count down remaining lines so a "--- x" content line
            // is not mistaken for a file header.
            if (hunk != null && !hunk.isComplete()) {
                if (line.startsWith("\\")) {
                    continue; // "\ No newline at end of file"
                }
                hunk.add(line);
                continue;
            }

            if (line.startsWith("@@")) {
                closeHunk(file, hunk);
                hunk = startHunk(line);
            } else if (line.startsWith("\\")) {
                // "\ No newline at end of file" right after a completed hunk
            } else if (line.startsWith("new file mode")) {
                file.changeType = FileDiff.ChangeType.ADDED;
            } else if (line.startsWith("deleted file mode")) {
                file.changeType = FileDiff.ChangeType.DELETED;
            } else if (line.startsWith("rename from ")) {
                file.changeType = FileDiff.ChangeType.RENAMED;
                file.oldPath = line.substring("rename from ".length());
            } else if (line.startsWith("rename to ")) {
                file.changeType = FileDiff.ChangeType.RENAMED;
                file.newPath = line.substring("rename to ".length());
            } else if (line.startsWith("Binary files ") || line.equals("GIT binary patch")) {
                file.binary = true;
            } else if (line.startsWith("--- ")) {
                file.oldPath = stripPrefix(line.substring(4), "a/");
            } else if (line.startsWith("+++ ")) {
                file.newPath = stripPrefix(line.substring(4), "b/");
            }
            // other header lines (index ..., similarity index ...) are not needed
        }

        closeHunk(file, hunk);
        if (file != null) {
            files.add(file.build());
        }
        return files;
    }

    /**
     * "diff --git a/X b/Y". If a path itself contains " b/", the regex alone can
     * split it wrongly, so first try the common case where X and Y are the same.
     * Later "---", "+++" and "rename" lines overwrite these paths when present.
     */
    private static void setPathsFromGitHeader(FileBuilder file, String line) {
        String rest = line.substring("diff --git ".length());
        int half = (rest.length() - 1) / 2; // "a/P b/P": two equal halves around one space
        if (rest.length() % 2 == 1 && rest.charAt(half) == ' ') {
            String left = rest.substring(0, half);
            String right = rest.substring(half + 1);
            if (left.startsWith("a/") && right.startsWith("b/") && left.substring(2).equals(right.substring(2))) {
                file.oldPath = left.substring(2);
                file.newPath = right.substring(2);
                return;
            }
        }
        Matcher m = GIT_HEADER.matcher(line);
        if (m.matches()) {
            file.oldPath = m.group(1);
            file.newPath = m.group(2);
        }
    }

    private static HunkBuilder startHunk(String header) {
        Matcher m = HUNK_HEADER.matcher(header);
        if (!m.matches()) {
            throw new DiffParseException("Bad hunk header: " + header);
        }
        int oldStart = Integer.parseInt(m.group(1));
        int oldCount = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
        int newStart = Integer.parseInt(m.group(3));
        int newCount = m.group(4) == null ? 1 : Integer.parseInt(m.group(4));
        return new HunkBuilder(oldStart, oldCount, newStart, newCount);
    }

    private static void closeHunk(FileBuilder file, HunkBuilder hunk) {
        if (file != null && hunk != null) {
            file.hunks.add(hunk.build());
        }
    }

    /** "/dev/null" means the file does not exist on that side. */
    private static String stripPrefix(String path, String prefix) {
        if (path.equals("/dev/null")) {
            return null;
        }
        // git may add a tab and timestamp after the path in some diff formats
        int tab = path.indexOf('\t');
        if (tab >= 0) {
            path = path.substring(0, tab);
        }
        return path.startsWith(prefix) ? path.substring(prefix.length()) : path;
    }

    private static final class FileBuilder {
        String oldPath;
        String newPath;
        FileDiff.ChangeType changeType = FileDiff.ChangeType.MODIFIED;
        boolean binary;
        final List<Hunk> hunks = new ArrayList<>();

        FileDiff build() {
            // "--- /dev/null" / "+++ /dev/null" are the final word on add/delete
            if (oldPath == null && newPath != null) {
                changeType = FileDiff.ChangeType.ADDED;
            } else if (newPath == null && oldPath != null) {
                changeType = FileDiff.ChangeType.DELETED;
            }
            if (changeType == FileDiff.ChangeType.ADDED) {
                oldPath = null;
            } else if (changeType == FileDiff.ChangeType.DELETED) {
                newPath = null;
            }
            return new FileDiff(oldPath, newPath, changeType, binary, hunks);
        }
    }

    private static final class HunkBuilder {
        final int oldStart;
        final int oldCount;
        final int newStart;
        final int newCount;
        int oldSeen;
        int newSeen;
        final List<DiffLine> lines = new ArrayList<>();

        HunkBuilder(int oldStart, int oldCount, int newStart, int newCount) {
            this.oldStart = oldStart;
            this.oldCount = oldCount;
            this.newStart = newStart;
            this.newCount = newCount;
        }

        boolean isComplete() {
            return oldSeen >= oldCount && newSeen >= newCount;
        }

        void add(String line) {
            char marker = line.isEmpty() ? ' ' : line.charAt(0);
            String content = line.isEmpty() ? "" : line.substring(1);
            switch (marker) {
                case '+' -> {
                    lines.add(new DiffLine(DiffLine.Type.ADDED, content, null, newStart + newSeen));
                    newSeen++;
                }
                case '-' -> {
                    lines.add(new DiffLine(DiffLine.Type.REMOVED, content, oldStart + oldSeen, null));
                    oldSeen++;
                }
                case ' ' -> {
                    lines.add(new DiffLine(DiffLine.Type.CONTEXT, content, oldStart + oldSeen, newStart + newSeen));
                    oldSeen++;
                    newSeen++;
                }
                default -> throw new DiffParseException("Unexpected line inside hunk: " + line);
            }
        }

        Hunk build() {
            if (!isComplete()) {
                throw new DiffParseException("Hunk at +" + newStart + " is truncated: expected "
                        + oldCount + " old / " + newCount + " new lines, got " + oldSeen + " / " + newSeen);
            }
            return new Hunk(oldStart, oldCount, newStart, newCount, lines);
        }
    }
}
