package com.programacion.taller3.rest.dto;

import com.programacion.taller3.domain.ChatMessage;

import java.time.OffsetDateTime;

public record ChatMessageResponse(
        Long id,
        Long chatId,
        String role,
        String content,
        OffsetDateTime createdAt
) {
    public static ChatMessageResponse from(ChatMessage message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getChat().getId(),
                message.getRole().name(),
                message.getContent(),
                message.getCreatedAt()
        );
    }
}
