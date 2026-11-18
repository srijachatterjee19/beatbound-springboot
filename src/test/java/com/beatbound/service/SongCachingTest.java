package com.beatbound.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;

import com.beatbound.config.CacheConfig;
import com.beatbound.dto.SongDto;
import com.beatbound.dto.SongPage;
import com.beatbound.exception.SongNotFoundException;

/** Tests use the in-memory "simple" cache (see test application.properties); the keys are the same as in Redis. */
@SpringBootTest
class SongCachingTest {

    @Autowired
    SongService songService;

    @Autowired
    CacheManager cacheManager;

    @Test
    void songIsCachedById() {
        SongDto first = songService.getSong("5");
        SongDto cached = cacheManager.getCache(CacheConfig.SONGS).get("5", SongDto.class);

        assertThat(cached).isEqualTo(first);
        assertThat(songService.getSong("5")).isSameAs(cached); // served from the cache
    }

    @Test
    void pagesAndSearchesAreCachedByArguments() {
        songService.getSongs(2, 3);
        songService.search("bensound", 1, 4);

        assertThat(cacheManager.getCache(CacheConfig.SONG_PAGES).get("2:3", SongPage.class)).isNotNull();
        assertThat(cacheManager.getCache(CacheConfig.SONG_SEARCH).get("bensound:1:4", SongPage.class))
                .extracting(SongPage::page, SongPage::size)
                .containsExactly(1, 4);
    }

    @Test
    void missingSongIsNotCached() {
        assertThatThrownBy(() -> songService.getSong("nope")).isInstanceOf(SongNotFoundException.class);
        assertThat(cacheManager.getCache(CacheConfig.SONGS).get("nope")).isNull();
    }

    @Test
    void likePatternEscapesWildcards() {
        assertThat(SongService.likePattern("50%_off\\")).isEqualTo("%50\\%\\_off\\\\%");
    }
}
