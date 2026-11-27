package org.example.scheduler;

import org.example.sources.DataSource;
import org.example.storage.Storage;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Component
public class PollingScheduler {
    private ScheduledExecutorService executor;
    private final List<PollingTask> tasks = new ArrayList<>();

    public void start(int n, int t, Map<String, List<Map<String, String>>> sourceParams,
                      Map<String, DataSource> availableSources, Storage storage, Path outputPath) {

        executor = Executors.newScheduledThreadPool(n);
        tasks.clear();

        // Защита от null или пустой мапы
        if (sourceParams == null || sourceParams.isEmpty()) {
            return;
        }

        for (Map.Entry<String, List<Map<String, String>>> entry : sourceParams.entrySet()) {
            String sourceName = entry.getKey();
            DataSource source = availableSources.get(sourceName);
            if (source == null) continue;

            for (Map<String, String> params : entry.getValue()) {
                PollingTask task = new PollingTask(source, params, storage, outputPath, t, executor);
                tasks.add(task);
                executor.execute(task); // Первый запуск сразу
            }
        }
    }

    public void stop() {
        if (executor != null && !executor.isShutdown()) {
            executor.shutdown();
            try {
                if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                    executor.shutdownNow();
                }
            } catch (InterruptedException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }
}
