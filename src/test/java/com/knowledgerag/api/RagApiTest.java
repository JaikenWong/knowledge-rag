package com.knowledgerag.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.knowledgerag.embed.EmbeddingClient;
import com.knowledgerag.qa.ChatClient;
import com.knowledgerag.store.StoredDocument;
import com.knowledgerag.store.VectorStore;

@SpringBootTest
@AutoConfigureMockMvc
class RagApiTest {

    private static final String STORE_PATH = storePath();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("rag.store.path", () -> STORE_PATH);
        registry.add("rag.embedding.api-key", () -> "test-key");
        registry.add("rag.chat.api-key", () -> "test-key");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private VectorStore store;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private EmbeddingClient embeddingClient;

    @MockitoBean
    private ChatClient chatClient;

    @BeforeEach
    void resetDocumentsAndModels() {
        clearInvocations(embeddingClient, chatClient);
        when(embeddingClient.embed(any())).thenAnswer(invocation -> {
            List<String> texts = invocation.getArgument(0);
            return texts.stream().map(RagApiTest::embed).toList();
        });
        when(chatClient.complete(anyString(), anyString())).thenReturn("mocked-answer");
        for (StoredDocument document : List.copyOf(store.list())) {
            store.delete(document.id());
        }
    }

    @Test
    void healthIsUp() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));
    }

    @Test
    void ingestRetrieveAskReplaceAndDelete() throws Exception {
        MvcResult created = mockMvc.perform(post("/api/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filename":"notes.md","title":"笔记","content":"# 主题\\n\\nUNIQUE-APPLE-7 是离线步骤里的标记。"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("笔记"))
                .andExpect(jsonPath("$.chunkCount").value(1))
                .andReturn();
        String id = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].chunkCount").value(1));

        mockMvc.perform(get("/api/documents/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunks[0].text").value(containsString("UNIQUE-APPLE-7")))
                .andExpect(jsonPath("$.chunks[0].embedding").doesNotExist());

        clearInvocations(chatClient);
        mockMvc.perform(post("/api/retrieve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"UNIQUE-APPLE-7 在哪\",\"topK\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunks[0].docId").value(id))
                .andExpect(jsonPath("$.chunks[0].filename").value("notes.md"))
                .andExpect(jsonPath("$.chunks[0].chunkIndex").value(0))
                .andExpect(jsonPath("$.chunks[0].score").exists())
                .andExpect(jsonPath("$.answer").doesNotExist());
        verify(chatClient, never()).complete(anyString(), anyString());

        mockMvc.perform(post("/api/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"UNIQUE-APPLE-7 是什么\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("mocked-answer"))
                .andExpect(jsonPath("$.citations[0].docId").value(id))
                .andExpect(jsonPath("$.citations[0].filename").value("notes.md"))
                .andExpect(jsonPath("$.citations[0].text").value(containsString("UNIQUE-APPLE-7")));

        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> user = ArgumentCaptor.forClass(String.class);
        verify(chatClient).complete(system.capture(), user.capture());
        assertTrue(system.getValue().contains("Answer only from the provided context"));
        assertTrue(system.getValue().contains("say you don't know"));
        assertTrue(user.getValue().contains("UNIQUE-APPLE-7"));

        mockMvc.perform(post("/api/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"filename":"notes.md","content":"# 主题\\n\\nUNIQUE-ORANGE-9 替换了旧分块。"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.title").value("notes"));

        mockMvc.perform(get("/api/documents/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunks[0].text").value(containsString("UNIQUE-ORANGE-9")))
                .andExpect(jsonPath("$.chunks[0].text").value(not(containsString("UNIQUE-APPLE-7"))));

        mockMvc.perform(delete("/api/documents/" + id))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/documents/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value(containsString("not found")));
    }

    @Test
    void multipartIngestAndSampleDocumentsCanBeRetrieved() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "samples.md",
                "text/markdown",
                "# 上传\n\nMULTIPART-TOKEN-1 来自文件。".getBytes());
        mockMvc.perform(multipart("/api/documents").file(file).param("title", "上传样例"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.filename").value("samples.md"))
                .andExpect(jsonPath("$.title").value("上传样例"));

        String intro = Files.readString(Path.of("samples/rag-intro.md"));
        String faq = Files.readString(Path.of("samples/team-faq.md"));
        mockMvc.perform(post("/api/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IngestRequest(null, "RAG 介绍", "rag-intro.md", intro))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new IngestRequest(null, "团队约定", "team-faq.md", faq))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/retrieve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"CHUNK-LIMIT-800 是多少\",\"topK\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunks[0].filename").value("rag-intro.md"))
                .andExpect(jsonPath("$.chunks[0].text").value(containsString("CHUNK-LIMIT-800")));

        mockMvc.perform(post("/api/retrieve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"RELEASE-WINDOW-WED 是哪天\",\"topK\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunks[0].filename").value("team-faq.md"))
                .andExpect(jsonPath("$.chunks[0].text").value(containsString("RELEASE-WINDOW-WED")));
    }

    @Test
    void rejectsPdfEmptyQuestionAndUnknownDocument() throws Exception {
        mockMvc.perform(post("/api/documents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filename\":\"book.pdf\",\"content\":\"hello\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value(containsString("PDF")));

        mockMvc.perform(post("/api/ask")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"   \"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/documents/missing-doc"))
                .andExpect(status().isNotFound());
    }

    /**
     * 测试用的假向量：每个锚点占一个维度，互不干扰。没有锚点的文本落到最后一维。
     */
    private static float[] embed(String text) {
        float[] vector = new float[5];
        if (text.contains("CHUNK-LIMIT-800")) {
            vector[0] = 1f;
        }
        if (text.contains("RELEASE-WINDOW-WED")) {
            vector[1] = 1f;
        }
        if (text.contains("UNIQUE-APPLE-7")) {
            vector[2] = 1f;
        }
        if (text.contains("UNIQUE-ORANGE-9")) {
            vector[3] = 1f;
        }
        if (vector[0] == 0f && vector[1] == 0f && vector[2] == 0f && vector[3] == 0f) {
            vector[4] = 1f;
        }
        return vector;
    }

    private static String storePath() {
        try {
            return Files.createTempDirectory("rag-api").resolve("store.json").toString();
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }
}
