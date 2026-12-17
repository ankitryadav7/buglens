package com.buglens.diff;

import java.util.List;

/**
 * All changes to one file in a unified diff.
 * oldPath is null for a new file, newPath is null for a deleted file.
 */
public record FileDiff(String oldPath, String newPath, ChangeType changeType, boolean binary, List<Hunk> hunks) {

    public enum ChangeType { ADDED, DELETED, MODIFIED, RENAMED }

    public FileDiff {
        hunks = List.copyOf(hunks);
    }

    /** Path to show in review comments: the new path, or the old one if the file was deleted. */
    public String path() {
        return newPath != null ? newPath : oldPath;
    }

    public boolean isJava() {
        return path().endsWith(".java");
    }

    /** Only the lines this change added. A reviewer comments on these. */
    public List<DiffLine> addedLines() {
        return hunks.stream()
                .flatMap(h -> h.lines().stream())
                .filter(l -> l.type() == DiffLine.Type.ADDED)
                .toList();
    }
}
