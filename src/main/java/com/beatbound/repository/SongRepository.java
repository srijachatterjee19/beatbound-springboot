package com.beatbound.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.beatbound.model.Song;

/**
 * Spring Data generates the SQL from the method names. The entity graph loads each song's tags
 * in the same query (a join), so they're already there when the controller turns songs into JSON.
 */
public interface SongRepository extends JpaRepository<Song, String> {

    @EntityGraph(attributePaths = "tags")
    List<Song> findAllByOrderBySortOrderAsc();

    @EntityGraph(attributePaths = "tags")
    Optional<Song> findWithTagsById(String id);
}
