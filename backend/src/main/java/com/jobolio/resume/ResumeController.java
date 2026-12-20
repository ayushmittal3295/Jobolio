package com.jobolio.resume;

import com.jobolio.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/resumes")
public class ResumeController {
    private final ResumeService resumeService;

    public ResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    @GetMapping
    public List<ResumeDtos.ResumeDto> list() {
        return resumeService.listResumes(SecurityUtils.getCurrentUserId());
    }

    @GetMapping("/{id}")
    public ResumeDtos.ResumeDetailDto detail(@PathVariable Long id) {
        return resumeService.getResumeDetail(SecurityUtils.getCurrentUserId(), id);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResumeDtos.ResumeDto> upload(
        @RequestParam("file") MultipartFile file,
        @RequestParam(value = "versionName", required = false) String versionName,
        @RequestParam(value = "category", required = false, defaultValue = "General") String category,
        @RequestParam(value = "primaryResume", required = false, defaultValue = "false") boolean primaryResume
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(resumeService.uploadResume(SecurityUtils.getCurrentUserId(), file, versionName, category, primaryResume));
    }

    @PutMapping("/{id}")
    public ResumeDtos.ResumeDto update(@PathVariable Long id, @Valid @RequestBody ResumeDtos.UpdateResumeRequest req) {
        return resumeService.updateResume(SecurityUtils.getCurrentUserId(), id, req);
    }

    @PostMapping("/{id}/analyze")
    public ResumeDtos.ResumeAnalysisDto analyze(@PathVariable Long id) {
        return resumeService.analyzeResume(SecurityUtils.getCurrentUserId(), id);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> download(@PathVariable Long id) {
        Long userId = SecurityUtils.getCurrentUserId();
        Resume resume = resumeService.getOwnedResume(userId, id);
        Resource resource = resumeService.downloadResume(userId, id);
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + resume.getOriginalFilename() + "\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(resource);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> delete(@PathVariable Long id) {
        resumeService.deleteResume(SecurityUtils.getCurrentUserId(), id);
        return ResponseEntity.ok(Map.of("message", "Resume deleted"));
    }
}
