package com.buglens.web;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.buglens.diff.DiffParseException;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(DiffParseException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> badDiff(DiffParseException e) {
        return Map.of("error", e.getMessage());
    }
}
