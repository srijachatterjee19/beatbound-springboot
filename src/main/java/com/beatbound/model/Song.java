package com.beatbound.model;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * A song. The same object is:
 * - read from songs.json by Jackson (SongDataLoader),
 * - saved to / loaded from the songs table by JPA,
 * - written back out as JSON by the API.
 *
 * JPA needs a class (not a record): it creates an empty object and fills in the fields.
 * Jackson fills the private fields too, because each has a public getter.
 *
 * Lombok writes the boilerplate at compile time:
 * - @Getter: a public getter for every field (getId(), getTitle(), ..., isFileThere())
 * - @NoArgsConstructor(PROTECTED): the empty constructor JPA and Jackson need
 */
@Entity
@Table(name = "songs")
@JsonInclude(JsonInclude.Include.NON_NULL)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Song {

    @Id
    private String id;

    /** Position in songs.json, so the list keeps its order. Internal only, not in the API. */
    @Setter // used by SongDataLoader when seeding
    @JsonIgnore
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private String title;

    private String artist;
    private String album;
    private String genre;
    private Integer duration;
    private String file;
    private String source;

    /** License type, e.g. "CC BY-NC". */
    private String license;

    @ElementCollection
    @CollectionTable(name = "song_tags", joinColumns = @JoinColumn(name = "song_id"))
    @OrderColumn(name = "tag_order")
    @Column(name = "tag")
    private List<String> tags = new ArrayList<>();

    private int plays;
    private int likes;

    @Column(name = "file_there")
    private boolean fileThere;

}
