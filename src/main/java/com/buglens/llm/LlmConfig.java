package com.buglens.llm;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * LLM review is optional: the beans exist only when GEMINI_API_KEY is set.
 * Without a key, BugLens still runs the static rules, and CI needs no secret.
 */
@Configuration
@ConditionalOnExpression("!'${buglens.gemini.api-key:}'.isBlank()")
public class LlmConfig {

    @Bean
    LlmClient geminiClient(RestClient.Builder builder,
                           @Value("${buglens.gemini.base-url}") String baseUrl,
                           @Value("${buglens.gemini.api-key}") String apiKey,
                           @Value("${buglens.gemini.model}") String model) {
        return new GeminiClient(builder, baseUrl, apiKey, model);
    }

    @Bean
    LlmReviewService llmReviewService(LlmClient client, ObjectMapper json) {
        return new LlmReviewService(client, json);
    }
}
