package com.buglens.verify;

/** Result of trying to verify a suggested fix by running tests. */
public enum VerificationStatus {
    /** Fix applied cleanly and the test suite exited with code 0. */
    VERIFIED,
    /** Fix applied, but tests failed, timed out, or could not run. */
    FAILED,
    /** Fix could not be applied (stale diff, missing file, bad line, or blank suggestion). */
    NOT_APPLIED
}
