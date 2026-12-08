package com.knowledgerag.api;

import java.time.Instant;
import java.util.List;

import com.knowledgerag.store.StoredDocument;

public record DocumentSummary(
        String id,
        String title,
        String filename,
        Instant updatedAt,
        int chunkCount
) {
    public static DocumentSummary from(StoredDocument document) {
        return new DocumentSummary(
                document.id(),
                document.title(),
                document.filename(),
                document.updatedAt(),
                document.chunks().size());
    }
}
