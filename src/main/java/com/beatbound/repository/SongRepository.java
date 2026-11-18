package com.beatbound.repository;

import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.beatbound.model.Song;

/**
 * Spring Data generates the SQL from the method names and @Query annotations.
 *
 * The paged methods return a Slice, not a Page: a Page also runs a COUNT(*) query for the total,
 * which on a large table costs more than the page itself. A Slice fetches one extra row to know
 * whether there is a next page. Tags are loaded afterwards in one batch (see Song.tags).
 */
public interface SongRepository extends JpaRepository<Song, String> {

    /** One page of the catalogue. Sort comes from the Pageable (sort_order, which is indexed). */
    Slice<Song> findAllBy(Pageable pageable);

    /** One song with its tags, loaded in the same query (a join). */
    @EntityGraph(attributePaths = "tags")
    Optional<Song> findWithTagsById(String id);

    /**
     * Case-insensitive substring match on title, artist or album. On Postgres each ILIKE uses a
     * pg_trgm GIN index (V4 migration). The pattern must already be wrapped in % and have its own
     * %, _ and \ escaped with \ (see SongService.likePattern).
     */
    @Query("""
            select s from Song s
            where s.title ilike :pattern escape '\\'
               or s.artist ilike :pattern escape '\\'
               or s.album ilike :pattern escape '\\'
            """)
    Slice<Song> search(@Param("pattern") String pattern, Pageable pageable);
}
