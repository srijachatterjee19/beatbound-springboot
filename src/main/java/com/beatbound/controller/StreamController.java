package com.beatbound.controller;

import java.util.regex.Pattern;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.beatbound.exception.SongNotFoundException;
import com.beatbound.service.StreamingStrategy;

@RestController
public class StreamController {

    /** Ids become file names / S3 keys, so allow only safe characters (no "/", "..", etc.). */
    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private final StreamingStrategy strategy;

    public StreamController(StreamingStrategy strategy) {
        this.strategy = strategy;
    }

    @GetMapping("/api/music/stream/{id}")
    public ResponseEntity<?> stream(@PathVariable String id) {
        if (!VALID_ID.matcher(id).matches()) {
            throw new SongNotFoundException(id);
        }
        return strategy.stream(id);
    }
}
