package com.vault.backend.controller;

import com.vault.backend.dto.DocumentResponse;
import com.vault.backend.model.SummaryStatus;
import com.vault.backend.service.DocumentService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

/**
 * REST endpoints for uploading, querying, summarizing, downloading, and deleting vault documents.
 */
@RestController
@RequestMapping("/api/v1/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<DocumentResponse> upload(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.status(HttpStatus.CREATED).body(documentService.uploadDocument(file));
    }

    @GetMapping
    public List<DocumentResponse> list(
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "status", required = false) SummaryStatus status
    ) {
        return documentService.listDocuments(query, status);
    }

    @GetMapping("/{id}")
    public DocumentResponse get(@PathVariable("id") UUID id) {
        return documentService.getDocument(id);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable("id") UUID id) {
        DocumentService.DownloadedDocument doc = documentService.downloadDocument(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(doc.contentType()));
        headers.setContentDisposition(ContentDisposition.attachment().filename(doc.filename()).build());
        return ResponseEntity.ok().headers(headers).body(doc.bytes());
    }

    @PostMapping("/{id}/summarize")
    public DocumentResponse summarizeNow(@PathVariable("id") UUID id) {
        return documentService.summarizeNow(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") UUID id) {
        documentService.deleteDocument(id);
        return ResponseEntity.noContent().build();
    }
}
