package com.beatbound.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.beatbound.exception.SongNotFoundException;
import com.beatbound.model.Song;
import com.beatbound.repository.SongRepository;

/** Business logic for songs. Controllers call this; only this layer talks to the repository. */
@Service
@Transactional(readOnly = true)
public class SongService {

    private final SongRepository repository;

    public SongService(SongRepository repository) {
        this.repository = repository;
    }

    /** All songs, in catalogue order. */
    public List<Song> getAllSongs() {
        return repository.findAllByOrderBySortOrderAsc();
    }

    /** @throws SongNotFoundException if there is no song with this id (becomes a 404) */
    public Song getSong(String id) {
        return repository.findWithTagsById(id).orElseThrow(() -> new SongNotFoundException(id));
    }
}
