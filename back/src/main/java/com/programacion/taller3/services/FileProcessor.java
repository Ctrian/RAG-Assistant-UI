package com.programacion.taller3.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Component;

import java.io.File;
import java.util.List;

@Component
public class FileProcessor {

    private static final Logger LOGGER = LoggerFactory.getLogger(FileProcessor.class);

    public List<Document> process(File file) {
        var documents = new TikaDocumentReader(new FileSystemResource(file)).get();
        LOGGER.info("Documento leído: {} ({} secciones)", file.getName(), documents.size());
        return documents;
    }
}
