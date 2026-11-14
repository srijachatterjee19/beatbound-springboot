package com.beatbound.song;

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
                .andExpect(jsonPath("$.data[0].license.credit_required").value(true));
    }

    @Test
    void getsOneSong() throws Exception {
        mvc.perform(get("/api/music/songs/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.title").value("Dreamy 4"))
                .andExpect(jsonPath("$.data.license.platform_notes").exists())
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
}
