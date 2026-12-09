package com.knowledgerag.qa;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.knowledgerag.common.OpenAiHttp;
import com.knowledgerag.common.RagException;

/**
 * POST {baseUrl}/chat/completions 。温度设为 0，让同一份上下文的回答更稳定。
 */
public class OpenAiCompatibleChatClient implements ChatClient {

    private final RestClient restClient;
    private final String apiKey;
    private final String model;

    public OpenAiCompatibleChatClient(RestClient restClient, String apiKey, String model) {
        this.restClient = restClient;
        this.apiKey = apiKey;
        this.model = model;
    }

    @Override
    public String complete(String systemPrompt, String userPrompt) {
        String key = OpenAiHttp.requireKey(apiKey, "RAG_CHAT_API_KEY or RAG_API_KEY");
        ChatResponse response;
        try {
            response = restClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, OpenAiHttp.authorization(key))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ChatRequest(model, 0, List.of(
                            new Message("system", systemPrompt),
                            new Message("user", userPrompt))))
                    .retrieve()
                    .body(ChatResponse.class);
        } catch (RestClientResponseException exception) {
            throw OpenAiHttp.upstream("Chat", exception);
        } catch (RestClientException exception) {
            throw RagException.upstream("Chat call failed: " + exception.getMessage());
        }
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().get(0).message() == null
                || response.choices().get(0).message().content() == null) {
            throw RagException.upstream("Chat model returned no message content");
        }
        return response.choices().get(0).message().content();
    }

    record ChatRequest(String model, double temperature, List<Message> messages) {
    }

    record Message(String role, String content) {
    }

    record ChatResponse(List<Choice> choices) {
    }

    record Choice(Message message) {
    }
}
