package com.buglens.web;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.buglens.diff.DiffParserService;
import com.buglens.diff.FileDiff;

/**
 * Debug endpoint: paste a raw diff, get the parsed structure back as JSON.
 *   curl -X POST localhost:8080/api/diff/parse -H "Content-Type: text/plain" --data-binary @my.diff
 */
@RestController
@RequestMapping("/api/diff")
public class DiffController {

    private final DiffParserService parser;

    public DiffController(DiffParserService parser) {
        this.parser = parser;
    }

    @PostMapping(value = "/parse", consumes = MediaType.TEXT_PLAIN_VALUE)
    public List<FileDiff> parse(@RequestBody String diff,
                                @RequestParam(defaultValue = "false") boolean javaOnly) {
        List<FileDiff> files = parser.parse(diff);
        return javaOnly ? files.stream().filter(FileDiff::isJava).toList() : files;
    }
}
