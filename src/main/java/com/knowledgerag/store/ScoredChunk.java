package com.knowledgerag.store;

/**
 * 检索命中的一块。分数是查询向量和分块向量的余弦相似度。
 */
public record ScoredChunk(
        String docId,
        String title,
        String filename,
        int chunkIndex,
        String heading,
        String text,
        double score
) {
}
