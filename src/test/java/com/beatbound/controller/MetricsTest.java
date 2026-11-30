package com.beatbound.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability(tracing = false)
class MetricsTest {

    @Autowired
    MockMvc mvc;

    @Test
    void prometheusEndpointIsAtMetrics() throws Exception {
        mvc.perform(get("/api/music/songs")).andExpect(status().isOk());

        mvc.perform(get("/metrics"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("http_server_requests_seconds_bucket")))
                .andExpect(content().string(containsString("le=\"0.005\"")));
    }

    @Test
    void requestsAreTaggedWithPagingMode() throws Exception {
        mvc.perform(get("/api/music/songs").param("page", "1")).andExpect(status().isOk());
        mvc.perform(get("/api/music/songs").param("cursor", "5")).andExpect(status().isOk());
        mvc.perform(get("/api/music/songs/search").param("q", "dream").param("cursor", "5"))
                .andExpect(status().isOk());
        mvc.perform(get("/health")).andExpect(status().isOk());

        mvc.perform(get("/metrics"))
                .andExpect(status().isOk())
                .andExpect(content().string(matchesPattern(seriesWith("offset", "/api/music/songs"))))
                .andExpect(content().string(matchesPattern(seriesWith("cursor", "/api/music/songs"))))
                .andExpect(content().string(matchesPattern(seriesWith("cursor", "/api/music/songs/search"))))
                .andExpect(content().string(matchesPattern(seriesWith("none", "/health"))));
    }

    /** A request-count series with these paging and uri labels (Prometheus sorts labels by name). */
    private static String seriesWith(String paging, String uri) {
        return "(?s).*http_server_requests_seconds_count\\{[^}]*paging=\"" + paging + "\"[^}]*uri=\"" + uri + "\".*";
    }

    @Test
    void summaryReportsStreamLatencyBuckets() throws Exception {
        // Song 999 has no file -> 404, but it still counts as a stream request
        mvc.perform(get("/api/music/stream/999"));
        mvc.perform(get("/api/music/stream/999"));

        mvc.perform(get("/metrics/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRequests").isNumber())
                .andExpect(jsonPath("$.p95_range_ms.le").exists())
                .andExpect(jsonPath("$.p99_range_ms.prev").exists());
    }
}
