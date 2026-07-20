package com.programacion.taller3.services;

import com.programacion.taller3.domain.Chat;
import com.programacion.taller3.domain.ChatMessage;
import com.programacion.taller3.domain.ChatRole;
import com.programacion.taller3.repositories.ChatMessageRepository;
import com.programacion.taller3.repositories.ChatRepository;
import com.programacion.taller3.rest.dto.ChatMessageResponse;
import com.programacion.taller3.rest.dto.ChatResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.VectorStoreChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

@Service
public class ChatMemoryService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ChatMemoryService.class);

    private final ChatRepository chatRepository;
    private final ChatMessageRepository messageRepository;
    private final ChatClient chatClient;
    private final VectorStore documentVectorStore;

    public ChatMemoryService(
            ChatRepository chatRepository,
            ChatMessageRepository messageRepository,
            ChatClient.Builder builder,
            @Qualifier("documentVectorStore") VectorStore documentVectorStore,
            @Qualifier("chatMemoryVectorStore") VectorStore chatMemoryVectorStore,
            @Value("${app.chat-memory.top-k:10}") int chatMemoryTopK
    ) {
        this.chatRepository = chatRepository;
        this.messageRepository = messageRepository;
        this.chatClient = builder
                .defaultAdvisors(VectorStoreChatMemoryAdvisor.builder(chatMemoryVectorStore)
                        .defaultTopK(chatMemoryTopK)
                        .build())
                .build();
        this.documentVectorStore = documentVectorStore;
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

        return new ConversationContext(chat.getId(), message.trim());
    }

    public Flux<ServerSentEvent<String>> streamAssistantResponse(Long chatId, String message) {
        var context = prepareUserMessage(chatId, message);
        var responseBuffer = new StringBuilder();
        var systemMessage = buildSystemMessage(context.userMessage());

        var tokens = chatClient.prompt()
                .system(systemMessage)
                .user(context.userMessage())
                .advisors(advisor -> advisor.param(
                        ChatMemory.CONVERSATION_ID,
                        context.chatId().toString()
                ))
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
                .doOnComplete(() -> saveAssistantMessage(context.chatId(), responseBuffer.toString()))
                .concatWith(done)
                .onErrorResume(error -> Flux.just(ServerSentEvent.<String>builder()
                        .event("error")
                        .data(error.getMessage())
                        .build()));
    }

    @Transactional
    public void saveAssistantMessage(Long chatId, String content) {
        if (content == null || content.isBlank()) {
            return;
        }

        var chat = findActiveChat(chatId);
        saveMessage(chat, ChatRole.ASSISTANT, content);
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

    private String buildSystemMessage(String userMessage) {
        var documents = searchDocuments(userMessage);
        return """
                Eres un asistente conversacional. Responde con claridad.
                La memoria de largo plazo de este chat se proporciona por separado.

                Contexto documental opcional:
                %s

                No inventes datos que no esten en la conversacion o en el contexto documental.
                """.formatted(
                documents.isBlank() ? "Sin contexto documental disponible." : documents
        );
    }

    private String searchDocuments(String query) {
        try {
            var request = SearchRequest.builder()
                    .query(query)
                    .topK(3)
                    .build();

            var documents = documentVectorStore.similaritySearch(request);
            if (documents == null) {
                return "";
            }

            return documents.stream()
                    .map(Document::getText)
                    .reduce("", (a, b) -> a + System.lineSeparator() + b)
                    .trim();
        } catch (Exception error) {
            LOGGER.warn("No se pudo recuperar contexto documental; la conversación continuará sin RAG", error);
            return "";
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
            String userMessage
    ) {
    }
}
