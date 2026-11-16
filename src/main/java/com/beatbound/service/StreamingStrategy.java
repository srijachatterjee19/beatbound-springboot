package com.beatbound.service;

import org.springframework.http.ResponseEntity;

/**
 * How /api/music/stream/{id} delivers audio. Exactly one implementation is active,
 * chosen by beatbound.storage.use-local (env USE_LOCAL).
 */
public interface StreamingStrategy {

    /** @param id an already-validated song id; the object/file name is "{id}.mp3" */
    ResponseEntity<?> stream(String id);
}
