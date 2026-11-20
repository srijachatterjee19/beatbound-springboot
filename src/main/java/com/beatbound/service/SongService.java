package com.beatbound.service;

import java.util.List;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.beatbound.config.CacheConfig;
import com.beatbound.dto.PageCursor;
import com.beatbound.dto.SongDto;
import com.beatbound.dto.SongPage;
import com.beatbound.exception.SongNotFoundException;
import com.beatbound.model.Song;
import com.beatbound.repository.SongRepository;

/**
 * Business logic for songs. Controllers call this; only this layer talks to the repository.
 *
 * Every read is cached (Redis in production, see CacheConfig). On a miss the method runs, builds
 * DTOs inside the read-only transaction, and the result is stored; on a hit the database is not
 * touched at all. Arguments arrive already validated and normalized (SongController), so the same
 * search always maps to the same cache key.
 */
@Service
@Transactional(readOnly = true)
public class SongService {

    private static final Sort CATALOGUE_ORDER = Sort.by("sortOrder");

    private final SongRepository repository;

    public SongService(SongRepository repository) {
        this.repository = repository;
    }

    /** One page of the catalogue, in catalogue order. */
    @Cacheable(cacheNames = CacheConfig.SONG_PAGES, key = "#page + ':' + #size")
    public SongPage getSongs(int page, int size) {
        Slice<Song> slice = repository.findAllBy(PageRequest.of(page, size, CATALOGUE_ORDER));
        return toPage(slice, slice.getNumber());
    }

    /** The catalogue page after {@code cursor} (keyset pagination: same cost on any page). */
    @Cacheable(cacheNames = CacheConfig.SONG_PAGES, key = "'after:' + #cursor + ':' + #size")
    public SongPage getSongsAfter(int cursor, int size) {
        return toPage(repository.findPageAfter(cursor, PageRequest.ofSize(size)), null);
    }

    /**
     * @throws SongNotFoundException if there is no song with this id (becomes a 404). Not cached:
     *         Spring caches only return values, so repeated lookups of a missing id hit the DB.
     */
    @Cacheable(cacheNames = CacheConfig.SONGS, key = "#id")
    public SongDto getSong(String id) {
        return repository.findWithTagsById(id)
                .map(SongDto::from)
                .orElseThrow(() -> new SongNotFoundException(id));
    }

    /** Songs whose title, artist or album contains {@code query}, ignoring case. */
    @Cacheable(cacheNames = CacheConfig.SONG_SEARCH, key = "#query + ':' + #page + ':' + #size")
    public SongPage search(String query, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, CATALOGUE_ORDER);
        Slice<Song> slice = repository.search(likePattern(query), pageable);
        return toPage(slice, slice.getNumber());
    }

    /** Search results after {@code cursor} (keyset pagination). */
    @Cacheable(cacheNames = CacheConfig.SONG_SEARCH, key = "#query + ':after:' + #cursor + ':' + #size")
    public SongPage searchAfter(String query, int cursor, int size) {
        return toPage(repository.searchAfter(likePattern(query), cursor, PageRequest.ofSize(size)), null);
    }

    /**
     * "50%_off" -> "%50\%\_off%". Without escaping, a user typing % or _ would get wildcard
     * behaviour (and "%" alone would match every row).
     */
    static String likePattern(String query) {
        String escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /**
     * Every page, offset or keyset, gets a nextCursor (the last song's sort_order), so a client can
     * start with ?page=0 or no parameters and continue with ?cursor= from there.
     */
    private static SongPage toPage(Slice<Song> slice, Integer page) {
        List<Song> songs = slice.getContent();
        String nextCursor = slice.hasNext()
                ? PageCursor.encode(songs.get(songs.size() - 1).getSortOrder())
                : null;
        return new SongPage(
                songs.stream().map(SongDto::from).toList(),
                page,
                slice.getSize(),
                slice.hasNext(),
                nextCursor);
    }
}
