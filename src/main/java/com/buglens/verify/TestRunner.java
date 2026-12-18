package com.buglens.verify;

import java.nio.file.Path;

/** Runs the target repository's tests in the given directory. */
public interface TestRunner {
    TestRunResult runTests(Path repoDir);

    /** Outcome of one test command execution. */
    record TestRunResult(boolean passed, int exitCode, boolean timedOut, String output) {
    }
}
