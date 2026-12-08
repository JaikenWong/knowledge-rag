package com.knowledgerag.api;

import java.time.Instant;
import java.util.List;

import com.knowledgerag.store.StoredDocument;

public record DocumentDetail(
        String id,
        String title,
        String filename,
        Instant updatedAt,
        List<ChunkView> chunks
) {
    public record ChunkView(int index, String heading, String text) {
    }

    public static DocumentDetail from(StoredDocument document) {
        List<ChunkView> views = document.chunks().stream()
                .map(chunk -> new ChunkView(chunk.index(), chunk.heading(), chunk.text()))
                .toList();
        return new DocumentDetail(document.id(), document.title(), document.filename(), document.updatedAt(), views);
    }
}
