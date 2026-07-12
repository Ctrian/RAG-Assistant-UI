package com.programacion.taller3.rest;

import com.programacion.taller3.rest.dto.ChatMessageResponse;
import com.programacion.taller3.rest.dto.ChatResponse;
import com.programacion.taller3.rest.dto.RenameChatRequest;
import com.programacion.taller3.services.ChatMemoryService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;

@RestController
@RequestMapping("/api/chats")
@CrossOrigin(origins = {"http://localhost:5173", "http://127.0.0.1:5173"})
public class ChatController {

    private final ChatMemoryService chatMemoryService;

    public ChatController(ChatMemoryService chatMemoryService) {
        this.chatMemoryService = chatMemoryService;
    }

    @PostMapping
    public ResponseEntity<ChatResponse> createChat() {
        return ResponseEntity.status(HttpStatus.CREATED).body(chatMemoryService.createChat());
    }

    @GetMapping
    public List<ChatResponse> listChats() {
        return chatMemoryService.listChats();
    }

    @GetMapping("/{chatId}")
    public ChatResponse getChat(@PathVariable Long chatId) {
        return chatMemoryService.getChat(chatId);
    }

    @PatchMapping("/{chatId}")
    public ChatResponse renameChat(
            @PathVariable Long chatId,
            @RequestBody RenameChatRequest request
    ) {
        return chatMemoryService.renameChat(chatId, request.title());
    }

    @DeleteMapping("/{chatId}")
    public ResponseEntity<Void> archiveChat(@PathVariable Long chatId) {
        chatMemoryService.archiveChat(chatId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{chatId}/messages")
    public List<ChatMessageResponse> listMessages(@PathVariable Long chatId) {
        return chatMemoryService.listMessages(chatId);
    }

    @PostMapping(
            path = "/{chatId}/messages/stream",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE
    )
    public Flux<ServerSentEvent<String>> streamMessage(
            @PathVariable Long chatId,
            @RequestBody ChatRequest request
    ) {
        return chatMemoryService.streamAssistantResponse(chatId, request.message());
    }
}
