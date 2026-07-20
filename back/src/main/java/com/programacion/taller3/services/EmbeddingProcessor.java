package com.programacion.taller3.services;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class EmbeddingProcessor {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmbeddingProcessor.class);

    private final VectorStore vectorStore;

    public EmbeddingProcessor(
            @Qualifier("documentVectorStore") VectorStore vectorStore
    ) {
        this.vectorStore = vectorStore;
    }

    public void process(List<Document> documents) {
        vectorStore.add(documents);
        LOGGER.info("{} fragmentos almacenados en la colección documental", documents.size());
    }
}
