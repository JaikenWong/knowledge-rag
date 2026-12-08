package com.knowledgerag.api;

import java.util.List;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.knowledgerag.retrieve.RetrieveService;
import com.knowledgerag.store.ScoredChunk;

import jakarta.validation.Valid;

/**
 * 只返回分块、分数和来源，不调用对话模型。给以后的 agent 或调试检索用。
 */
@RestController
@RequestMapping("/api/retrieve")
public class RetrieveController {

    private final RetrieveService retrieveService;

    public RetrieveController(RetrieveService retrieveService) {
        this.retrieveService = retrieveService;
    }

    @PostMapping
    public RetrieveResponse retrieve(@Valid @RequestBody QuestionRequest request) {
        List<ScoredChunk> chunks = retrieveService.retrieve(request.question(), request.topK());
        return new RetrieveResponse(chunks.stream().map(RetrieveResponse.RetrievedChunk::from).toList());
    }
}
