package com.beatbound.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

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
    void nonNumericPagingIsBadRequestNotServerError() throws Exception {
        mvc.perform(get("/api/music/songs").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("page has an invalid value"));
        mvc.perform(get("/api/music/songs").param("size", "1.5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("size has an invalid value"));
        mvc.perform(get("/api/music/songs/search").param("q", "dream").param("page", "x"))
                .andExpect(status().isBadRequest());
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

    // --- keyset (cursor) pagination ---

    /** Follows nextCursor from the first page until there is none; returns every id seen, in order. */
    private List<String> walkWithCursor(String path, String q, int size) throws Exception {
        List<String> ids = new ArrayList<>();
        String cursor = null;
        do {
            MockHttpServletRequestBuilder request = get(path).param("size", String.valueOf(size));
            if (q != null) request.param("q", q);
            if (cursor != null) request.param("cursor", cursor);
            String json = mvc.perform(request)
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            ids.addAll(JsonPath.read(json, "$.data[*].id"));
            boolean hasNext = JsonPath.read(json, "$.hasNext");
            cursor = hasNext ? JsonPath.read(json, "$.nextCursor") : null;
        } while (cursor != null);
        return ids;
    }

    @Test
    void cursorWalksWholeCatalogueInOrder() throws Exception {
        List<String> expected = IntStream.rangeClosed(1, 120).mapToObj(String::valueOf).toList();
        // 120 songs in pages of 7: the last page is partial (1 song), nothing skipped or repeated
        assertThat(walkWithCursor("/api/music/songs", null, 7)).isEqualTo(expected);
    }

    @Test
    void cursorPageMatchesOffsetPage() throws Exception {
        String first = mvc.perform(get("/api/music/songs").param("size", "5"))
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(first, "$.nextCursor");

        mvc.perform(get("/api/music/songs").param("cursor", cursor).param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(5))
                .andExpect(jsonPath("$.data[0].id").value("6"))
                .andExpect(jsonPath("$.data[4].id").value("10"))
                .andExpect(jsonPath("$.page").doesNotExist())
                .andExpect(jsonPath("$.hasNext").value(true))
                .andExpect(jsonPath("$.nextCursor").isString());
    }

    @Test
    void lastPageHasNoCursor() throws Exception {
        mvc.perform(get("/api/music/songs").param("page", "23").param("size", "5"))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void searchPagesWithCursor() throws Exception {
        List<String> byCursor = walkWithCursor("/api/music/songs/search", "bensound", 4);
        // Same songs, in the same order, as one big offset page
        String all = mvc.perform(get("/api/music/songs/search").param("q", "bensound").param("size", "100"))
                .andReturn().getResponse().getContentAsString();
        List<String> expected = JsonPath.read(all, "$.data[*].id");
        assertThat(expected).hasSizeGreaterThan(4);
        assertThat(byCursor).isEqualTo(expected);
    }

    @Test
    void rejectsBadCursor() throws Exception {
        mvc.perform(get("/api/music/songs").param("cursor", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid cursor"));
        mvc.perform(get("/api/music/songs").param("cursor", "-1")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/music/songs/search").param("q", "dream").param("cursor", "x"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/music/songs").param("cursor", "4").param("page", "1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("use either page or cursor, not both"));
    }
}
