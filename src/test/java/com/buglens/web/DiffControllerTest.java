package com.buglens.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.buglens.diff.DiffParserService;

@WebMvcTest(DiffController.class)
@Import(DiffParserService.class)
class DiffControllerTest {

    @Autowired
    MockMvc mvc;

    private static final String DIFF = """
            diff --git a/README.md b/README.md
            --- a/README.md
            +++ b/README.md
            @@ -1 +1 @@
            -old
            +new
            diff --git a/src/A.java b/src/A.java
            --- a/src/A.java
            +++ b/src/A.java
            @@ -1 +1,2 @@
             class A {}
            +// hi
            """;

    @Test
    void returnsParsedFiles() throws Exception {
        mvc.perform(post("/api/diff/parse").contentType(MediaType.TEXT_PLAIN).content(DIFF))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].newPath").value("src/A.java"))
                .andExpect(jsonPath("$[1].hunks[0].lines[1].newLine").value(2));
    }

    @Test
    void javaOnlyFiltersOtherFiles() throws Exception {
        mvc.perform(post("/api/diff/parse?javaOnly=true").contentType(MediaType.TEXT_PLAIN).content(DIFF))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].newPath").value("src/A.java"));
    }

    @Test
    void brokenDiffGives400() throws Exception {
        String broken = """
                diff --git a/A.java b/A.java
                @@ -1,3 +1,3 @@
                 only one line
                """;
        mvc.perform(post("/api/diff/parse").contentType(MediaType.TEXT_PLAIN).content(broken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }
}
