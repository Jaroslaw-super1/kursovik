package org.example.scheduler;

import org.example.sources.DataSource;
import org.example.storage.Storage;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class PollingScheduler {
    private final ScheduledThreadPoolExecutor executor;
    private final AtomicBoolean running = new AtomicBoolean(false);

    // Внедряем пул потоков, созданный Spring (Бин)
    public PollingScheduler(ScheduledThreadPoolExecutor executor) {
        this.executor = executor;
    }

    public void start(int n, int t, Map<String, List<Map<String, String>>> sourceParams,
                      Map<String, DataSource> availableSources, Storage storage, Path outputPath) {

        // Если в запросе передали новое n — меняем размер пула
        if (executor.getCorePoolSize() != n) {
            executor.setCorePoolSize(n);
        }

        executor.getQueue().clear(); // Очищаем старые задачи
        running.set(true);           // Включаем флаг

        if (sourceParams == null || sourceParams.isEmpty()) return;

        for (Map.Entry<String, List<Map<String, String>>> entry : sourceParams.entrySet()) {
            String sourceName = entry.getKey();
            DataSource source = availableSources.get(sourceName);
            if (source == null) continue;

            for (Map<String, String> params : entry.getValue()) {
                // Передаем mode в конструктор задачи
                PollingTask task = new PollingTask(source, params, storage, outputPath, t, executor, running);
                executor.execute(task);
            }
        }
    }

    public void stop() {
        running.set(false);            // Говорим задачам больше не перепланироваться
        executor.getQueue().clear();   // Очищаем очередь
    }
}
