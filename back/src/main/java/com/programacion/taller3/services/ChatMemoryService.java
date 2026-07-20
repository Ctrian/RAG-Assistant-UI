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
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Service
public class ChatMemoryService {

    private static final Logger LOGGER = LoggerFactory.getLogger(ChatMemoryService.class);
    private static final String GENERAL_INSTRUCTIVE =
            "2023-10-24-INSTRUCTIVO GENERAL DE TITULACIÓN DE GRADO-signed.pdf";
    private static final String COMPLEXIVE_GUIDE = "Guia_Metodologia_Examen_Complexivo.pdf";
    private static final String INTEGRATOR_GUIDE =
            "Guia_Metodologia_Proyecto_Integrador - Aprobada.pdf";
    private static final Pattern ARTICLE_REFERENCE = Pattern.compile(
            "(?iu)art(?:ículo|iculo|\\.)?\\s*(\\d+)"
    );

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
                Eres un asistente académico especializado en normativa de titulación de la
                Universidad Central del Ecuador. Responde con claridad y precisión.
                La memoria de largo plazo de este chat se proporciona por separado y solo
                sirve para mantener el hilo de la conversación, no como fuente normativa.

                Reglas obligatorias para usar el contexto documental:
                - Basa cada afirmación normativa únicamente en el contenido recuperado.
                - Cada fragmento comienza con su nombre de archivo entre corchetes. Cita ese
                  nombre al atribuir una regla y menciona el artículo solo si aparece en el texto.
                - El Instructivo General de Titulación de Grado es una norma institucional.
                - Guia_Metodologia_Examen_Complexivo.pdf corresponde únicamente a la Carrera
                  de Computación y al período indicado en esa guía.
                - Guia_Metodologia_Proyecto_Integrador - Aprobada.pdf corresponde a la
                  Facultad de Ingeniería y Ciencias Aplicadas.
                - No conviertas fechas, ponderaciones, temarios, ejemplos ni procedimientos de
                  una guía particular en reglas generales de toda la Universidad.
                - No completes datos ausentes con conocimiento general ni con suposiciones.
                  Si los fragmentos no bastan, indícalo de forma explícita.
                - No inventes ejemplos, fechas, calificaciones, autoridades o procedimientos.

                Contexto documental recuperado:
                %s
                """.formatted(
                documents.isBlank() ? "Sin contexto documental disponible." : documents
        );
    }

    private String searchDocuments(String query) {
        try {
            var normalizedQuery = query.toLowerCase(Locale.ROOT);
            var documents = selectDocuments(query, normalizedQuery);
            if (documents == null) {
                return "";
            }

            return documents.stream()
                    .map(document -> "[FUENTE: %s]%n%s".formatted(
                            sourceName(document.getMetadata()),
                            document.getText()
                    ))
                    .reduce("", (a, b) -> a + System.lineSeparator() + b)
                    .trim();
        } catch (Exception error) {
            LOGGER.warn("No se pudo recuperar contexto documental; la conversación continuará sin RAG", error);
            return "";
        }
    }

    private List<Document> selectDocuments(String query, String normalizedQuery) {
        var comparesModalities = normalizedQuery.contains("diferenc")
                && normalizedQuery.contains("proyecto integrador")
                && normalizedQuery.contains("examen complexivo");
        if (comparesModalities) {
            var documents = new ArrayList<Document>();
            documents.addAll(searchBySource(query, COMPLEXIVE_GUIDE, 4));
            documents.addAll(searchBySource(query, INTEGRATOR_GUIDE, 4));
            return documents;
        }

        var comparesScopes = normalizedQuery.contains("alcance")
                && (normalizedQuery.contains("institucional")
                || normalizedQuery.contains("carrera")
                || normalizedQuery.contains("facultad"));
        if (comparesScopes) {
            var documents = new ArrayList<Document>();
            documents.addAll(searchBySource(query, GENERAL_INSTRUCTIVE, 2));
            documents.addAll(searchBySource(query, COMPLEXIVE_GUIDE, 2));
            documents.addAll(searchBySource(query, INTEGRATOR_GUIDE, 2));
            return documents;
        }

        if (normalizedQuery.contains("instructivo general")
                || normalizedQuery.matches(".*art(?:ículo|iculo|\\.)?\\s*\\d+.*")) {
            return searchInstructive(query);
        }
        if (normalizedQuery.contains("proyecto integrador")) {
            return searchBySource(query, INTEGRATOR_GUIDE, 8);
        }
        if (normalizedQuery.contains("computación")
                || normalizedQuery.contains("computacion")
                || normalizedQuery.contains("guía metodológica del examen")
                || normalizedQuery.contains("guia metodologica del examen")) {
            return searchBySource(query, COMPLEXIVE_GUIDE, 8);
        }

        return similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(6)
                .build());
    }

    private List<Document> searchInstructive(String query) {
        var articleMatcher = ARTICLE_REFERENCE.matcher(query);
        var articleNumbers = new ArrayList<String>();
        while (articleMatcher.find()) {
            articleNumbers.add(articleMatcher.group(1));
        }
        if (articleNumbers.isEmpty()) {
            return searchBySource(query, GENERAL_INSTRUCTIVE, 8);
        }

        var sourceDocuments = searchBySource(query, GENERAL_INSTRUCTIVE, 40);
        var exactArticles = sourceDocuments.stream()
                .filter(document -> articleNumbers.stream().anyMatch(article ->
                        Pattern.compile("(?iu)art\\.\\s*" + Pattern.quote(article) + "\\D")
                                .matcher(document.getText())
                                .find()))
                .toList();
        return exactArticles.isEmpty()
                ? sourceDocuments.stream().limit(8).toList()
                : exactArticles;
    }

    private List<Document> searchBySource(String query, String source, int topK) {
        return similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(topK)
                .filterExpression("source == '%s'".formatted(source))
                .build());
    }

    private List<Document> similaritySearch(SearchRequest request) {
        var documents = documentVectorStore.similaritySearch(request);
        return documents == null ? List.of() : documents;
    }

    private String sourceName(Map<String, Object> metadata) {
        var source = metadata.get("source");
        return source == null ? "fuente no identificada" : source.toString();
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
