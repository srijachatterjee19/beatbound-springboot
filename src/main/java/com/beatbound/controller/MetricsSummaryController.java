package com.beatbound.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.distribution.CountAtBucket;

/**
 * GET /metrics/summary - same idea as the Node app: from the request-duration histogram buckets
 * of the stream route, report which bucket range the p95 and p99 latencies fall into.
 * Buckets (5ms..5s) are configured in application.yml.
 */
@RestController
public class MetricsSummaryController {

    private static final String ROUTE_FILTER = "stream";

    private final MeterRegistry registry;

    public MetricsSummaryController(MeterRegistry registry) {
        this.registry = registry;
    }

    @GetMapping("/metrics/summary")
    public Map<String, Object> summary() {
        List<Timer> timers = registry.find("http.server.requests").timers().stream()
                .filter(t -> {
                    String uri = t.getId().getTag("uri");
                    return uri != null && uri.contains(ROUTE_FILTER);
                })
                .toList();

        long total = timers.stream().mapToLong(Timer::count).sum();
        if (total == 0) {
            return Map.of("error", "No bucket data yet");
        }

        // Sum cumulative bucket counts across all matching timers (one per method/status/outcome).
        TreeMap<Double, Double> buckets = new TreeMap<>();
        for (Timer timer : timers) {
            for (CountAtBucket b : timer.takeSnapshot().histogramCounts()) {
                buckets.merge(b.bucket(TimeUnit.MILLISECONDS), b.count(), Double::sum);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalRequests", total);
        result.put("p95_range_ms", rangeFor(0.95, buckets, total));
        result.put("p99_range_ms", rangeFor(0.99, buckets, total));
        return result;
    }

    private static Map<String, Object> rangeFor(double quantile, TreeMap<Double, Double> buckets, long total) {
        double prev = 0;
        for (Map.Entry<Double, Double> bucket : buckets.entrySet()) {
            if (bucket.getValue() / total >= quantile) {
                return Map.of("prev", prev, "le", bucket.getKey());
            }
            prev = bucket.getKey();
        }
        return Map.of("prev", prev, "le", "+Inf");
    }
}
