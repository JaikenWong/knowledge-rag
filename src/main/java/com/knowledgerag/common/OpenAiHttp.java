package com.knowledgerag.common;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * 调用 OpenAI 兼容 HTTP API 的小工具。向量和对话可以指向不同的 base URL / key。
 */
public final class OpenAiHttp {

    private OpenAiHttp() {
    }

    public static RestClient newClient(String baseUrl) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(60));
        return newClient(baseUrl, RestClient.builder().requestFactory(factory));
    }

    public static RestClient newClient(String baseUrl, RestClient.Builder builder) {
        return builder.baseUrl(stripTrailingSlash(baseUrl)).build();
    }

    public static String requireKey(String apiKey, String envHint) {
        if (apiKey == null || apiKey.isBlank()) {
            throw RagException.upstream("Missing API key. Set " + envHint + ".");
        }
        return apiKey.trim();
    }

    public static String authorization(String apiKey) {
        return "Bearer " + apiKey;
    }

    public static RagException upstream(String operation, RestClientResponseException exception) {
        String body = exception.getResponseBodyAsString();
        if (body.length() > 400) {
            body = body.substring(0, 400);
        }
        return RagException.upstream(operation + " failed: HTTP " + exception.getStatusCode().value() + " " + body);
    }

    private static String stripTrailingSlash(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw RagException.upstream("Model base URL is empty. Set RAG_EMBEDDING_BASE_URL / RAG_CHAT_BASE_URL.");
        }
        String root = baseUrl.trim();
        while (root.endsWith("/")) {
            root = root.substring(0, root.length() - 1);
        }
        return root;
    }
}
