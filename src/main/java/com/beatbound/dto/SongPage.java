package com.beatbound.dto;

import java.util.List;

/**
 * One page of songs. There's deliberately no "total" count: counting a million-row table (or every
 * search match) on each request costs more than fetching the page itself. Instead the query asks
 * for one extra row; if it comes back, there is a next page.
 *
 * @param page       page number for offset paging (?page=), null for cursor paging (?cursor=)
 * @param nextCursor pass as ?cursor= to get the next page; null when there is no next page
 */
public record SongPage(List<SongDto> items, Integer page, int size, boolean hasNext, String nextCursor) {}
