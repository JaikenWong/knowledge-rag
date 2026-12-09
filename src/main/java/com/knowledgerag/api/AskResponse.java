package com.knowledgerag.api;

import java.util.List;

import com.knowledgerag.qa.AskResult;
import com.knowledgerag.store.ScoredChunk;

public record AskResponse(String answer, List<Citation> citations) {

    public record Citation(
            String docId,
            String title,
            String filename,
            int chunkIndex,
            String heading,
            double score,
            String text
    ) {
        public static Citation from(ScoredChunk chunk) {
            return new Citation(
                    chunk.docId(),
                    chunk.title(),
                    chunk.filename(),
                    chunk.chunkIndex(),
                    chunk.heading(),
                    chunk.score(),
                    chunk.text());
        }
    }

    public static AskResponse from(AskResult result) {
        return new AskResponse(
                result.answer(),
                result.citations().stream().map(Citation::from).toList());
    }
}
