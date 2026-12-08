package com.knowledgerag.store;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.knowledgerag.common.RagException;

/**
 * 进程内向量库。检索就是把查询向量和每块的向量做余弦相似度，取得分最高的 K 块。
 * 数据量到了内存放不下、或者需要过滤/持久化副本时，再换外部向量库。
 */
public class InMemoryVectorStore implements VectorStore {

    private final Map<String, StoredDocument> documents = new LinkedHashMap<>();

    @Override
    public synchronized void upsert(StoredDocument document) {
        int dimension = dimensionOf(document);
        Integer existing = currentDimension();
        if (existing != null && dimension > 0 && existing != dimension) {
            throw RagException.badRequest(
                    "Embedding dimension " + dimension + " does not match stored dimension " + existing
                            + ". Delete the vector store file (or the old documents) before switching embedding models.");
        }
        documents.entrySet().removeIf(entry ->
                entry.getKey().equals(document.id()) || entry.getValue().filename().equals(document.filename()));
        documents.put(document.id(), document);
    }

    @Override
    public synchronized Optional<StoredDocument> find(String docId) {
        return Optional.ofNullable(documents.get(docId));
    }

    @Override
    public synchronized Optional<StoredDocument> findByFilename(String filename) {
        return documents.values().stream()
                .filter(document -> document.filename().equals(filename))
                .findFirst();
    }

    @Override
    public synchronized List<StoredDocument> list() {
        return documents.values().stream()
                .sorted(Comparator.comparing(StoredDocument::updatedAt).reversed())
                .toList();
    }

    @Override
    public synchronized boolean delete(String docId) {
        return documents.remove(docId) != null;
    }

    @Override
    public synchronized List<ScoredChunk> search(float[] query, int topK) {
        if (query == null || query.length == 0 || topK < 1) {
            return List.of();
        }
        List<ScoredChunk> scored = new ArrayList<>();
        for (StoredDocument document : documents.values()) {
            for (StoredChunk chunk : document.chunks()) {
                if (chunk.embedding().length > 0 && chunk.embedding().length != query.length) {
                    throw RagException.badRequest(
                            "Query embedding dimension " + query.length + " does not match stored dimension "
                                    + chunk.embedding().length
                                    + ". Delete the vector store file before switching embedding models.");
                }
                double score = Cosine.similarity(query, chunk.embedding());
                scored.add(new ScoredChunk(
                        document.id(),
                        document.title(),
                        document.filename(),
                        chunk.index(),
                        chunk.heading(),
                        chunk.text(),
                        score));
            }
        }
        scored.sort(Comparator.comparingDouble(ScoredChunk::score).reversed()
                .thenComparing(ScoredChunk::docId)
                .thenComparingInt(ScoredChunk::chunkIndex));
        if (scored.size() <= topK) {
            return List.copyOf(scored);
        }
        return List.copyOf(scored.subList(0, topK));
    }

    private Integer currentDimension() {
        for (StoredDocument document : documents.values()) {
            for (StoredChunk chunk : document.chunks()) {
                if (chunk.embedding().length > 0) {
                    return chunk.embedding().length;
                }
            }
        }
        return null;
    }

    private static int dimensionOf(StoredDocument document) {
        for (StoredChunk chunk : document.chunks()) {
            if (chunk.embedding().length > 0) {
                return chunk.embedding().length;
            }
        }
        return 0;
    }
}
