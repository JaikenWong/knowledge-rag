package com.knowledgerag.embed;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.knowledgerag.common.OpenAiHttp;
import com.knowledgerag.common.RagException;
import com.knowledgerag.qa.OpenAiCompatibleChatClient;

class OpenAiCompatibleClientsTest {

    @Test
    void embeddingsPostToTheCompatibleEndpointAndHonorIndexOrder() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://models.local/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(content().json("{\"model\":\"embed-model\",\"input\":[\"a\",\"b\"]}"))
                .andRespond(withSuccess("""
                        {"data":[
                          {"index":1,"embedding":[0,1]},
                          {"index":0,"embedding":[1,0]}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        OpenAiCompatibleEmbeddingClient client = new OpenAiCompatibleEmbeddingClient(
                OpenAiHttp.newClient("http://models.local/v1/", builder), "test-key", "embed-model");

        List<float[]> vectors = client.embed(List.of("a", "b"));

        assertEquals(2, vectors.size());
        assertArrayEquals(new float[]{1f, 0f}, vectors.get(0), 0.0001f);
        assertArrayEquals(new float[]{0f, 1f}, vectors.get(1), 0.0001f);
        server.verify();
    }

    @Test
    void missingEmbeddingKeyFailsBeforeTheRequest() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiCompatibleEmbeddingClient client = new OpenAiCompatibleEmbeddingClient(
                builder.baseUrl("http://models.local/v1").build(), "  ", "embed-model");

        RagException error = assertThrows(RagException.class, () -> client.embed(List.of("a")));

        assertTrue(error.getMessage().contains("RAG_API_KEY"));
        assertEquals(0, client.embed(List.of()).size());
        server.verify();
    }

    @Test
    void embeddingHttpErrorBecomesAnUpstreamFailure() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://models.local/v1/embeddings"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).body("boom"));
        OpenAiCompatibleEmbeddingClient client = new OpenAiCompatibleEmbeddingClient(
                builder.baseUrl("http://models.local/v1").build(), "test-key", "embed-model");

        RagException error = assertThrows(RagException.class, () -> client.embed(List.of("a")));

        assertTrue(error.getMessage().contains("HTTP 500"));
        server.verify();
    }

    @Test
    void chatPostsTheGroundedMessagesAndReadsTheAssistantContent() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://models.local/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer chat-key"))
                .andExpect(content().json("""
                        {
                          "model": "chat-model",
                          "temperature": 0,
                          "messages": [
                            {"role": "system", "content": "Answer only from the provided context. If the context is insufficient, say you don't know."},
                            {"role": "user", "content": "Question: hi"}
                          ]
                        }
                        """))
                .andRespond(withSuccess("""
                        {"choices":[{"message":{"role":"assistant","content":"我不知道。"}}]}
                        """, MediaType.APPLICATION_JSON));
        OpenAiCompatibleChatClient client = new OpenAiCompatibleChatClient(
                builder.baseUrl("http://models.local/v1").build(), "chat-key", "chat-model");

        String answer = client.complete(
                "Answer only from the provided context. If the context is insufficient, say you don't know.",
                "Question: hi");

        assertEquals("我不知道。", answer);
        server.verify();
    }
}
