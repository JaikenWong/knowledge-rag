package com.knowledgerag.api;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.knowledgerag.common.RagException;
import com.knowledgerag.ingest.IngestService;
import com.knowledgerag.store.StoredDocument;
import com.knowledgerag.store.VectorStore;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final IngestService ingestService;
    private final VectorStore store;

    public DocumentController(IngestService ingestService, VectorStore store) {
        this.ingestService = ingestService;
        this.store = store;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public DocumentSummary ingestJson(@Valid @RequestBody IngestRequest request) {
        StoredDocument document = ingestService.ingest(request.id(), request.filename(), request.title(), request.content());
        return DocumentSummary.from(document);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public DocumentSummary ingestFile(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "id", required = false) String id,
            @RequestParam(value = "title", required = false) String title) {
        if (file == null || file.isEmpty()) {
            throw RagException.badRequest("File is empty");
        }
        String content;
        try {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw RagException.badRequest("Cannot read uploaded file");
        }
        StoredDocument document = ingestService.ingest(id, file.getOriginalFilename(), title, content);
        return DocumentSummary.from(document);
    }

    @GetMapping
    public List<DocumentSummary> list() {
        return store.list().stream().map(DocumentSummary::from).toList();
    }

    @GetMapping("/{id}")
    public DocumentDetail get(@PathVariable String id) {
        return store.find(id)
                .map(DocumentDetail::from)
                .orElseThrow(() -> RagException.notFound("Document not found: " + id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        if (!store.delete(id)) {
            throw RagException.notFound("Document not found: " + id);
        }
        return ResponseEntity.noContent().build();
    }
}
