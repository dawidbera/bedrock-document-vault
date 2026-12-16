package com.vault.backend;

import com.vault.backend.model.DocumentEntity;
import com.vault.backend.model.SummaryStatus;
import com.vault.backend.repository.DocumentRepository;
import com.vault.backend.service.BedrockOnDemandSummarizer;
import com.vault.backend.service.S3StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DocumentControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private DocumentRepository repository;

    @MockitoBean
    private S3StorageService s3StorageService;

    @MockitoBean
    private BedrockOnDemandSummarizer onDemandSummarizer;

    @BeforeEach
    void cleanDb() {
        repository.deleteAll();
    }

    @Test
    void healthEndpointReturnsConfigurationSummary() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.s3Bucket").value("test-vault-bucket"))
                .andExpect(jsonPath("$.bedrockModelId").value("anthropic.claude-3-haiku-20240307-v1:0"));
    }

    @Test
    void fullDocumentLifecycleUploadSummarizeFilterAndDelete() throws Exception {
        byte[] content = "Bedrock summarizes enterprise documents asynchronously.".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "architecture-overview.txt",
                MediaType.TEXT_PLAIN_VALUE,
                content
        );

        MvcResult uploadResult = mockMvc.perform(multipart("/api/v1/documents").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.filename").value("architecture-overview.txt"))
                .andExpect(jsonPath("$.summaryStatus").value("PENDING"))
                .andReturn();

        String body = uploadResult.getResponse().getContentAsString();
        String id = com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(body).get("id").asText();

        verify(s3StorageService).upload(eq("test-vault-bucket"), anyString(), eq("text/plain"), eq(content));

        when(s3StorageService.download(eq("test-vault-bucket"), anyString())).thenReturn(content);
        when(onDemandSummarizer.summarize(eq("architecture-overview.txt"), eq("text/plain"), eq(content)))
                .thenReturn(new BedrockOnDemandSummarizer.SummaryOutput(
                        "Bedrock handles async summarization. Summaries are stored in RDS.",
                        "ai, bedrock, cloud"
                ));

        mockMvc.perform(post("/api/v1/documents/{id}/summarize", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summaryStatus").value("SUMMARIZED"))
                .andExpect(jsonPath("$.aiSummary").value("Bedrock handles async summarization. Summaries are stored in RDS."))
                .andExpect(jsonPath("$.aiTags", hasItem("bedrock")));

        mockMvc.perform(get("/api/v1/documents").param("q", "RDS").param("status", "SUMMARIZED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id));

        mockMvc.perform(get("/api/v1/documents/{id}/download", id))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"architecture-overview.txt\""));

        mockMvc.perform(delete("/api/v1/documents/{id}", id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/documents/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsUnsupportedFileExtensionWithBadRequest() throws Exception {
        MockMultipartFile executable = new MockMultipartFile(
                "file",
                "malware.exe",
                "application/octet-stream",
                "binary".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/api/v1/documents").file(executable))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void returnsAiSummarySavedDirectlyByLambdaInRds() throws Exception {
        DocumentEntity entity = new DocumentEntity();
        entity.setId(UUID.randomUUID());
        entity.setFilename("lambda-processed.pdf");
        entity.setContentType("application/pdf");
        entity.setFileSize(4096);
        entity.setS3Bucket("test-vault-bucket");
        entity.setS3Key("documents/lambda-processed.pdf");
        entity.setAiSummary("Lambda processed this PDF via Bedrock. The summary is ready for review.");
        entity.setAiTags("pdf, lambda");
        entity.setSummaryStatus(SummaryStatus.SUMMARIZED);
        repository.save(entity);

        mockMvc.perform(get("/api/v1/documents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].aiSummary").value("Lambda processed this PDF via Bedrock. The summary is ready for review."))
                .andExpect(jsonPath("$[0].summaryStatus").value("SUMMARIZED"));
    }
}
