package com.buglens.diff;

import java.util.List;

/**
 * One "@@ -oldStart,oldCount +newStart,newCount @@" block of a diff.
 */
public record Hunk(int oldStart, int oldCount, int newStart, int newCount, List<DiffLine> lines) {

    public Hunk {
        lines = List.copyOf(lines);
    }
}
