package com.knowledgerag.store;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * {@link InMemoryVectorStore} 加上一个 JSON 文件。进程重启后还能读到上次的分块和向量。
 * 每次写入都整文件重写，适合学习和平时少量文档；文档变多后换成实现 {@link VectorStore} 的外部库。
 */
public class FileVectorStore implements VectorStore {

    static final int FORMAT_VERSION = 1;

    private final Path path;
    private final ObjectMapper mapper;
    private final InMemoryVectorStore memory = new InMemoryVectorStore();

    public FileVectorStore(Path path, ObjectMapper objectMapper) {
        this.path = path;
        this.mapper = objectMapper.copy()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        load();
    }

    @Override
    public synchronized void upsert(StoredDocument document) {
        memory.upsert(document);
        save();
    }

    @Override
    public synchronized Optional<StoredDocument> find(String docId) {
        return memory.find(docId);
    }

    @Override
    public synchronized Optional<StoredDocument> findByFilename(String filename) {
        return memory.findByFilename(filename);
    }

    @Override
    public synchronized List<StoredDocument> list() {
        return memory.list();
    }

    @Override
    public synchronized boolean delete(String docId) {
        boolean removed = memory.delete(docId);
        if (removed) {
            save();
        }
        return removed;
    }

    @Override
    public synchronized List<ScoredChunk> search(float[] query, int topK) {
        return memory.search(query, topK);
    }

    private void load() {
        if (!Files.exists(path) || fileSize() == 0L) {
            return;
        }
        try {
            Snapshot snapshot = mapper.readValue(path.toFile(), Snapshot.class);
            if (snapshot != null && snapshot.documents() != null) {
                for (StoredDocument document : snapshot.documents()) {
                    memory.upsert(document);
                }
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot read vector store at " + path + ": " + exception.getMessage(), exception);
        }
    }

    private long fileSize() {
        try {
            return Files.size(path);
        } catch (IOException exception) {
            return 0L;
        }
    }

    private void save() {
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
            mapper.writerWithDefaultPrettyPrinter().writeValue(temporary.toFile(), new Snapshot(FORMAT_VERSION, memory.list()));
            try {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot write vector store at " + path + ": " + exception.getMessage(), exception);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Snapshot(
            @JsonProperty("version") int version,
            @JsonProperty("documents") List<StoredDocument> documents
    ) {
    }
}
