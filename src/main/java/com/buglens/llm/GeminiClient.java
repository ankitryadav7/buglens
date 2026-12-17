package com.buglens.llm;

import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Calls Google's Gemini REST API (generateContent).
 * Docs: https://ai.google.dev/api/generate-content
 *
 * The API key goes in the x-goog-api-key header, never in the URL, so it does
 * not end up in access logs.
 */
public class GeminiClient implements LlmClient {

    private final RestClient http;
    private final String model;

    public GeminiClient(RestClient.Builder builder, String baseUrl, String apiKey, String model) {
        this.http = builder
                .baseUrl(baseUrl)
                .defaultHeader("x-goog-api-key", apiKey)
                .build();
        this.model = model;
    }

    @Override
    public String complete(String prompt) {
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of(
                        "temperature", 0.2,                     // low = more repeatable reviews
                        "responseMimeType", "application/json")); // ask for raw JSON, no prose

        JsonNode reply = http.post()
                .uri("/v1beta/models/{model}:generateContent", model)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        // reply.candidates[0].content.parts[0].text; "" if the model returned nothing (e.g. blocked)
        return reply == null ? "" : reply.path("candidates").path(0)
                .path("content").path("parts").path(0).path("text").asText("");
    }
}
