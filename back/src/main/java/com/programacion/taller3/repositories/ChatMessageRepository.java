package com.programacion.taller3.repositories;

import com.programacion.taller3.domain.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    List<ChatMessage> findByChatIdOrderByCreatedAtAscIdAsc(Long chatId);

    List<ChatMessage> findByChatIdOrderByCreatedAtDescIdDesc(Long chatId, Pageable pageable);
}
