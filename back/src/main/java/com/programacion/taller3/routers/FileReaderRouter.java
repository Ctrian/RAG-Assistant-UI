package com.programacion.taller3.routers;

import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.LoggingLevel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

@Component
public class FileReaderRouter extends RouteBuilder {

    static final String ROUTE_ID = "rag-file-processing";

    private final String inbound;
    private final String processed;

    public FileReaderRouter(
            @Value("${app.files.inbound}") String inbound,
            @Value("${app.files.processed}") String processed
    ) {
        this.inbound = inbound;
        this.processed = processed;
    }

    @Override
    public void configure() {
        onException(Exception.class)
                .maximumRedeliveries(0)
                .handled(false)
                .log(LoggingLevel.ERROR,
                        "Error procesando ${header.CamelFileName}: ${exception.message}");

        from(buildSourceUri(inbound, processed))
                .routeId(ROUTE_ID)
                .log("Procesando archivo: ${header.CamelFileName}")
                .bean("fileProcessor", "process")
                .bean("transformerProcessor", "process")
                .bean("embeddingProcessor", "process")
                .log("Archivo procesado correctamente: ${header.CamelFileName}");
    }

    static String buildSourceUri(String inbound, String processed) {
        var inputDirectory = normalize(inbound);
        var processedDirectory = normalize(processed);
        return "file:%s?antInclude=*.pdf&recursive=false&delay=1000&move=%s"
                .formatted(inputDirectory, processedDirectory);
    }

    private static String normalize(String directory) {
        return Path.of(directory).toAbsolutePath().normalize().toString().replace('\\', '/');
    }
}
