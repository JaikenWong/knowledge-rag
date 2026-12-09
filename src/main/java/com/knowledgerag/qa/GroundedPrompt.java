package com.knowledgerag.qa;

import java.util.List;

import com.knowledgerag.store.ScoredChunk;

/**
 * 约束模型只根据检索到的上下文回答。上下文不够时必须说不知道。
 */
public final class GroundedPrompt {

    public static final String SYSTEM = """
            Answer only from the provided context. If the context is insufficient, say you don't know.
            只根据提供的上下文回答。如果上下文不够，就说你不知道。
            Do not use outside knowledge. 不要使用上下文以外的知识。
            Cite the chunk numbers you use, like [1] or [2].
            """;

    private GroundedPrompt() {
    }

    public static String userMessage(String question, List<ScoredChunk> chunks) {
        StringBuilder message = new StringBuilder();
        message.append("Question:\n").append(question.strip()).append("\n\nContext:\n");
        if (chunks.isEmpty()) {
            message.append("(no context)\n");
            return message.toString();
        }
        int number = 1;
        for (ScoredChunk chunk : chunks) {
            message.append('[').append(number++).append("] ");
            message.append("docId=").append(chunk.docId());
            message.append(" title=").append(chunk.title());
            message.append(" filename=").append(chunk.filename());
            message.append(" chunkIndex=").append(chunk.chunkIndex());
            if (chunk.heading() != null && !chunk.heading().isBlank()) {
                message.append(" heading=").append(chunk.heading());
            }
            message.append('\n').append(chunk.text()).append("\n\n");
        }
        return message.toString();
    }
}
