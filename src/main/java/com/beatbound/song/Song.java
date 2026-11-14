package com.beatbound.song;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record Song(
        String id,
        String title,
        String artist,
        String album,
        String genre,
        Integer duration,
        String file,
        String source,
        License license,
        List<String> tags,
        int plays,
        int likes,
        boolean fileThere) {
}
