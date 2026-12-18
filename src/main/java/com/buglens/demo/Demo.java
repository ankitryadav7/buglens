package com.buglens.demo;

import java.math.BigDecimal;

/** Demo file with intentional bugs, to show BugLens commenting on a PR. Do not merge. */
public class Demo {

    boolean isAdmin(String role) {
        return role == "admin";
    }

    BigDecimal fee() {
        return new BigDecimal(0.1);
    }

    void load() {
        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
        }
    }
}
