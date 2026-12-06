package org.example.scheduler;

import org.example.model.AggregatedRecord;
import org.example.sources.DataSource;
import org.example.storage.Storage;
import org.example.storage.WriteMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public record PollingTask(DataSource source, Map<String, String> params, Storage storage, Path outputPath,
                          long intervalSeconds, ScheduledExecutorService executor, AtomicBoolean running) implements Runnable {
    private static final Logger log = LoggerFactory.getLogger("PollingLogger");

    @Override
    public void run() {
        // Если опрос остановлен, не начинаем выполнение
        if (!running.get()) return;

        log.info("[START] {} {}", source.getName(), params);

        try {
            List<AggregatedRecord> records = source.fetch(params);
            // Всегда используем APPEND, так как режим CREATE обработан в PollingService
            storage.save(records, outputPath, WriteMode.APPEND);

            log.info("[END] {} {} OK", source.getName(), params);
        } catch (Exception e) {
            log.error("[END] {} {} ERROR: {}", source.getName(), params, e.getMessage());
        } finally {
            // Перепланируем задачу ТОЛЬКО если опрос всё ещё запущен
            if (running.get() && !executor.isShutdown()) {
                executor.schedule(this, intervalSeconds, TimeUnit.SECONDS);
            }
        }
    }
}
