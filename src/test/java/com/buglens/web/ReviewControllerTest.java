package com.buglens.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Full Spring context so all @Component rules are wired in, like in production. */
@SpringBootTest(properties = "buglens.gemini.api-key=") // LLM off, even if the dev has a key set
@AutoConfigureMockMvc
class ReviewControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void findsBugsInAddedJavaLines() throws Exception {
        String diff = """
                diff --git a/Pay.java b/Pay.java
                --- a/Pay.java
                +++ b/Pay.java
                @@ -1 +1,3 @@
                 class Pay {
                +    BigDecimal fee = new BigDecimal(0.1);
                +    String apiKey = "sk-live-123";
                """;

        mvc.perform(post("/api/review/static").contentType(MediaType.TEXT_PLAIN).content(diff))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].ruleId").value("BIGDECIMAL_DOUBLE"))
                .andExpect(jsonPath("$[0].line").value(2))
                .andExpect(jsonPath("$[1].ruleId").value("HARDCODED_SECRET"))
                .andExpect(jsonPath("$[1].line").value(3));
    }

    @Test
    void fullReviewIs503WithoutApiKey() throws Exception {
        mvc.perform(post("/api/review/full").contentType(MediaType.TEXT_PLAIN).content("diff --git a/A.java b/A.java\n"))
                .andExpect(status().isServiceUnavailable());
    }
}
