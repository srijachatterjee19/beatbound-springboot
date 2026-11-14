package com.beatbound.song;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Song catalogue, loaded once at startup from classpath:data/songs.json. */
@Repository
public class SongRepository {

    private final List<Song> songs;
    private final Map<String, Song> byId;

    public SongRepository(ObjectMapper mapper) throws IOException {
        try (InputStream in = new ClassPathResource("data/songs.json").getInputStream()) {
            this.songs = List.copyOf(mapper.readValue(in, new TypeReference<List<Song>>() {}));
        }
        this.byId = songs.stream().collect(Collectors.toUnmodifiableMap(Song::id, Function.identity()));
    }

    public List<Song> findAll() {
        return songs;
    }

    public Optional<Song> findById(String id) {
        return Optional.ofNullable(byId.get(id));
    }
}
