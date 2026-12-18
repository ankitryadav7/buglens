package com.buglens.verify;

import com.buglens.analysis.Finding;

/**
 * Outcome of verifying one Finding's suggested fix against a repository.
 *
 * @param finding the finding that was checked
 * @param status  VERIFIED, FAILED, or NOT_APPLIED
 * @param detail  short human-readable reason (used in logs and PR comments)
 */
public record VerificationResult(Finding finding, VerificationStatus status, String detail) {
}
