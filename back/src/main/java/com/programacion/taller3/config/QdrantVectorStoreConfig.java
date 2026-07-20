package com.programacion.taller3.config;

import io.qdrant.client.QdrantClient;
import org.springframework.ai.embedding.BatchingStrategy;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.qdrant.QdrantVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.qdrant.autoconfigure.QdrantVectorStoreProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class QdrantVectorStoreConfig {

    @Bean("documentVectorStore")
    @Primary
    QdrantVectorStore documentVectorStore(
            QdrantClient qdrantClient,
            EmbeddingModel embeddingModel,
            BatchingStrategy batchingStrategy,
            QdrantVectorStoreProperties properties
    ) {
        return buildVectorStore(
                qdrantClient,
                embeddingModel,
                batchingStrategy,
                properties.getCollectionName(),
                properties.isInitializeSchema()
        );
    }

    @Bean("chatMemoryQdrantVectorStore")
    QdrantVectorStore chatMemoryQdrantVectorStore(
            QdrantClient qdrantClient,
            EmbeddingModel embeddingModel,
            BatchingStrategy batchingStrategy,
            QdrantVectorStoreProperties properties,
            @Value("${app.chat-memory.collection-name:chat-memory}") String collectionName
    ) {
        return buildVectorStore(
                qdrantClient,
                embeddingModel,
                batchingStrategy,
                collectionName,
                properties.isInitializeSchema()
        );
    }

    @Bean("chatMemoryVectorStore")
    VectorStore chatMemoryVectorStore(
            @Qualifier("chatMemoryQdrantVectorStore") QdrantVectorStore vectorStore
    ) {
        return new ChatMemoryVectorStoreAdapter(vectorStore);
    }

    private QdrantVectorStore buildVectorStore(
            QdrantClient qdrantClient,
            EmbeddingModel embeddingModel,
            BatchingStrategy batchingStrategy,
            String collectionName,
            boolean initializeSchema
    ) {
        return QdrantVectorStore.builder(qdrantClient, embeddingModel)
                .collectionName(collectionName)
                .initializeSchema(initializeSchema)
                .batchingStrategy(batchingStrategy)
                .build();
    }
}
