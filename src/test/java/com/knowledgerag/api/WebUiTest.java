package com.knowledgerag.api;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.knowledgerag.embed.EmbeddingClient;
import com.knowledgerag.qa.ChatClient;

@SpringBootTest
@AutoConfigureMockMvc
class WebUiTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        try {
            String path = Files.createTempDirectory("rag-ui").resolve("store.json").toString();
            registry.add("rag.store.path", () -> path);
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
        registry.add("rag.embedding.api-key", () -> "test-key");
        registry.add("rag.chat.api-key", () -> "test-key");
    }

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EmbeddingClient embeddingClient;

    @MockitoBean
    private ChatClient chatClient;

    @Test
    void rootForwardsToTheLandingPage() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("index.html"));
    }

    @Test
    void servesTheBrandedLandingPage() throws Exception {
        MvcResult result = mockMvc.perform(get("/index.html").accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andReturn();
        String body = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        assertTrue(body.contains("knowledge-rag"));
        assertTrue(body.contains("把文档变成可引用的回答"));
        assertTrue(body.contains("知识库"));
        assertTrue(body.contains("提问"));
        assertTrue(body.contains("/css/app.css"));
        assertTrue(body.contains("/js/app.js"));
    }

    @Test
    void servesStylesAndScript() throws Exception {
        MvcResult css = mockMvc.perform(get("/css/app.css")).andExpect(status().isOk()).andReturn();
        assertTrue(new String(css.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8).contains("--accent"));

        MvcResult js = mockMvc.perform(get("/js/app.js")).andExpect(status().isOk()).andReturn();
        assertTrue(new String(js.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8).contains("/api/ask"));
    }
}
