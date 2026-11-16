package com.beatbound.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.beatbound.dto.ApiResponse;
import com.beatbound.model.Song;
import com.beatbound.service.SongService;

@RestController
@RequestMapping("/api/music/songs")
public class SongController {

    private final SongService songService;

    public SongController(SongService songService) {
        this.songService = songService;
    }

    @GetMapping
    public ApiResponse<List<Song>> getSongs() {
        return ApiResponse.list(songService.getAllSongs());
    }

    @GetMapping("/{id}")
    public ApiResponse<Song> getSong(@PathVariable String id) {
        return ApiResponse.ok(songService.getSong(id));
    }
}
