package com.knowledgerag.ingest;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.knowledgerag.chunk.TextChunk;
import com.knowledgerag.chunk.TextChunker;
import com.knowledgerag.common.RagException;
import com.knowledgerag.embed.EmbeddingClient;
import com.knowledgerag.store.StoredChunk;
import com.knowledgerag.store.StoredDocument;
import com.knowledgerag.store.VectorStore;

/**
 * 离线流水线：清洗 → 分块 → 向量化 → 覆盖写入向量库。
 * 不传 id 时，同名文件会复用原来的文档 id，因此重新上传会替换旧分块。
 */
public class IngestService {

    private static final Logger log = LoggerFactory.getLogger(IngestService.class);
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("md", "markdown", "txt", "text");

    private final TextCleaner cleaner;
    private final TextChunker chunker;
    private final EmbeddingClient embeddingClient;
    private final VectorStore store;

    public IngestService(TextCleaner cleaner, TextChunker chunker, EmbeddingClient embeddingClient, VectorStore store) {
        this.cleaner = cleaner;
        this.chunker = chunker;
        this.embeddingClient = embeddingClient;
        this.store = store;
    }

    public StoredDocument ingest(String id, String filename, String title, String content) {
        String safeName = basename(filename);
        requireSupported(safeName);
        String cleaned = cleaner.clean(content);
        if (cleaned.isBlank()) {
            throw RagException.badRequest("Document content is empty");
        }
        String docId = resolveId(id, safeName);
        String resolvedTitle = (title == null || title.isBlank()) ? titleFromFilename(safeName) : title.trim();
        List<TextChunk> parts = chunker.chunk(cleaned);
        if (parts.isEmpty()) {
            throw RagException.badRequest("Document produced no chunks");
        }
        List<float[]> vectors = embeddingClient.embed(parts.stream().map(TextChunk::text).toList());
        if (vectors.size() != parts.size()) {
            throw RagException.upstream("Embedding service returned " + vectors.size() + " vectors for " + parts.size() + " chunks");
        }
        int dimension = vectors.get(0).length;
        List<StoredChunk> storedChunks = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            float[] vector = vectors.get(i);
            if (vector == null || vector.length == 0) {
                throw RagException.upstream("Embedding service returned an empty vector for chunk " + i);
            }
            if (vector.length != dimension) {
                throw RagException.upstream("Embedding vectors have inconsistent dimensions");
            }
            TextChunk part = parts.get(i);
            storedChunks.add(new StoredChunk(part.index(), part.heading(), part.text(), vector));
        }
        StoredDocument document = new StoredDocument(docId, resolvedTitle, safeName, Instant.now(), storedChunks);
        store.upsert(document);
        log.info("Ingested document id={} filename={} chunks={}", document.id(), document.filename(), storedChunks.size());
        return document;
    }

    private String resolveId(String id, String filename) {
        if (id != null && !id.isBlank()) {
            String trimmed = id.trim();
            if (!trimmed.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,127}")) {
                throw RagException.badRequest("Document id may contain letters, digits, '.', '_' and '-' only");
            }
            return trimmed;
        }
        return store.findByFilename(filename).map(StoredDocument::id).orElseGet(() -> UUID.randomUUID().toString());
    }

    static String basename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "document.md";
        }
        String name = filename.replace('\\', '/').trim();
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        if (name.isBlank() || ".".equals(name) || "..".equals(name)) {
            return "document.md";
        }
        return name;
    }

    private static void requireSupported(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return;
        }
        String extension = filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw RagException.badRequest(
                    "Unsupported file type ." + extension + ". v1 only accepts Markdown (.md) and plain text (.txt). PDF is not supported yet.");
        }
    }

    private static String titleFromFilename(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot <= 0) {
            return filename;
        }
        return filename.substring(0, dot);
    }
}
