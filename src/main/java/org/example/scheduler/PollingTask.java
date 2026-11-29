package org.example.scheduler;

import org.example.model.AggregatedRecord;
import org.example.sources.DataSource;
import org.example.storage.Storage;
import org.example.storage.WriteMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public record PollingTask(DataSource source, Map<String, String> params, Storage storage, Path outputPath,
                          long intervalSeconds, ScheduledExecutorService executor, AtomicBoolean running) implements Runnable {
    private static final Logger log = LoggerFactory.getLogger("PollingLogger");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    @Override
    public void run() {
        // Если опрос остановлен, не начинаем выполнение
        if (!running.get()) return;

        String time = LocalTime.now().format(TIME_FORMAT);
        log.info("{} [START] {} {}", time, source.getName(), params);

        try {
            List<AggregatedRecord> records = source.fetch(params);
            // Всегда используем APPEND, так как режим CREATE обработан в PollingService
            storage.save(records, outputPath, WriteMode.APPEND);

            time = LocalTime.now().format(TIME_FORMAT);
            log.info("{} [END] {} {} OK", time, source.getName(), params);
        } catch (Exception e) {
            time = LocalTime.now().format(TIME_FORMAT);
            log.error("{} [END] {} {} ERROR: {}", time, source.getName(), params, e.getMessage());
        } finally {
            // Перепланируем задачу ТОЛЬКО если опрос всё ещё запущен
            if (running.get() && !executor.isShutdown()) {
                executor.schedule(this, intervalSeconds, TimeUnit.SECONDS);
            }
        }
    }
}
