package com.beatbound.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.beatbound.model.Song;

/**
 * What the API returns for a song (same JSON shape as before), and what gets cached in Redis.
 *
 * Why not return the entity: a JPA entity is tied to the database session (its tags are a lazy
 * Hibernate collection), so it can't safely be serialized after the transaction ends or stored in
 * Redis and read back. A record is plain, immutable data: build it inside the transaction, then
 * cache and serialize it freely.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SongDto(
        String id,
        String title,
        String artist,
        String album,
        String genre,
        Integer duration,
        String file,
        String source,
        String license,
        List<String> tags,
        int plays,
        int likes,
        boolean fileThere) {

    /** Must run inside a transaction: reading the tags may load them from the database. */
    public static SongDto from(Song song) {
        return new SongDto(
                song.getId(),
                song.getTitle(),
                song.getArtist(),
                song.getAlbum(),
                song.getGenre(),
                song.getDuration(),
                song.getFile(),
                song.getSource(),
                song.getLicense(),
                List.copyOf(song.getTags()),
                song.getPlays(),
                song.getLikes(),
                song.isFileThere());
    }
}
