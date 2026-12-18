package com.buglens.github;

/**
 * One inline review comment for GitHub's Create a Review API.
 * {@code side} is always {@code "RIGHT"} because BugLens reports line numbers in the new file.
 */
public record PrComment(String path, int line, String side, String body) {
}
