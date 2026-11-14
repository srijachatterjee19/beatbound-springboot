package com.beatbound.song;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.beatbound.common.ApiResponse;
import com.beatbound.common.SongNotFoundException;

@RestController
@RequestMapping("/api/music/songs")
public class SongController {

    private final SongRepository songs;

    public SongController(SongRepository songs) {
        this.songs = songs;
    }

    @GetMapping
    public ApiResponse<List<Song>> getSongs() {
        return ApiResponse.list(songs.findAll());
    }

    @GetMapping("/{id}")
    public ApiResponse<Song> getSong(@PathVariable String id) {
        return ApiResponse.ok(songs.findById(id).orElseThrow(() -> new SongNotFoundException(id)));
    }
}
