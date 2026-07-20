package com.programacion.taller3.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class TransformerProcessor {

    private static final Logger LOGGER = LoggerFactory.getLogger(TransformerProcessor.class);
    private static final int CHUNK_SIZE = 800;

    public List<Document> process(List<Document> documents) {
        var splitter = TokenTextSplitter.builder()
                .withChunkSize(CHUNK_SIZE)
                .build();
        var chunks = splitter.split(documents);
        LOGGER.info("Documento dividido en {} fragmentos", chunks.size());
        return chunks;
    }
}
