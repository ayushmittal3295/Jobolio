package com.jobolio.assistant;

import com.jobolio.ai.AiAnalysisService;
import com.jobolio.ai.GeminiClient;
import com.jobolio.application.Application;
import com.jobolio.application.ApplicationRepository;
import com.jobolio.common.ResourceNotFoundException;
import com.jobolio.interview.Interview;
import com.jobolio.interview.InterviewRepository;
import com.jobolio.resume.Resume;
import com.jobolio.resume.ResumeRepository;
import com.jobolio.security.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Service
public class CareerAssistantService {
    private final CareerAssistantConversationRepository convRepo;
    private final CareerAssistantMessageRepository msgRepo;
    private final ApplicationRepository appRepo;
    private final ResumeRepository resumeRepo;
    private final InterviewRepository interviewRepo;
    private final AiAnalysisService aiAnalysisService;
    private final GeminiClient geminiClient;

    public record ConversationDto(Long id, String title, Instant createdAt, Instant updatedAt) {}
    public record MessageDto(Long id, Long conversationId, String role, String content, Instant createdAt) {}
    public record ChatRequest(Long conversationId, @NotBlank String message, boolean includeWorkspaceContext) {}
    public record ChatResponse(ConversationDto conversation, MessageDto userMessage, MessageDto assistantMessage, boolean geminiActive) {}

    public CareerAssistantService(
        CareerAssistantConversationRepository convRepo,
        CareerAssistantMessageRepository msgRepo,
        ApplicationRepository appRepo,
        ResumeRepository resumeRepo,
        InterviewRepository interviewRepo,
        AiAnalysisService aiAnalysisService,
        GeminiClient geminiClient
    ) {
        this.convRepo = convRepo;
        this.msgRepo = msgRepo;
        this.appRepo = appRepo;
        this.resumeRepo = resumeRepo;
        this.interviewRepo = interviewRepo;
        this.aiAnalysisService = aiAnalysisService;
        this.geminiClient = geminiClient;
    }

    @Transactional(readOnly = true)
    public List<ConversationDto> listConversations(Long userId) {
        return convRepo.findByUserIdOrderByUpdatedAtDesc(userId).stream()
            .map(c -> new ConversationDto(c.getId(), c.getTitle(), c.getCreatedAt(), c.getUpdatedAt()))
            .toList();
    }

