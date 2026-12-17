package com.buglens.llm;

/**
 * Sends one prompt to a language model and returns its text reply.
 * An interface so tests use a fake and the real provider can be swapped.
 */
public interface LlmClient {

    String complete(String prompt);
}
