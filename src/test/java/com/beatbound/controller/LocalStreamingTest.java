package com.beatbound.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class LocalStreamingTest {

    @TempDir
    static Path songsDir;

    static final byte[] AUDIO = new byte[1000];

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("beatbound.storage.local-dir", () -> songsDir.toString());
    }

    @BeforeAll
    static void writeFakeSong() throws IOException {
        for (int i = 0; i < AUDIO.length; i++) {
            AUDIO[i] = (byte) i;
        }
        Files.write(songsDir.resolve("1.mp3"), AUDIO);
    }

    @Autowired
    MockMvc mvc;

    @Test
    void noRangeReturnsWholeFile() throws Exception {
        byte[] body = mvc.perform(get("/api/music/stream/1"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "audio/mpeg"))
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andExpect(header().longValue(HttpHeaders.CONTENT_LENGTH, 1000))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(body).isEqualTo(AUDIO);
    }

    @Test
    void rangeReturnsPartialContent() throws Exception {
        byte[] body = mvc.perform(get("/api/music/stream/1").header(HttpHeaders.RANGE, "bytes=10-19"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 10-19/1000"))
                .andExpect(header().longValue(HttpHeaders.CONTENT_LENGTH, 10))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(body).isEqualTo(Arrays.copyOfRange(AUDIO, 10, 20));
    }

    @Test
    void openEndedRangeReturnsRestOfFile() throws Exception {
        mvc.perform(get("/api/music/stream/1").header(HttpHeaders.RANGE, "bytes=900-"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 900-999/1000"));
    }

    @Test
    void unsatisfiableRangeIs416() throws Exception {
        mvc.perform(get("/api/music/stream/1").header(HttpHeaders.RANGE, "bytes=5000-"))
                .andExpect(status().isRequestedRangeNotSatisfiable());
    }

    @Test
    void missingFileIs404() throws Exception {
        mvc.perform(get("/api/music/stream/3")).andExpect(status().isNotFound());
    }

    @Test
    void unsafeIdIs404() throws Exception {
        mvc.perform(get("/api/music/stream/..")).andExpect(status().isNotFound());
        mvc.perform(get("/api/music/stream/1.mp3")).andExpect(status().isNotFound());
    }
}
