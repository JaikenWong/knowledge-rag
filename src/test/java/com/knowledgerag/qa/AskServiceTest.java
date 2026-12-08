package com.knowledgerag.qa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.knowledgerag.config.RagProperties;
import com.knowledgerag.embed.EmbeddingClient;
import com.knowledgerag.retrieve.RetrieveService;
import com.knowledgerag.store.InMemoryVectorStore;
import com.knowledgerag.store.ScoredChunk;
import com.knowledgerag.store.StoredChunk;
import com.knowledgerag.store.StoredDocument;

class AskServiceTest {

    @Test
    void askSendsTheGroundedPromptAndReturnsCitations() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert(new StoredDocument(
                "d1",
                "介绍",
                "rag.md",
                Instant.parse("2026-01-01T00:00:00Z"),
                List.of(
                        new StoredChunk(0, "# RAG", "ZEBRA-TOKEN-42 离线流水线包含分块", new float[]{1f, 0f}),
                        new StoredChunk(1, "# 其他", "完全无关", new float[]{0f, 1f}))));
        RetrieveService retrieve = new RetrieveService(embeddings(), store, properties());
        ChatClient chat = (system, user) -> {
            assertTrue(system.contains("Answer only from the provided context"));
            assertTrue(system.contains("say you don't know"));
            assertTrue(system.contains("只根据提供的上下文回答"));
            assertTrue(user.contains("ZEBRA-TOKEN-42"));
            assertTrue(user.contains("chunkIndex=0"));
            return "根据资料，离线流水线包含分块。";
        };

        AskResult result = new AskService(retrieve, chat).ask("  ZEBRA-TOKEN-42 是什么？ ", null);

        assertEquals("根据资料，离线流水线包含分块。", result.answer());
        assertEquals(1, result.citations().size());
        assertEquals("d1", result.citations().get(0).docId());
        assertEquals(0, result.citations().get(0).chunkIndex());
        assertEquals("rag.md", result.citations().get(0).filename());
    }

    @Test
    void retrieveDoesNotNeedAChatModelAndStillRanksTheMatchingChunk() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        store.upsert(new StoredDocument(
                "d1",
                "介绍",
                "rag.md",
                Instant.now(),
                List.of(new StoredChunk(0, null, "ZEBRA-TOKEN-42", new float[]{1f, 0f}))));
        List<ScoredChunk> hits = new RetrieveService(embeddings(), store, properties()).retrieve("ZEBRA-TOKEN-42", 1);

        assertEquals(1, hits.size());
        assertEquals("ZEBRA-TOKEN-42", hits.get(0).text());
        assertEquals(1d, hits.get(0).score(), 1e-6);
    }

    @Test
    void emptyStoreStillTellsTheModelThereIsNoContext() {
        RetrieveService retrieve = new RetrieveService(embeddings(), new InMemoryVectorStore(), properties());
        ChatClient chat = (system, user) -> {
            assertTrue(user.contains("(no context)"));
            assertTrue(system.contains("If the context is insufficient, say you don't know."));
            return "我不知道。";
        };

        AskResult result = new AskService(retrieve, chat).ask("仓库里没有的问题", 2);

        assertEquals("我不知道。", result.answer());
        assertTrue(result.citations().isEmpty());
    }

    private static EmbeddingClient embeddings() {
        return texts -> texts.stream()
                .map(text -> text.contains("ZEBRA-TOKEN-42") ? new float[]{1f, 0f} : new float[]{0f, 1f})
                .toList();
    }

    private static RagProperties properties() {
        RagProperties properties = new RagProperties();
        properties.getRetrieve().setTopK(1);
        return properties;
    }
}
