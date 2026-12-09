package com.knowledgerag.qa;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.knowledgerag.common.RagException;
import com.knowledgerag.retrieve.RetrieveService;
import com.knowledgerag.store.ScoredChunk;

/**
 * 在线问答：先检索，再把命中的分块写进提示词，调用对话模型。回答和引用一起返回。
 */
public class AskService {

    private static final Logger log = LoggerFactory.getLogger(AskService.class);

    private final RetrieveService retrieveService;
    private final ChatClient chatClient;

    public AskService(RetrieveService retrieveService, ChatClient chatClient) {
        this.retrieveService = retrieveService;
        this.chatClient = chatClient;
    }

    public AskResult ask(String question, Integer topK) {
        List<ScoredChunk> chunks = retrieveService.retrieve(question, topK);
        String answer = chatClient.complete(GroundedPrompt.SYSTEM, GroundedPrompt.userMessage(question, chunks));
        if (answer == null || answer.isBlank()) {
            throw RagException.upstream("Chat model returned an empty answer");
        }
        log.info("Answered question with {} citation(s)", chunks.size());
        return new AskResult(answer.strip(), chunks);
    }
}
