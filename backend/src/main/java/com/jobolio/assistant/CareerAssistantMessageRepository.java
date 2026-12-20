package com.jobolio.assistant;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CareerAssistantMessageRepository extends JpaRepository<CareerAssistantMessage, Long> {
    List<CareerAssistantMessage> findByConversationIdAndUserIdOrderByCreatedAtAsc(Long conversationId, Long userId);
}
