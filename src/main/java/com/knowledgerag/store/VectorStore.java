package com.knowledgerag.store;

import java.util.List;
import java.util.Optional;

/**
 * 向量库接口。v1 用 {@link FileVectorStore}（内存计算 + JSON 文件）。
 * 以后要换成 pgvector、Qdrant 或 Elasticsearch，实现这个接口，并在
 * {@code RagConfig} 里替换 Bean 即可。业务代码只依赖这里的四个操作：
 * 按文档覆盖写入、按 id 读取、删除、用查询向量取 Top-K。
 */
public interface VectorStore {

    /**
     * 用同一 id 再次写入会替换该文档的全部分块。文件名也唯一：同名文件会删掉旧文档。
     */
    void upsert(StoredDocument document);

    Optional<StoredDocument> find(String docId);

    Optional<StoredDocument> findByFilename(String filename);

    List<StoredDocument> list();

    /**
     * @return 是否真的删掉了一份文档
     */
    boolean delete(String docId);

    List<ScoredChunk> search(float[] query, int topK);
}
