package com.jobolio.assistant;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface CareerAssistantConversationRepository extends JpaRepository<CareerAssistantConversation, Long> {
    List<CareerAssistantConversation> findByUserIdOrderByUpdatedAtDesc(Long userId);
    Optional<CareerAssistantConversation> findByIdAndUserId(Long id, Long userId);
}
