package com.mayank.plugins;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.healthwizz.modules.fhir.export.spi.ExporterContext;
import com.healthwizz.modules.fhir.export.spi.ExporterPlugin;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class MyExporter implements ExporterPlugin {

    @Override
    public String getName() {
        return "MY_EXPORTER"; // register with this exact name
    }

    @Override
    public void exportOne(JsonNode payload, ExporterContext ctx) throws Exception {
        // Minimal example: just print; real plugins call external systems
        String tenant = ctx.getTenantId() == null ? "unknown" : ctx.getTenantId();
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");
        String fileName = String.format("export_%s_%s.json", tenant, fmt.format(LocalDateTime.now()));

        Path outDir = Paths.get(System.getProperty("java.io.tmpdir"), "my-exporter");
        Files.createDirectories(outDir);
        Path outFile = outDir.resolve(fileName);

        byte[] data = payload.toPrettyString().getBytes(StandardCharsets.UTF_8);
        Files.write(outFile, data, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

        System.out.println("[MY_EXPORTER] Saved JSON to " + outFile.toAbsolutePath());
    }



    @Override
    public void exportBatch(ArrayNode payload, ExporterContext ctx) throws Exception {
        if (payload == null || payload.size() == 0) {
            System.out.println("[MY_EXPORTER] batch is empty");
            return;
        }
        System.out.println("[MY_EXPORTER] batch size=" + payload.size());
        for (JsonNode node : payload) {
            exportOne(node, ctx);
        }
    }
}
