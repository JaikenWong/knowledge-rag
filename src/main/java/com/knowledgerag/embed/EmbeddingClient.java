package com.knowledgerag.embed;

import java.util.List;

/**
 * 把文本变成向量。v1 的实现是 {@link OpenAiCompatibleEmbeddingClient}，测试里可以换成假实现。
 */
public interface EmbeddingClient {

    /**
     * 返回的向量顺序与 {@code texts} 一致。空输入返回空列表，不访问网络。
     */
    List<float[]> embed(List<String> texts);
}