    @Transactional(readOnly = true)
    public List<MessageDto> getMessages(Long userId, Long conversationId) {
        convRepo.findByIdAndUserId(conversationId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
        return msgRepo.findByConversationIdAndUserIdOrderByCreatedAtAsc(conversationId, userId).stream()
            .map(m -> new MessageDto(m.getId(), m.getConversationId(), m.getRole(), m.getContent(), m.getCreatedAt()))
            .toList();
    }

    @Transactional
    public ChatResponse sendMessage(Long userId, ChatRequest req) {
        CareerAssistantConversation conv;
        if (req.conversationId() != null) {
            conv = convRepo.findByIdAndUserId(req.conversationId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
        } else {
            conv = new CareerAssistantConversation();
            conv.setUserId(userId);
            String title = req.message().trim();
            conv.setTitle(title.length() > 60 ? title.substring(0, 60) + "..." : title);
            conv = convRepo.save(conv);
        }

        List<CareerAssistantMessage> prior = msgRepo.findByConversationIdAndUserIdOrderByCreatedAtAsc(conv.getId(), userId);
        List<Map<String, String>> history = prior.stream()
            .skip(Math.max(0, prior.size() - 12))
            .map(m -> Map.of("role", m.getRole(), "content", m.getContent()))
            .toList();

        CareerAssistantMessage userMsg = new CareerAssistantMessage();
        userMsg.setConversationId(conv.getId());
        userMsg.setUserId(userId);
        userMsg.setRole("user");
        userMsg.setContent(req.message().trim());
        userMsg = msgRepo.save(userMsg);

        String context = req.includeWorkspaceContext() ? buildWorkspaceContext(userId) : "Workspace context sharing disabled by user.";
        String replyText = aiAnalysisService.chatCareerAssistant(context, history, req.message().trim());

        CareerAssistantMessage assistantMsg = new CareerAssistantMessage();
        assistantMsg.setConversationId(conv.getId());
        assistantMsg.setUserId(userId);
        assistantMsg.setRole("assistant");
        assistantMsg.setContent(replyText);
        assistantMsg = msgRepo.save(assistantMsg);

        conv.setUpdatedAt(Instant.now());
        conv = convRepo.save(conv);

        return new ChatResponse(
            new ConversationDto(conv.getId(), conv.getTitle(), conv.getCreatedAt(), conv.getUpdatedAt()),
            new MessageDto(userMsg.getId(), conv.getId(), userMsg.getRole(), userMsg.getContent(), userMsg.getCreatedAt()),
            new MessageDto(assistantMsg.getId(), conv.getId(), assistantMsg.getRole(), assistantMsg.getContent(), assistantMsg.getCreatedAt()),
            geminiClient.isConfigured()
        );
    }

    @Transactional
    public void deleteConversation(Long userId, Long conversationId) {
        CareerAssistantConversation conv = convRepo.findByIdAndUserId(conversationId, userId)
            .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
        convRepo.delete(conv);
    }

    private String buildWorkspaceContext(Long userId) {
        List<Application> apps = appRepo.findByUserIdOrderByUpdatedAtDesc(userId);
        List<Resume> resumes = resumeRepo.findByUserIdOrderByPrimaryResumeDescUpdatedAtDesc(userId);
        List<Interview> interviews = interviewRepo.findByUserIdOrderByInterviewDateAscInterviewTimeAsc(userId);

        StringBuilder sb = new StringBuilder();
        sb.append("- Tracked Applications: ").append(apps.size()).append("\n");
        apps.stream().limit(8).forEach(a ->
            sb.append("  * ").append(a.getCompanyName()).append(" — ").append(a.getJobTitle())
              .append(" [").append(a.getStatus()).append(", Priority: ").append(a.getPriority()).append("]\n")
        );
        sb.append("- Resumes Uploaded: ").append(resumes.size()).append("\n");
        resumes.stream().limit(3).forEach(r ->
            sb.append("  * ").append(r.getVersionName()).append(" (").append(r.getCategory()).append(")\n")
        );
        sb.append("- Scheduled Interviews: ").append(interviews.size()).append("\n");
        interviews.stream().limit(4).forEach(iv ->
            sb.append("  * ").append(iv.getCompanyName()).append(" — ").append(iv.getInterviewType())
              .append(" on ").append(iv.getInterviewDate()).append("\n")
        );
        return sb.toString();
    }

    @RestController
    @RequestMapping("/api/v1/assistant")
    public static class CareerAssistantController {
        private final CareerAssistantService assistantService;
        private final GeminiClient geminiClient;

        public CareerAssistantController(CareerAssistantService assistantService, GeminiClient geminiClient) {
            this.assistantService = assistantService;
            this.geminiClient = geminiClient;
        }

        @GetMapping("/status")
        public Map<String, Object> status() {
            return Map.of(
                "geminiConfigured", geminiClient.isConfigured(),
                "model", geminiClient.getModelName(),
                "suggestedPrompts", List.of(
                    "Prioritize my active applications for this week",
                    "Write a crisp recruiter follow-up message for my pending applications",
                    "Help me prepare for my upcoming technical interview",
                    "Analyze my skill gaps based on my resumes and target roles"
                )
            );
        }

        @GetMapping("/conversations")
        public List<ConversationDto> listConversations() {
            return assistantService.listConversations(SecurityUtils.getCurrentUserId());
        }

        @GetMapping("/conversations/{id}/messages")
        public List<MessageDto> getMessages(@PathVariable Long id) {
            return assistantService.getMessages(SecurityUtils.getCurrentUserId(), id);
        }

        @PostMapping("/chat")
        public ResponseEntity<ChatResponse> chat(@Valid @RequestBody ChatRequest req) {
            return ResponseEntity.status(HttpStatus.OK)
                .body(assistantService.sendMessage(SecurityUtils.getCurrentUserId(), req));
        }

        @DeleteMapping("/conversations/{id}")
        public ResponseEntity<Map<String, String>> deleteConversation(@PathVariable Long id) {
            assistantService.deleteConversation(SecurityUtils.getCurrentUserId(), id);
            return ResponseEntity.ok(Map.of("message", "Conversation deleted"));
        }
    }
}
