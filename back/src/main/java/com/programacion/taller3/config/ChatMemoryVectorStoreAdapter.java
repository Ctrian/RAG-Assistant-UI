package com.programacion.taller3.config;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;

import java.util.HashMap;
import java.util.List;
import java.util.Optional;

/**
 * Keeps chat-memory payloads compatible with Qdrant.
 *
 * Spring AI's vector memory advisor copies provider-specific response metadata
 * into the assistant document. Some OpenAI SDK metadata values are not JSON
 * primitives and cannot be serialized by the Qdrant vector store.
 */
public final class ChatMemoryVectorStoreAdapter implements VectorStore {

    private static final List<String> MEMORY_METADATA_KEYS = List.of(
            "conversationId",
            "messageType"
    );

    private final VectorStore delegate;

    public ChatMemoryVectorStoreAdapter(VectorStore delegate) {
        this.delegate = delegate;
    }

    @Override
    public void add(List<Document> documents) {
        delegate.add(documents.stream().map(this::sanitize).toList());
    }

    @Override
    public void delete(List<String> documentIds) {
        delegate.delete(documentIds);
    }

    @Override
    public void delete(Filter.Expression filterExpression) {
        delegate.delete(filterExpression);
    }

    @Override
    public List<Document> similaritySearch(SearchRequest request) {
        return delegate.similaritySearch(request);
    }

    @Override
    public <T> Optional<T> getNativeClient() {
        return delegate.getNativeClient();
    }

    private Document sanitize(Document document) {
        var metadata = new HashMap<String, Object>();
        for (var key : MEMORY_METADATA_KEYS) {
            var value = document.getMetadata().get(key);
            if (value != null) {
                metadata.put(key, value.toString());
            }
        }

        return Document.builder()
                .text(document.getText())
                .metadata(metadata)
                .build();
    }
}
