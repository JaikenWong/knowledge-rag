package com.knowledgerag.ingest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.knowledgerag.chunk.TextChunker;
import com.knowledgerag.common.RagException;
import com.knowledgerag.embed.EmbeddingClient;
import com.knowledgerag.store.InMemoryVectorStore;
import com.knowledgerag.store.StoredDocument;

class TextCleanerTest {

    private final TextCleaner cleaner = new TextCleaner();

    @Test
    void normalizesNewlinesAndCollapsesExtraBlankLines() {
        assertEquals("a\n\n\nb", cleaner.clean("a  \r\n\r\n\r\n\r\nb"));
        assertEquals("a\n\nb", cleaner.clean("a\n\nb"));
        assertEquals("", cleaner.clean(null));
        assertEquals("ab", cleaner.clean("a\u0000b"));
    }
}

class IngestServiceTest {

    @Test
    void reingestOfTheSameFilenameReplacesChunksAndKeepsTheId() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        IngestService ingest = newService(store);

        StoredDocument first = ingest.ingest(null, "notes.md", null, "# T\n\nOLD-TOKEN aaa");
        StoredDocument second = ingest.ingest(null, "notes.md", "新标题", "# T\n\nNEW-TOKEN bbb");

        assertEquals(first.id(), second.id());
        assertEquals("新标题", second.title());
        assertEquals(1, store.list().size());
        String text = store.find(first.id()).orElseThrow().chunks().get(0).text();
        assertTrue(text.contains("NEW-TOKEN"));
        assertFalse(text.contains("OLD-TOKEN"));
    }

    @Test
    void explicitIdReplacesThatDocument() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        IngestService ingest = newService(store);

        ingest.ingest("doc-1", "notes.md", null, "# T\n\n第一版");
        ingest.ingest("doc-1", "notes.md", null, "# T\n\n第二版");

        assertEquals(1, store.find("doc-1").orElseThrow().chunks().size());
        assertTrue(store.find("doc-1").orElseThrow().chunks().get(0).text().contains("第二版"));
    }

    @Test
    void usesOnlyTheFileNameAndRejectsPdf() {
        InMemoryVectorStore store = new InMemoryVectorStore();
        IngestService ingest = newService(store);

        StoredDocument document = ingest.ingest(null, "../../secret.md", null, "hello plain");
        assertEquals("secret.md", document.filename());

        RagException error = assertThrows(RagException.class, () -> ingest.ingest(null, "book.pdf", null, "hello"));
        assertTrue(error.getMessage().contains("PDF"));
    }

    @Test
    void rejectsEmptyContent() {
        IngestService ingest = newService(new InMemoryVectorStore());
        assertThrows(RagException.class, () -> ingest.ingest(null, "a.md", null, "  \n"));
    }

    private static IngestService newService(InMemoryVectorStore store) {
        EmbeddingClient embeddings = texts -> texts.stream().map(text -> new float[]{1f, 0f}).toList();
        return new IngestService(new TextCleaner(), new TextChunker(200, 20), embeddings, store);
    }
}
