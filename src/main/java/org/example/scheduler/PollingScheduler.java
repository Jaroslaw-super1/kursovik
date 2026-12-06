package org.example.scheduler;

import org.example.config.AppConfig.PollingProperties;
import org.example.sources.DataSource;
import org.example.storage.Storage;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class PollingScheduler {
    private final ScheduledThreadPoolExecutor executor;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile int currentN;
    private volatile int currentT;

    // Внедряем пул потоков, созданный Spring (Бин)
    public PollingScheduler(ScheduledThreadPoolExecutor executor, PollingProperties properties) {
        this.executor = executor;
        this.currentN = properties.n();
        this.currentT = properties.t();
    }

    public synchronized void start(int n, int t, Map<String, List<Map<String, String>>> sourceParams,
                      Map<String, DataSource> availableSources, Storage storage, Path outputPath) {

        if (n <= 0) throw new IllegalArgumentException("n must be > 0");
        if (t < 0) throw new IllegalArgumentException("t must be >= 0");

        // Если в запросе передали новое n — меняем размер пула
        if (executor.getCorePoolSize() != n) {
            executor.setCorePoolSize(n);
            executor.setMaximumPoolSize(n);
        }
        this.currentN = n;
        this.currentT = t;

        executor.getQueue().clear(); // Очищаем старые задачи
        running.set(true);           // Включаем флаг

        if (sourceParams == null || sourceParams.isEmpty()) return;

        for (Map.Entry<String, List<Map<String, String>>> entry : sourceParams.entrySet()) {
            String sourceName = entry.getKey();
            DataSource source = availableSources.get(sourceName);
            if (source == null) {
                throw new IllegalArgumentException("Unknown source: " + sourceName);
            }

            List<Map<String, String>> paramSets = entry.getValue();
            if (paramSets == null || paramSets.isEmpty()) {
                throw new IllegalArgumentException("Source '" + sourceName + "' must have at least one parameter set");
            }

            for (Map<String, String> params : paramSets) {
                PollingTask task = new PollingTask(source, params, storage, outputPath, t, executor, running);
                executor.execute(task);
            }
        }
    }

    public synchronized void stop() {
        running.set(false);            // Говорим задачам больше не перепланироваться
        executor.getQueue().clear();   // Очищаем очередь
        executor.purge();
    }

    public boolean isRunning() {
        return running.get();
    }

    public int getCurrentN() {
        return currentN;
    }

    public int getCurrentT() {
        return currentT;
    }

    public int getActiveCount() {
        return executor.getActiveCount();
    }

    public int getQueueSize() {
        return executor.getQueue().size();
    }
}
