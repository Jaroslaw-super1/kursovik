package org.example.controller;

import org.example.config.AppConfig.PollingProperties;
import org.example.model.AggregatedRecord;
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
    private final PollingProperties properties;

    // @Qualifier("storages") — указывает Spring, какую именно Map внедрить,
    // чтобы он не перепутал её с Map источников (dataSources).
    public DataController(@Qualifier("storages") Map<String, Storage> storages, PollingProperties properties) {
        this.storages = storages;
        this.properties = properties;
    }

    // @GetMapping — обрабатывает GET-запрос.
    // @RequestParam(required = false) — берет ?source=... из URL. Если его нет — null.
    @GetMapping
    public List<AggregatedRecord> getData(@RequestParam(required = false) String source) {
        // 1. Берем формат (json/csv) из application.yml
        String format = properties.format();

        // 2. Достаем нужное хранилище из Map (JsonStorage или CsvStorage)
        Storage storage = storages.get(format);
        if (storage == null) {
            // Если формат в конфиге неверный — сразу 500 ошибка
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unknown storage format: " + format);
        }

        try {
            // 3. Читаем файл (путь берется из polling.output в application.yml)
            List<AggregatedRecord> records = storage.load(Path.of(properties.output()));

            // 4. Фильтрация (если передан ?source=moex)
            if (source != null && !source.isBlank()) {
                records = records.stream()
                        .filter(r -> source.equalsIgnoreCase(r.source()))
                        .toList();
            }

            // 5. Spring сам превратит List в JSON и отправит клиенту с кодом 200 OK
            return records;

        } catch (IOException e) {
            // 6. Если файл битый или нет прав на чтение — отдаем 500
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read data file", e);
        }
    }
}
