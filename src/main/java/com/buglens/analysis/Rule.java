package com.buglens.analysis;

import java.util.Optional;

/**
 * A static check that looks at one added Java line at a time.
 * Line-based on purpose: simple to read and test. It can miss cases that span
 * several lines, which the LLM step (Step 4) is meant to catch.
 */
public interface Rule {

    String id();

    Optional<Finding> check(String path, int line, CodeLine code);
}
