package com.beatbound.controller;

import java.util.List;
import java.util.Locale;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.beatbound.dto.ApiResponse;
import com.beatbound.dto.PageCursor;
import com.beatbound.dto.SongDto;
import com.beatbound.exception.InvalidRequestException;
import com.beatbound.service.SongService;

@RestController
@RequestMapping("/api/music/songs")
public class SongController {

    static final int MAX_PAGE_SIZE = 100;
    /** Trigram indexes need at least 3 characters to narrow anything down. */
    static final int MIN_QUERY_LENGTH = 3;
    static final int MAX_QUERY_LENGTH = 100;

    private final SongService songService;

    public SongController(SongService songService) {
        this.songService = songService;
    }

    /**
     * GET /api/music/songs?page=0&size=20     offset paging: jump to any page, slower the deeper it is
     * GET /api/music/songs?cursor=...&size=20 keyset paging: pass the previous page's nextCursor;
     *                                          the same cost on every page
     */
    @GetMapping
    public ApiResponse<List<SongDto>> getSongs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int size) {
        checkPaging(page, cursor, size);
        return ApiResponse.page(cursor == null
                ? songService.getSongs(page, size)
                : songService.getSongsAfter(PageCursor.decode(cursor), size));
    }

    /** GET /api/music/songs/search?q=dream&page=0&size=20, or &cursor=... instead of &page= */
    @GetMapping("/search")
    public ApiResponse<List<SongDto>> search(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int size) {
        checkPaging(page, cursor, size);
        // Normalize so "Dream", " dream " and "DREAM" share one cache entry
        String query = q.strip().toLowerCase(Locale.ROOT);
        if (query.length() < MIN_QUERY_LENGTH || query.length() > MAX_QUERY_LENGTH) {
            throw new InvalidRequestException(
                    "q must be " + MIN_QUERY_LENGTH + "-" + MAX_QUERY_LENGTH + " characters");
        }
        return ApiResponse.page(cursor == null
                ? songService.search(query, page, size)
                : songService.searchAfter(query, PageCursor.decode(cursor), size));
    }

    @GetMapping("/{id}")
    public ApiResponse<SongDto> getSong(@PathVariable String id) {
        return ApiResponse.ok(songService.getSong(id));
    }

    private static void checkPaging(int page, String cursor, int size) {
        if (page < 0) {
            throw new InvalidRequestException("page must be 0 or more");
        }
        if (cursor != null && page != 0) {
            throw new InvalidRequestException("use either page or cursor, not both");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("size must be 1-" + MAX_PAGE_SIZE);
        }
    }
}
