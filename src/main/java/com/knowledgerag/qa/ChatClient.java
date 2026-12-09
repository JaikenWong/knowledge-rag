package com.knowledgerag.qa;

/**
 * 对话模型。v1 走 OpenAI 兼容的 {@code /chat/completions}。
 */
public interface ChatClient {

    String complete(String systemPrompt, String userPrompt);
}
