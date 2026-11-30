package com.beatbound.config;

import org.springframework.http.server.observation.DefaultServerRequestObservationConvention;
import org.springframework.http.server.observation.ServerRequestObservationContext;
import org.springframework.stereotype.Component;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;

/**
 * Adds a {@code paging} tag to http.server.requests so offset and keyset paging can be told
 * apart on /metrics. Both arrive on the same route (/api/music/songs?page=N vs ?cursor=N), so the
 * default {@code uri} tag alone would put them in one series.
 *
 * <ul>
 *   <li>{@code offset}: a list or search request without {@code cursor} (?page=N, or no paging params)</li>
 *   <li>{@code cursor}: a list or search request with {@code cursor}</li>
 *   <li>{@code none}: every other route</li>
 * </ul>
 *
 * Every series gets the tag, because Prometheus needs the same label names on all series of a metric.
 * Spring Boot uses this bean in place of the default convention.
 */
@Component
public class PagingObservationConvention extends DefaultServerRequestObservationConvention {

    static final String TAG = "paging";

    private static final String SONGS = "/api/music/songs";
    private static final String SEARCH = "/api/music/songs/search";

    @Override
    public KeyValues getLowCardinalityKeyValues(ServerRequestObservationContext context) {
        return super.getLowCardinalityKeyValues(context).and(KeyValue.of(TAG, pagingMode(context)));
    }

    private static String pagingMode(ServerRequestObservationContext context) {
        String route = context.getPathPattern();
        if (!SONGS.equals(route) && !SEARCH.equals(route)) {
            return "none";
        }
        return context.getCarrier().getParameter("cursor") != null ? "cursor" : "offset";
    }
}
