package com.beatbound.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SongControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void rootSaysApiIsWorking() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string("API is working ✅"));
    }

    @Test
    void listsAllSongs() throws Exception {
        mvc.perform(get("/api/music/songs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.count").value(20))
                .andExpect(jsonPath("$.data[0].title").value("Flushed"))
                .andExpect(jsonPath("$.data[0].license").value("CC BY-NC-ND"));
    }

    @Test
    void getsOneSong() throws Exception {
        mvc.perform(get("/api/music/songs/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.title").value("Dreamy 4"))
                .andExpect(jsonPath("$.data.license").value("CC BY-NC"))
                .andExpect(jsonPath("$.data.duration").doesNotExist());
    }

    @Test
    void unknownSongIs404() throws Exception {
        mvc.perform(get("/api/music/songs/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Song not found"));
    }

    @Test
    void unknownPathStays404() throws Exception {
        mvc.perform(get("/nope")).andExpect(status().isNotFound());
    }

    // --- pagination ---

    @Test
    void firstPageByDefault() throws Exception {
        mvc.perform(get("/api/music/songs"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.count").value(20))
                .andExpect(jsonPath("$.hasNext").value(true));
    }

    @Test
    void pagesInCatalogueOrder() throws Exception {
        mvc.perform(get("/api/music/songs").param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(5))
                .andExpect(jsonPath("$.data[0].id").value("6"))
                .andExpect(jsonPath("$.data[4].id").value("10"))
                .andExpect(jsonPath("$.data[0].tags").isArray())
                .andExpect(jsonPath("$.hasNext").value(true));
    }

    @Test
    void lastPageHasNoNext() throws Exception {
        // songs.json has 120 songs: page 23 of 5 is ids 116-120
        mvc.perform(get("/api/music/songs").param("page", "23").param("size", "5"))
                .andExpect(jsonPath("$.count").value(5))
                .andExpect(jsonPath("$.data[4].id").value("120"))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void rejectsBadPaging() throws Exception {
        mvc.perform(get("/api/music/songs").param("size", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("size must be 1-100"));
        mvc.perform(get("/api/music/songs").param("size", "0")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/music/songs").param("page", "-1")).andExpect(status().isBadRequest());
    }

    // --- search ---

    @Test
    void searchMatchesPartOfTitleIgnoringCase() throws Exception {
        mvc.perform(get("/api/music/songs/search").param("q", "FLUSH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Flushed"));
    }

    @Test
    void searchMatchesArtistAndAlbum() throws Exception {
        mvc.perform(get("/api/music/songs/search").param("q", "zabris"))
                .andExpect(jsonPath("$.data[0].id").value("3"));
        mvc.perform(get("/api/music/songs/search").param("q", "cinematic"))
                .andExpect(jsonPath("$.count").value(3))
                .andExpect(jsonPath("$.data[0].id").value("12"))
                .andExpect(jsonPath("$.data[2].id").value("14"));
    }

    @Test
    void searchIsPaged() throws Exception {
        mvc.perform(get("/api/music/songs/search").param("q", "bensound").param("size", "5"))
                .andExpect(jsonPath("$.count").value(5))
                .andExpect(jsonPath("$.hasNext").value(true));
    }

    @Test
    void wildcardsInQueryAreLiteral() throws Exception {
        // Unescaped, "%%%" would be LIKE '%%%%%' and match every song
        mvc.perform(get("/api/music/songs/search").param("q", "%%%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void rejectsTooShortQuery() throws Exception {
        mvc.perform(get("/api/music/songs/search").param("q", " ab "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("q must be 3-100 characters"));
        mvc.perform(get("/api/music/songs/search")).andExpect(status().isBadRequest());
    }
}
