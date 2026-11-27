package org.example.service;

import org.example.config.AppConfig.PollingProperties;
import org.example.dto.PollingStatusResponse;
import org.example.scheduler.PollingScheduler;
import org.example.sources.DataSource;
import org.example.storage.Storage;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class PollingService {
    private final PollingScheduler scheduler;
    private final Map<String, DataSource> sources;
    private final Map<String, Storage> storages;
    private final PollingProperties properties;
    private final AtomicBoolean isRunning = new AtomicBoolean(false);

    public PollingService(PollingScheduler scheduler, Map<String, DataSource> sources,
                          Map<String, Storage> storages, PollingProperties properties) {
        this.scheduler = scheduler;
        this.sources = sources;
        this.storages = storages;
        this.properties = properties;
    }

    public synchronized void startPolling(int n, int t, String format, String output, Map<String, List<Map<String, String>>> params) {
        if (isRunning.get()) {
            throw new IllegalStateException("Polling is already running"); // Вызовет 409
        }

        Storage storage = storages.get(format);
        if (storage == null) throw new IllegalArgumentException("Unknown format: " + format);

        // Если параметры не переданы, используем пустую Map, чтобы избежать NPE
        Map<String, List<Map<String, String>>> safeParams = params != null ? params : Map.of();

        scheduler.start(n, t, safeParams, sources, storage, Path.of(output));
        isRunning.set(true);
    }

    public synchronized void stopPolling() {
        scheduler.stop();
        isRunning.set(false);
    }

    public PollingStatusResponse getStatus() {
        List<String> active = new ArrayList<>(properties.sources().keySet());
        return new PollingStatusResponse(isRunning.get(), active, properties.n(), properties.t());
    }
}
