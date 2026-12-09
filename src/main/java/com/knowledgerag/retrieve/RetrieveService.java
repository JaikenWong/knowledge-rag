package com.knowledgerag.retrieve;

import java.util.List;

import com.knowledgerag.common.RagException;
import com.knowledgerag.config.RagProperties;
import com.knowledgerag.embed.EmbeddingClient;
import com.knowledgerag.store.ScoredChunk;
import com.knowledgerag.store.VectorStore;

/**
 * 在线检索：问题向量化，再取余弦相似度最高的 K 个分块。这里不调用对话模型。
 */
public class RetrieveService {

    private final EmbeddingClient embeddingClient;
    private final VectorStore store;
    private final RagProperties properties;

    public RetrieveService(EmbeddingClient embeddingClient, VectorStore store, RagProperties properties) {
        this.embeddingClient = embeddingClient;
        this.store = store;
        this.properties = properties;
    }

    public List<ScoredChunk> retrieve(String question, Integer topK) {
        String query = requireQuestion(question);
        List<float[]> vectors = embeddingClient.embed(List.of(query));
        if (vectors.size() != 1 || vectors.get(0).length == 0) {
            throw RagException.upstream("Embedding service did not return a query vector");
        }
        return store.search(vectors.get(0), resolveTopK(topK));
    }

    public int resolveTopK(Integer topK) {
        if (topK == null) {
            return properties.getRetrieve().getTopK();
        }
        if (topK < 1 || topK > 20) {
            throw RagException.badRequest("topK must be between 1 and 20");
        }
        return topK;
    }

    public static String requireQuestion(String question) {
        if (question == null || question.isBlank()) {
            throw RagException.badRequest("Question is empty");
        }
        return question.strip();
    }
}
