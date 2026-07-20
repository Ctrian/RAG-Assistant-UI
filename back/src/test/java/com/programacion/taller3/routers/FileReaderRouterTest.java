package com.programacion.taller3.routers;

import com.programacion.taller3.services.EmbeddingProcessor;
import com.programacion.taller3.services.FileProcessor;
import com.programacion.taller3.services.TransformerProcessor;
import org.apache.camel.impl.DefaultCamelContext;
import org.apache.camel.support.SimpleRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class FileReaderRouterTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void buildsAWindowsUriWithSpacesAndExplicitFileRules() {
        var uri = FileReaderRouter.buildSourceUri(
                "C:\\Users\\andre\\RAG asistant UI\\back\\ingesta",
                "C:\\Users\\andre\\RAG asistant UI\\back\\procesados"
        );

        assertThat(uri).isEqualTo(
                "file:C:/Users/andre/RAG asistant UI/back/ingesta"
                        + "?antInclude=*.pdf&recursive=false&delay=1000"
                        + "&move=C:/Users/andre/RAG asistant UI/back/procesados"
        );
    }

    @Test
    void processesOnlyRootPdfInOrderAndMovesItAfterSuccess() throws Exception {
        var inbound = Files.createDirectory(temporaryDirectory.resolve("input folder"));
        var processed = temporaryDirectory.resolve("processed folder");
        var nested = Files.createDirectory(inbound.resolve("nested"));
        Files.writeString(inbound.resolve("ignored.txt"), "ignored");
        Files.writeString(nested.resolve("nested.pdf"), "ignored");

        var fileProcessor = mock(FileProcessor.class);
        var transformerProcessor = mock(TransformerProcessor.class);
        var embeddingProcessor = mock(EmbeddingProcessor.class);
        var sourceDocuments = List.of(new Document("source"));
        var chunks = List.of(new Document("chunk"));
        when(fileProcessor.process(any(File.class))).thenReturn(sourceDocuments);
        when(transformerProcessor.process(sourceDocuments)).thenReturn(chunks);

        var context = contextWith(inbound, processed, fileProcessor, transformerProcessor, embeddingProcessor);
        try {
            context.start();
            Files.writeString(inbound.resolve("root.pdf"), "test");

            await().atMost(Duration.ofSeconds(8))
                    .untilAsserted(() -> assertThat(processed.resolve("root.pdf")).exists());

            var ordered = inOrder(fileProcessor, transformerProcessor, embeddingProcessor);
            ordered.verify(fileProcessor).process(any(File.class));
            ordered.verify(transformerProcessor).process(sourceDocuments);
            ordered.verify(embeddingProcessor).process(chunks);
            assertThat(inbound.resolve("root.pdf")).doesNotExist();
            assertThat(inbound.resolve("ignored.txt")).exists();
            assertThat(nested.resolve("nested.pdf")).exists();
        } finally {
            context.stop();
        }
    }

    @Test
    void leavesPdfInInboundDirectoryWhenProcessingFails() throws Exception {
        var inbound = Files.createDirectory(temporaryDirectory.resolve("input"));
        var processed = temporaryDirectory.resolve("processed");
        var fileProcessor = mock(FileProcessor.class);
        var transformerProcessor = mock(TransformerProcessor.class);
        var embeddingProcessor = mock(EmbeddingProcessor.class);
        when(fileProcessor.process(any(File.class))).thenThrow(new IllegalStateException("processing failed"));

        var context = contextWith(inbound, processed, fileProcessor, transformerProcessor, embeddingProcessor);
        var pdf = inbound.resolve("failure.pdf");
        try {
            context.start();
            Files.writeString(pdf, "test");
            verify(fileProcessor, timeout(8000).atLeastOnce()).process(any(File.class));
        } finally {
            context.stop();
        }

        assertThat(pdf).exists();
        assertThat(processed.resolve("failure.pdf")).doesNotExist();
    }

    private DefaultCamelContext contextWith(
            Path inbound,
            Path processed,
            FileProcessor fileProcessor,
            TransformerProcessor transformerProcessor,
            EmbeddingProcessor embeddingProcessor
    ) throws Exception {
        var registry = new SimpleRegistry();
        registry.bind("fileProcessor", fileProcessor);
        registry.bind("transformerProcessor", transformerProcessor);
        registry.bind("embeddingProcessor", embeddingProcessor);

        var context = new DefaultCamelContext(registry);
        context.addRoutes(new FileReaderRouter(inbound.toString(), processed.toString()));
        return context;
    }
}
