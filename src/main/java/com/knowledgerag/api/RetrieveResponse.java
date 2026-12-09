package com.knowledgerag.api;

import java.util.List;

import com.knowledgerag.store.ScoredChunk;

public record RetrieveResponse(List<RetrievedChunk> chunks) {

    public record RetrievedChunk(
            String docId,
            String title,
            String filename,
            int chunkIndex,
            String heading,
            double score,
            String text
    ) {
        public static RetrievedChunk from(ScoredChunk chunk) {
            return new RetrievedChunk(
                    chunk.docId(),
                    chunk.title(),
                    chunk.filename(),
                    chunk.chunkIndex(),
                    chunk.heading(),
                    chunk.score(),
                    chunk.text());
        }
    }
}
