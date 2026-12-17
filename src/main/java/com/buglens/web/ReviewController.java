package com.buglens.web;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.buglens.analysis.Finding;
import com.buglens.analysis.StaticAnalysisService;
import com.buglens.diff.DiffParserService;
import com.buglens.diff.FileDiff;
import com.buglens.llm.LlmReviewService;

/**
 *   git diff > my.diff
 *   curl -X POST localhost:8080/api/review/static -H "Content-Type: text/plain" --data-binary @my.diff
 *   curl -X POST localhost:8080/api/review/full   -H "Content-Type: text/plain" --data-binary @my.diff
 */
@RestController
@RequestMapping("/api/review")
public class ReviewController {

    private final DiffParserService parser;
    private final StaticAnalysisService analyzer;
    private final ObjectProvider<LlmReviewService> llm; // empty when no API key is set

    public ReviewController(DiffParserService parser, StaticAnalysisService analyzer,
                            ObjectProvider<LlmReviewService> llm) {
        this.parser = parser;
        this.analyzer = analyzer;
        this.llm = llm;
    }

    @PostMapping(value = "/static", consumes = MediaType.TEXT_PLAIN_VALUE)
    public List<Finding> staticReview(@RequestBody String diff) {
        return analyzer.analyze(parser.parse(diff));
    }

    /** Static rules + LLM review. 503 if the LLM is not configured. */
    @PostMapping(value = "/full", consumes = MediaType.TEXT_PLAIN_VALUE)
    public List<Finding> fullReview(@RequestBody String diff) {
        LlmReviewService llmService = llm.getIfAvailable();
        if (llmService == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "LLM review is off: set GEMINI_API_KEY and restart");
        }
        List<FileDiff> files = parser.parse(diff);
        List<Finding> all = new ArrayList<>(analyzer.analyze(files));
        all.addAll(llmService.review(files));
        all.sort(Comparator.comparing(Finding::path).thenComparingInt(Finding::line));
        return all;
    }
}
