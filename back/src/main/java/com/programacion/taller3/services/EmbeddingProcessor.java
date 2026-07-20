package com.programacion.taller3.services;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EmbeddingProcessor {

    private final VectorStore vectorStore;
    private final EmbeddingModel embeddingModel;

    public EmbeddingProcessor(
            @Qualifier("documentVectorStore") VectorStore vectorStore,
            EmbeddingModel embeddingModel
    ) {
        this.vectorStore = vectorStore;
        this.embeddingModel = embeddingModel;
    }

    public void procesar(List<Document> docs) {
        System.out.println("EmbeddingProcessor + procesamiento de docs: " + docs.size());

        System.out.println("EmbeddingModel: " + embeddingModel);
        System.out.println("VectorStore: " + vectorStore);

        // agregamos
        vectorStore.add(docs);
    }

}
