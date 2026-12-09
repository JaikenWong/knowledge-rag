package com.knowledgerag.store;

import java.util.Arrays;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record StoredChunk(
        @JsonProperty("index") int index,
        @JsonProperty("heading") String heading,
        @JsonProperty("text") String text,
        @JsonProperty("embedding") float[] embedding
) {
    public StoredChunk {
        embedding = embedding == null ? new float[0] : Arrays.copyOf(embedding, embedding.length);
    }
}
