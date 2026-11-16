package com.beatbound.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.beatbound.model.Song;
import com.beatbound.repository.SongRepository;

/**
 * Seeds the database from classpath:data/songs.json on startup, but only when the songs table
 * is empty. Restarting the app never duplicates rows or overwrites changes made in the DB.
 */
@Component
public class SongDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SongDataLoader.class);
    private static final String SEED_FILE = "data/songs.json";

    private final SongRepository repository;
    private final ObjectMapper mapper;

    public SongDataLoader(SongRepository repository, ObjectMapper mapper) {
        this.repository = repository;
        this.mapper = mapper;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        if (repository.count() > 0) {
            log.info("Songs table already has data, skipping seed");
            return;
        }

        List<Song> songs;
        try (InputStream in = new ClassPathResource(SEED_FILE).getInputStream()) {
            songs = mapper.readValue(in, new TypeReference<List<Song>>() {});
        }

        // Jackson already built the entities; just remember the file order and save them
        for (int i = 0; i < songs.size(); i++) {
            songs.get(i).setSortOrder(i);
        }
        repository.saveAll(songs);
        log.info("Seeded {} songs from {}", songs.size(), SEED_FILE);
    }
}
