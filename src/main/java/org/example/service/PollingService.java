package org.example.service;

import org.example.config.AppConfig.PollingProperties;
import org.example.dto.PollingStatusResponse;
import org.example.scheduler.PollingScheduler;
import org.example.sources.DataSource;
import org.example.storage.Storage;
import org.example.storage.WriteMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class PollingService {
    private static final Logger log = LoggerFactory.getLogger(PollingService.class);

    private final PollingScheduler scheduler;
    private final Map<String, DataSource> sources;
    private final Map<String, Storage> storages;
    private final PollingProperties properties;
    private final AtomicBoolean isRunning = new AtomicBoolean(false);

    // Сохраняем фактические параметры последнего/текущего запуска (для status/data)
    private volatile String currentFormat;
    private volatile String currentOutput;
    private volatile List<String> currentSources = new ArrayList<>();

    public PollingService(PollingScheduler scheduler,
                          @Qualifier("dataSources") Map<String, DataSource> sources,
                          @Qualifier("storages") Map<String, Storage> storages,
                          PollingProperties properties) {
        this.scheduler = scheduler;
        this.sources = sources;
        this.storages = storages;
        this.properties = properties;
        this.currentFormat = properties.format();
        this.currentOutput = properties.output();
        this.currentSources = new ArrayList<>(properties.sources().keySet());
    }

    public synchronized void startPolling(int n, int t, String format, String output, WriteMode mode, Map<String, List<Map<String, String>>> params) {
        if (isRunning.get()) {
            throw new IllegalStateException("Polling is already running");
        }
        if (format == null || format.isBlank()) {
            throw new IllegalArgumentException("Format must not be empty");
        }
        if (output == null || output.isBlank()) {
            throw new IllegalArgumentException("Output path must not be empty");
        }

        String normalizedFormat = format.toLowerCase();
        Storage storage = storages.get(normalizedFormat);
        if (storage == null) throw new IllegalArgumentException("Unknown format: " + format);

        Map<String, List<Map<String, String>>> safeParams = params != null ? params : Map.of();
        if (safeParams.isEmpty()) {
            throw new IllegalArgumentException("At least one source must be provided");
        }
        Path outputPath = Path.of(output);

        // Если режим CREATE, удаляем файл ОДИН РАЗ перед стартом
        if (mode == WriteMode.CREATE) {
            try {
                boolean deleted = Files.deleteIfExists(outputPath);
                if (deleted) log.info("Deleted existing file for CREATE mode: {}", output);
            } catch (IOException e) {
                throw new RuntimeException("Failed to delete existing file", e);
            }
        }

        // Потоки всегда работают в режиме APPEND, чтобы не перезаписывать друг друга
        scheduler.start(n, t, safeParams, sources, storage, outputPath);
        this.currentFormat = normalizedFormat;
        this.currentOutput = output;
        this.currentSources = new ArrayList<>(safeParams.keySet());
        isRunning.set(true);
    }

    public synchronized void stopPolling() {
        scheduler.stop();
        isRunning.set(false);
    }

    public PollingStatusResponse getStatus() {
        return new PollingStatusResponse(
                isRunning.get(),
                new ArrayList<>(currentSources),
                scheduler.getCurrentN(),
                scheduler.getCurrentT()
        );
    }

    public String getCurrentFormat() {
        return currentFormat;
    }

    public String getCurrentOutput() {
        return currentOutput;
    }
}
