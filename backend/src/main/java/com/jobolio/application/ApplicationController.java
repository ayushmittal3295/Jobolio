package com.jobolio.application;

import com.jobolio.common.PageResponse;
import com.jobolio.security.SecurityUtils;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/applications")
public class ApplicationController {
    private final ApplicationService applicationService;

    public ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @GetMapping
    public PageResponse<ApplicationDtos.ApplicationDto> list(
        @RequestParam(required = false) String q,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String jobSource,
        @RequestParam(required = false) String workMode,
        @RequestParam(required = false) String priority,
        @RequestParam(required = false) String tag,
        @RequestParam(defaultValue = "updatedAt") String sortBy,
        @RequestParam(defaultValue = "desc") String sortDir,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "25") int size
    ) {
        return applicationService.listApplications(
            SecurityUtils.getCurrentUserId(), q, status, jobSource, workMode, priority, tag, sortBy, sortDir, page, size
        );
    }

    @GetMapping("/check-duplicate")
    public ApplicationDtos.DuplicateCheckResult checkDuplicate(
        @RequestParam(required = false) String companyName,
        @RequestParam(required = false) String jobTitle,
        @RequestParam(required = false) String jobPostingUrl
    ) {
        return applicationService.checkDuplicate(SecurityUtils.getCurrentUserId(), companyName, jobTitle, jobPostingUrl);
    }

    @GetMapping("/tags")
    public List<ApplicationDtos.TagDto> listTags() {
        return applicationService.listTags(SecurityUtils.getCurrentUserId());
    }

    @PostMapping
    public ResponseEntity<ApplicationDtos.ApplicationDto> create(
        @Valid @RequestBody ApplicationDtos.UpsertApplicationRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(applicationService.createApplication(SecurityUtils.getCurrentUserId(), req));
    }

    @GetMapping("/{id}")
    public ApplicationDtos.ApplicationDetailDto detail(@PathVariable Long id) {
        return applicationService.getDetail(SecurityUtils.getCurrentUserId(), id);
    }

    @PutMapping("/{id}")
    public ApplicationDtos.ApplicationDto update(
        @PathVariable Long id,
        @Valid @RequestBody ApplicationDtos.UpsertApplicationRequest req
    ) {
        return applicationService.updateApplication(SecurityUtils.getCurrentUserId(), id, req);
    }

    @PatchMapping("/{id}/status")
    public ApplicationDtos.ApplicationDto updateStatus(
        @PathVariable Long id,
        @Valid @RequestBody ApplicationDtos.UpdateStatusRequest req
    ) {
        return applicationService.updateStatus(SecurityUtils.getCurrentUserId(), id, req);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> delete(@PathVariable Long id) {
        applicationService.deleteApplication(SecurityUtils.getCurrentUserId(), id);
        return ResponseEntity.ok(Map.of("message", "Application deleted"));
    }

    @PostMapping("/{id}/events")
    public ResponseEntity<ApplicationDtos.EventDto> addEvent(
        @PathVariable Long id,
        @Valid @RequestBody ApplicationDtos.CreateEventRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(applicationService.addEvent(SecurityUtils.getCurrentUserId(), id, req));
    }

    @PostMapping("/{id}/notes")
    public ResponseEntity<ApplicationDtos.NoteDto> addNote(
        @PathVariable Long id,
        @Valid @RequestBody ApplicationDtos.CreateNoteRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(applicationService.addNote(SecurityUtils.getCurrentUserId(), id, req));
    }

    @DeleteMapping("/{id}/notes/{noteId}")
    public ResponseEntity<Map<String, String>> deleteNote(@PathVariable Long id, @PathVariable Long noteId) {
        applicationService.deleteNote(SecurityUtils.getCurrentUserId(), id, noteId);
        return ResponseEntity.ok(Map.of("message", "Note deleted"));
    }
}
