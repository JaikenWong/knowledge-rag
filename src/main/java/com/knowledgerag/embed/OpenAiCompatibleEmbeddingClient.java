package com.knowledgerag.embed;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.knowledgerag.common.OpenAiHttp;
import com.knowledgerag.common.RagException;

/**
 * POST {baseUrl}/embeddings ，请求体兼容 OpenAI：{@code {"model","input":[...]}}。
 */
public class OpenAiCompatibleEmbeddingClient implements EmbeddingClient {

    static final int BATCH_SIZE = 16;

    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public OpenAiCompatibleEmbeddingClient(RestClient restClient, String apiKey, String model) {
        this.restClient = restClient;
        this.apiKey = apiKey;
        this.model = model;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        String key = OpenAiHttp.requireKey(apiKey, "RAG_API_KEY");
        List<float[]> all = new ArrayList<>();
        for (int start = 0; start < texts.size(); start += BATCH_SIZE) {
            List<String> batch = texts.subList(start, Math.min(start + BATCH_SIZE, texts.size()));
            all.addAll(embedBatch(key, batch));
        }
        return List.copyOf(all);
    }

    private List<float[]> embedBatch(String key, List<String> batch) {
        EmbeddingResponse response;
        try {
            response = restClient.post()
                    .uri("/embeddings")
                    .header(HttpHeaders.AUTHORIZATION, OpenAiHttp.authorization(key))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new EmbeddingRequest(model, batch))
                    .retrieve()
                    .body(EmbeddingResponse.class);
        } catch (RestClientResponseException exception) {
            throw OpenAiHttp.upstream("Embedding", exception);
        } catch (RestClientException exception) {
            throw RagException.upstream("Embedding call failed: " + exception.getMessage());
        }
        if (response == null || response.data() == null || response.data().size() != batch.size()) {
            int got = response == null || response.data() == null ? 0 : response.data().size();
            throw RagException.upstream("Embedding service returned " + got + " vectors for " + batch.size() + " inputs");
        }
        List<EmbeddingItem> items = new ArrayList<>(response.data());
        long distinctIndexes = items.stream().map(EmbeddingItem::index).distinct().count();
        if (distinctIndexes == items.size()) {
            items.sort(Comparator.comparingInt(EmbeddingItem::index));
        }
        List<float[]> vectors = new ArrayList<>();
        for (EmbeddingItem item : items) {
            if (item.embedding() == null || item.embedding().isEmpty()) {
                throw RagException.upstream("Embedding service returned an empty vector");
            }
            float[] vector = new float[item.embedding().size()];
            for (int i = 0; i < item.embedding().size(); i++) {
                vector[i] = item.embedding().get(i);
            }
            vectors.add(vector);
        }
        return vectors;
    }

    record EmbeddingRequest(String model, List<String> input) {
    }

    record EmbeddingResponse(List<EmbeddingItem> data) {
    }

    record EmbeddingItem(int index, List<Float> embedding) {
    }
}
