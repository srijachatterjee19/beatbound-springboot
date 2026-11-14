package com.beatbound.song;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record License(
        String type,
        @JsonProperty("credit_required") boolean creditRequired,
        @JsonProperty("commercial_use") boolean commercialUse,
        @JsonProperty("platform_notes") String platformNotes,
        String attribution) {
}
