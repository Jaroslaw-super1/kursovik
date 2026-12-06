package org.example.controller;

import org.example.model.AggregatedRecord;
import org.example.service.PollingService;
import org.example.storage.Storage;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

// @RestController — возвращает данные сразу в JSON (не ищет HTML-страницы).
// @RequestMapping("/data") — все методы класса доступны по адресу /data.
@RestController
@RequestMapping("/data")
public class DataController {

    private final Map<String, Storage> storages;
    private final PollingService pollingService;

    // @Qualifier("storages") — указывает Spring, какую именно Map внедрить,
    // чтобы он не перепутал её с Map источников (dataSources).
    public DataController(@Qualifier("storages") Map<String, Storage> storages, PollingService pollingService) {
        this.storages = storages;
        this.pollingService = pollingService;
    }

    // @GetMapping — обрабатывает GET-запрос.
    // @RequestParam(required = false) — берет ?source=... из URL. Если его нет — null.
    @GetMapping
    public List<AggregatedRecord> getData(@RequestParam(required = false) String source) {
        // Берем фактические параметры последнего/текущего запуска (а не только дефолты из yml)
        String format = pollingService.getCurrentFormat();
        String output = pollingService.getCurrentOutput();

        Storage storage = storages.get(format);
        if (storage == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unknown storage format: " + format);
        }

        try {
            List<AggregatedRecord> records = storage.load(Path.of(output));

            // Фильтрация (если передан ?source=moex)
            if (source != null && !source.isBlank()) {
                records = records.stream()
                        .filter(r -> source.equalsIgnoreCase(r.source()))
                        .toList();
            }

            return records;
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read data file: " + output, e);
        }
    }
}
