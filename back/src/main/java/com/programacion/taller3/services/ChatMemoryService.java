package com.programacion.taller3.services;

import com.programacion.taller3.domain.Chat;
import com.programacion.taller3.domain.ChatMessage;
import com.programacion.taller3.domain.ChatRole;
import com.programacion.taller3.repositories.ChatMessageRepository;
import com.programacion.taller3.repositories.ChatRepository;
import com.programacion.taller3.rest.dto.ChatMessageResponse;
import com.programacion.taller3.rest.dto.ChatResponse;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;

@Service
public class ChatMemoryService {

    private static final int RECENT_MESSAGES_LIMIT = 6;
    private static final int EXCHANGES_BEFORE_SUMMARY = 4;

    private final ChatRepository chatRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatClient chatClient;
    private final VectorStore vectorStore;

    public ChatMemoryService(
            ChatRepository chatRepository,
            ChatMessageRepository messageRepository,
            ChatClient.Builder builder,
            VectorStore vectorStore
    ) {
        this.chatRepository = chatRepository;
        this.messageRepository = messageRepository;
        this.chatClient = builder.build();
        this.vectorStore = vectorStore;
    }

    @Transactional
    public ChatResponse createChat() {
        return ChatResponse.from(chatRepository.save(new Chat()));
    }

