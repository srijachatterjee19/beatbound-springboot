package com.beatbound.service;

import java.nio.file.Files;
import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import com.beatbound.config.BeatboundProperties;
import com.beatbound.exception.SongNotFoundException;

/**
 * Streams MP3s from the local songs directory.
 *
 * Returning a Resource lets Spring MVC handle HTTP Range for us: no Range header gives 200 with
 * the full file, "Range: bytes=a-b" gives 206 + Content-Range with only that slice, and an
 * unsatisfiable range gives 416. Accept-Ranges: bytes is added automatically. The file is copied
 * to the socket in chunks, never loaded fully into memory.
 */
@Component
@ConditionalOnProperty(prefix = "beatbound.storage", name = "use-local", havingValue = "true")
public class LocalStreamingStrategy implements StreamingStrategy {

    private static final Logger log = LoggerFactory.getLogger(LocalStreamingStrategy.class);
    static final MediaType AUDIO_MPEG = MediaType.parseMediaType("audio/mpeg");

    private final Path songsDir;

    public LocalStreamingStrategy(BeatboundProperties properties) {
        this.songsDir = properties.storage().localDir().toAbsolutePath().normalize();
        log.info("Streaming strategy: LOCAL (dir={}). This server sends the audio itself.", songsDir);
    }

    @Override
    public ResponseEntity<FileSystemResource> stream(String id) {
        Path file = songsDir.resolve(id + ".mp3").normalize();
        if (!file.startsWith(songsDir) || !Files.isRegularFile(file)) {
            throw new SongNotFoundException(id);
        }
        // One line per request: a single play is several requests (the first load, then one per seek)
        log.info("Streaming song {} from local file {}", id, file.getFileName());
        return ResponseEntity.ok().contentType(AUDIO_MPEG).body(new FileSystemResource(file));
    }
}
