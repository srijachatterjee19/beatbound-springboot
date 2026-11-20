package com.beatbound.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;

import com.beatbound.dto.SongDto;
import com.beatbound.model.Song;
import com.beatbound.repository.SongRepository;

@SpringBootTest
class SongDataLoaderTest {

    @Autowired
    SongRepository repository;

    @Autowired
    SongDataLoader loader;

    @Test
    void seedsAllSongsFromJson() {
        assertThat(repository.count()).isEqualTo(120);
    }

    @Test
    void runningAgainDoesNotDuplicate() throws Exception {
        loader.run(new DefaultApplicationArguments());
        assertThat(repository.count()).isEqualTo(120);
    }

    @Test
    void roundTripsLicenseAndTagsInOrder() {
        Song song = repository.findWithTagsById("1").orElseThrow();
        assertThat(song.getTitle()).isEqualTo("Flushed");
        assertThat(song.getTags()).containsExactly("electronic", "ambient", "instrumental");
        assertThat(song.getLicense()).isEqualTo("CC BY-NC-ND");
    }

    @Autowired
    SongService songService;

    @Test
    void keepsCatalogueOrder() {
        assertThat(songService.getSongs(0, 100).items()).extracting(SongDto::id)
                .startsWith("1", "2", "3")
                .endsWith("99", "100");
        assertThat(songService.getSongs(1, 100).items()).extracting(SongDto::id)
                .startsWith("101")
                .endsWith("119", "120");
    }
}
