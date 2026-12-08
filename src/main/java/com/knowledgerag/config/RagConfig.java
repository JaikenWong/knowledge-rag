package com.knowledgerag.config;

import java.nio.file.Path;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgerag.chunk.TextChunker;
import com.knowledgerag.common.OpenAiHttp;
import com.knowledgerag.embed.EmbeddingClient;
import com.knowledgerag.embed.OpenAiCompatibleEmbeddingClient;
import com.knowledgerag.ingest.IngestService;
import com.knowledgerag.ingest.TextCleaner;
import com.knowledgerag.qa.AskService;
import com.knowledgerag.qa.ChatClient;
import com.knowledgerag.qa.OpenAiCompatibleChatClient;
import com.knowledgerag.retrieve.RetrieveService;
import com.knowledgerag.store.FileVectorStore;
import com.knowledgerag.store.VectorStore;

/**
 * 把离线入库和在线问答两条流水线组装起来。要换向量库或模型客户端时，改这里的 Bean。
 */
@Configuration
@EnableConfigurationProperties(RagProperties.class)
public class RagConfig {

    @Bean
    TextCleaner textCleaner() {
        return new TextCleaner();
    }

    @Bean
    TextChunker textChunker(RagProperties properties) {
        return new TextChunker(properties.getChunk().getMaxChars(), properties.getChunk().getOverlapChars());
    }

    @Bean
    VectorStore vectorStore(RagProperties properties, ObjectMapper objectMapper) {
        return new FileVectorStore(Path.of(properties.getStore().getPath()), objectMapper);
    }

    @Bean
    EmbeddingClient embeddingClient(RagProperties properties) {
        RestClient client = OpenAiHttp.newClient(properties.getEmbedding().getBaseUrl());
        return new OpenAiCompatibleEmbeddingClient(
                client,
                properties.getEmbedding().getApiKey(),
                properties.getEmbedding().getModel());
    }

    @Bean
    ChatClient chatClient(RagProperties properties) {
        RestClient client = OpenAiHttp.newClient(properties.getChat().getBaseUrl());
        return new OpenAiCompatibleChatClient(
                client,
                properties.getChat().getApiKey(),
                properties.getChat().getModel());
    }

    @Bean
    IngestService ingestService(
            TextCleaner textCleaner,
            TextChunker textChunker,
            EmbeddingClient embeddingClient,
            VectorStore vectorStore) {
        return new IngestService(textCleaner, textChunker, embeddingClient, vectorStore);
    }

    @Bean
    RetrieveService retrieveService(EmbeddingClient embeddingClient, VectorStore vectorStore, RagProperties properties) {
        return new RetrieveService(embeddingClient, vectorStore, properties);
    }

    @Bean
    AskService askService(RetrieveService retrieveService, ChatClient chatClient) {
        return new AskService(retrieveService, chatClient);
    }
}
