package com.knowledgerag.qa;

import java.util.List;

import com.knowledgerag.store.ScoredChunk;

public record AskResult(String answer, List<ScoredChunk> citations) {
}