    @Transactional(readOnly = true)
    public List<ChatResponse> listChats() {
        return chatRepository.findByArchivedFalseOrderByUpdatedAtDesc()
                .stream()
                .map(ChatResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ChatResponse getChat(Long chatId) {
        return ChatResponse.from(findActiveChat(chatId));
    }

    @Transactional
    public ChatResponse renameChat(Long chatId, String title) {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("El titulo no puede estar vacio");
        }
        var chat = findActiveChat(chatId);
        chat.setTitle(title.trim());
        return ChatResponse.from(chatRepository.save(chat));
    }

    @Transactional
    public void archiveChat(Long chatId) {
        var chat = findActiveChat(chatId);
        chat.setArchived(true);
        chatRepository.save(chat);
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> listMessages(Long chatId) {
        findActiveChat(chatId);
        return messageRepository.findByChatIdOrderByCreatedAtAscIdAsc(chatId)
                .stream()
                .map(ChatMessageResponse::from)
                .toList();
    }

    @Transactional
    public ConversationContext prepareUserMessage(Long chatId, String message) {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("El mensaje no puede estar vacio");
        }

        var chat = findActiveChat(chatId);
        if ("Nuevo chat".equals(chat.getTitle())) {
            chat.setTitle(buildTitle(message));
        }

        saveMessage(chat, ChatRole.USER, message.trim());
        chatRepository.save(chat);

        var recentMessages = new ArrayList<>(messageRepository.findByChatIdOrderByCreatedAtDescIdDesc(
                chatId,
                PageRequest.of(0, RECENT_MESSAGES_LIMIT)
        ));
        recentMessages.sort(Comparator.comparing(ChatMessage::getCreatedAt).thenComparing(ChatMessage::getId));

        return new ConversationContext(chat.getId(), chat.getMemorySummary(), recentMessages, message.trim());
    }

    public Flux<ServerSentEvent<String>> streamAssistantResponse(Long chatId, String message) {
        var context = prepareUserMessage(chatId, message);
        var responseBuffer = new StringBuilder();
        var systemMessage = buildSystemMessage(context.memorySummary(), context.userMessage());

        var tokens = chatClient.prompt()
                .system(systemMessage)
                .user(buildUserMessage(context.recentMessages()))
                .stream()
                .content()
                .doOnNext(responseBuffer::append)
                .map(chunk -> ServerSentEvent.<String>builder()
                        .event("token")
                        .data(Base64.getEncoder().encodeToString(chunk.getBytes(StandardCharsets.UTF_8)))
                        .build());

        var done = Flux.just(ServerSentEvent.<String>builder()
                .event("done")
                .data("[DONE]")
                .build());

        return tokens
                .doOnComplete(() -> saveAssistantMessageAndUpdateSummary(context.chatId(), responseBuffer.toString()))
                .concatWith(done)
                .onErrorResume(error -> Flux.just(ServerSentEvent.<String>builder()
                        .event("error")
                        .data(error.getMessage())
                        .build()));
    }

    @Transactional
    public void saveAssistantMessageAndUpdateSummary(Long chatId, String content) {
        if (content == null || content.isBlank()) {
            return;
        }

        var chat = findActiveChat(chatId);
        saveMessage(chat, ChatRole.ASSISTANT, content);
        chat.setExchangesSinceSummary(chat.getExchangesSinceSummary() + 1);

        if (chat.getExchangesSinceSummary() >= EXCHANGES_BEFORE_SUMMARY) {
            chat.setMemorySummary(generateUpdatedSummary(chat));
            chat.setExchangesSinceSummary(0);
        }

        chatRepository.save(chat);
    }

    private Chat findActiveChat(Long chatId) {
        return chatRepository.findByIdAndArchivedFalse(chatId)
                .orElseThrow(() -> new IllegalArgumentException("Chat no encontrado: " + chatId));
    }

    private void saveMessage(Chat chat, ChatRole role, String content) {
        var chatMessage = new ChatMessage();
        chatMessage.setChat(chat);
        chatMessage.setRole(role);
        chatMessage.setContent(content);
        messageRepository.save(chatMessage);
    }

    private String buildSystemMessage(String memorySummary, String userMessage) {
        var documents = searchDocuments(userMessage);
        return """
                Eres un asistente conversacional. Responde con claridad y usa solo la memoria de este chat.

                Memoria resumida del chat:
                %s

                Contexto documental opcional:
                %s

                No inventes datos que no esten en la conversacion o en el contexto documental.
                """.formatted(
                memorySummary == null || memorySummary.isBlank() ? "Sin memoria previa." : memorySummary,
                documents.isBlank() ? "Sin contexto documental disponible." : documents
        );
    }

    private String buildUserMessage(List<ChatMessage> recentMessages) {
        var builder = new StringBuilder("Mensajes recientes del chat:\n");
        for (var message : recentMessages) {
            builder.append(message.getRole().name())
                    .append(": ")
                    .append(message.getContent())
                    .append("\n");
        }
        builder.append("\nResponde al ultimo mensaje del usuario.");
        return builder.toString();
    }

    private String searchDocuments(String query) {
        try {
            var request = SearchRequest.builder()
                    .query(query)
                    .topK(3)
                    .build();

            var documents = vectorStore.similaritySearch(request);
            if (documents == null) {
                return "";
            }

            return documents.stream()
                    .map(Document::getText)
                    .reduce("", (a, b) -> a + System.lineSeparator() + b)
                    .trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    private String generateUpdatedSummary(Chat chat) {
        var recentMessages = messageRepository.findByChatIdOrderByCreatedAtDescIdDesc(
                chat.getId(),
                PageRequest.of(0, 20)
        );
        recentMessages.sort(Comparator.comparing(ChatMessage::getCreatedAt).thenComparing(ChatMessage::getId));

        var transcript = buildUserMessage(recentMessages);
        try {
            return chatClient.prompt()
                    .system("""
                            Actualiza la memoria resumida de este chat.
                            Conserva solo datos importantes: objetivos, decisiones, preferencias, restricciones y hechos utiles.
                            No copies toda la conversacion. Maximo 180 palabras.
                            """)
                    .user("""
                            Memoria anterior:
                            %s

                            Conversacion reciente:
                            %s
                            """.formatted(chat.getMemorySummary(), transcript))
                    .call()
                    .content();
        } catch (Exception ignored) {
            return chat.getMemorySummary();
        }
    }

    private String buildTitle(String message) {
        var compact = message.replaceAll("\\s+", " ").trim();
        if (compact.length() <= 50) {
            return compact;
        }
        return compact.substring(0, 47) + "...";
    }

    public record ConversationContext(
            Long chatId,
            String memorySummary,
            List<ChatMessage> recentMessages,
            String userMessage
    ) {
    }
}
