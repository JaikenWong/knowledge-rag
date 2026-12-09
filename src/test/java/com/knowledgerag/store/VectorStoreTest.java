package com.knowledgerag.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgerag.common.RagException;

class CosineTest {

    @Test
    void identicalVectorsScoreOneAndOrthogonalVectorsScoreZero() {
        assertEquals(1d, Cosine.similarity(new float[]{1f, 0f}, new float[]{2f, 0f}), 1e-6);
        assertEquals(0d, Cosine.similarity(new float[]{1f, 0f}, new float[]{0f, 1f}), 1e-6);
        assertEquals(0d, Cosine.similarity(new float[]{0f, 0f}, new float[]{1f, 0f}), 1e-6);
        assertEquals(0d, Cosine.similarity(new float[]{1f}, new float[]{1f, 0f}), 1e-6);
    }
}

class InMemoryVectorStoreTest {

    @Test
    void searchReturnsTheClosestChunkFirst() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert(document("dogs", "dogs.md", Instant.parse("2026-01-01T00:00:00Z"),
                chunk(0, "狗", new float[]{0f, 1f})));
        store.upsert(document("cats", "cats.md", Instant.parse("2026-01-02T00:00:00Z"),
                chunk(0, "猫", new float[]{1f, 0f}),
                chunk(1, "别的", new float[]{0.2f, 0.8f})));

        List<ScoredChunk> hits = store.search(new float[]{1f, 0f}, 2);

        assertEquals(2, hits.size());
        assertEquals("cats", hits.get(0).docId());
        assertEquals(0, hits.get(0).chunkIndex());
        assertEquals(1d, hits.get(0).score(), 1e-6);
        assertEquals("猫", hits.get(0).text());
        assertTrue(hits.get(0).score() > hits.get(1).score());
    }

    @Test
    void upsertReplacesChunksAndFilenameStaysUnique() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert(document("a", "notes.md", Instant.parse("2026-01-01T00:00:00Z"),
                chunk(0, "旧", new float[]{1f, 0f})));
        store.upsert(document("b", "notes.md", Instant.parse("2026-01-02T00:00:00Z"),
                chunk(0, "新", new float[]{1f, 0f})));

        assertTrue(store.find("a").isEmpty());
        assertEquals("新", store.find("b").orElseThrow().chunks().get(0).text());
        assertEquals(1, store.list().size());
        assertEquals("b", store.list().get(0).id());
    }

    @Test
    void rejectsADifferentEmbeddingDimension() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert(document("a", "a.md", Instant.now(), chunk(0, "a", new float[]{1f, 0f})));
        assertThrows(RagException.class, () ->
                store.upsert(document("b", "b.md", Instant.now(), chunk(0, "b", new float[]{1f, 0f, 0f}))));
    }

    @Test
    void searchRejectsAQueryWhoseDimensionDoesNotMatch() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert(document("a", "a.md", Instant.now(), chunk(0, "a", new float[]{1f, 0f})));

        RagException error = assertThrows(RagException.class, () -> store.search(new float[]{1f}, 3));

        assertTrue(error.getMessage().contains("dimension"));
    }

    @Test
    void deleteRemovesTheDocument() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert(document("a", "a.md", Instant.now(), chunk(0, "a", new float[]{1f})));
        assertTrue(store.delete("a"));
        assertFalse(store.delete("a"));
        assertTrue(store.search(new float[]{1f}, 3).isEmpty());
    }

    private static StoredDocument document(String id, String filename, Instant updatedAt, StoredChunk... chunks) {
        return new StoredDocument(id, filename, filename, updatedAt, List.of(chunks));
    }

    private static StoredChunk chunk(int index, String text, float[] embedding) {
        return new StoredChunk(index, null, text, embedding);
    }
}

class FileVectorStoreTest {

    @Test
    void survivesARestartAndDeleteIsPersisted(@TempDir Path directory) {
        Path path = directory.resolve("store.json");
        ObjectMapper mapper = new ObjectMapper();
        FileVectorStore original = new FileVectorStore(path, mapper);
        original.upsert(new StoredDocument(
                "doc-1",
                "介绍",
                "rag.md",
                Instant.parse("2026-05-01T03:04:05Z"),
                List.of(new StoredChunk(0, "# RAG", "离线流水线", new float[]{0f, 1f}))));

        FileVectorStore reloaded = new FileVectorStore(path, mapper);
        StoredDocument document = reloaded.find("doc-1").orElseThrow();
        assertEquals("介绍", document.title());
        assertEquals("离线流水线", document.chunks().get(0).text());
        assertEquals(1f, document.chunks().get(0).embedding()[1]);
        assertEquals("doc-1", reloaded.search(new float[]{0f, 1f}, 1).get(0).docId());

        assertTrue(reloaded.delete("doc-1"));
        FileVectorStore afterDelete = new FileVectorStore(path, mapper);
        assertTrue(afterDelete.find("doc-1").isEmpty());
    }
}
