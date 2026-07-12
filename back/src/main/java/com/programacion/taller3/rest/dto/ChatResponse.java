package com.programacion.taller3.rest.dto;

import com.programacion.taller3.domain.Chat;

import java.time.OffsetDateTime;

public record ChatResponse(
        Long id,
        String title,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        boolean archived
) {
    public static ChatResponse from(Chat chat) {
        return new ChatResponse(
                chat.getId(),
                chat.getTitle(),
                chat.getCreatedAt(),
                chat.getUpdatedAt(),
                chat.isArchived()
        );
    }
}
