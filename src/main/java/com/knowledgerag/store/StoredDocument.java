package com.knowledgerag.store;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record StoredDocument(
        @JsonProperty("id") String id,
        @JsonProperty("title") String title,
        @JsonProperty("filename") String filename,
        @JsonProperty("updatedAt") Instant updatedAt,
        @JsonProperty("chunks") List<StoredChunk> chunks
) {
    public StoredDocument {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Document id is required");
        }
        title = title == null ? "" : title;
        filename = filename == null ? "" : filename;
        updatedAt = updatedAt == null ? Instant.EPOCH : updatedAt;
        chunks = chunks == null ? List.of() : List.copyOf(chunks);
    }
}
