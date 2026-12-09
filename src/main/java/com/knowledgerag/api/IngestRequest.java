package com.knowledgerag.api;

import jakarta.validation.constraints.NotBlank;

public record IngestRequest(
        String id,
        String title,
        String filename,
        @NotBlank String content
) {
}
