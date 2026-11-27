package org.example.scheduler;

import org.example.core.AggregatedRecord;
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

public record PollingTask(DataSource source, Map<String, String> params, Storage storage, Path outputPath,
                          long intervalSeconds, ScheduledExecutorService executor) implements Runnable {
    private static final Logger log = LoggerFactory.getLogger("PollingLogger");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    @Override
    public void run() {
        String time = LocalTime.now().format(TIME_FORMAT);
        // Формат: 10:00:03.120 [START] weather city=Berlin
        log.info("{} [START] {} {}", time, source.getName(), params);

        try {
            List<AggregatedRecord> records = source.fetch(params);
            storage.save(records, outputPath, WriteMode.APPEND);

            time = LocalTime.now().format(TIME_FORMAT);
            log.info("{} [END] {} {} OK", time, source.getName(), params);
        } catch (Exception e) {
            time = LocalTime.now().format(TIME_FORMAT);
            log.error("{} [END] {} {} ERROR: {}", time, source.getName(), params, e.getMessage());
        } finally {
            // Перепланируем задачу через t секунд ПОСЛЕ завершения
            if (!executor.isShutdown()) {
                executor.schedule(this, intervalSeconds, TimeUnit.SECONDS);
            }
        }
    }
}
