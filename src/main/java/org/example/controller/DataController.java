package org.example.controller;

import org.example.config.AppConfig.PollingProperties;
import org.example.core.AggregatedRecord;
import org.example.storage.Storage;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

// Контроллер для получения сохраненных данных.
// Отвечает на GET /data и опционально фильтрует по источнику (?source=moex).
@RestController
@RequestMapping("/data")
public class DataController {

    private final Map<String, Storage> storages;
    private final PollingProperties properties;

    public DataController(Map<String, Storage> storages, PollingProperties properties) {
        this.storages = storages;
        this.properties = properties;
    }

    // GET /data
    // GET /data?source=moex
    @GetMapping
    public List<AggregatedRecord> getData(@RequestParam(required = false) String source) {
        // 1. Определяем формат из настроек (json или csv)
        String format = properties.format();

        // 2. Достаем нужное хранилище
        Storage storage = storages.get(format);
        if (storage == null) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Unknown storage format: " + format);
        }

        try {
            // 3. Читаем данные из файла, путь к которому указан в application.yml (polling.output)
            List<AggregatedRecord> records = storage.load(Path.of(properties.output()));

            // 4. Если передан параметр ?source=..., фильтруем записи по источнику
            if (source != null && !source.isBlank()) {
                records = records.stream()
                        .filter(r -> source.equalsIgnoreCase(r.source()))
                        .toList();
            }

            // 5. Spring автоматически конвертирует List в JSON и вернет клиенту с кодом 200
            return records;

        } catch (IOException e) {
            // 6. Если файл не найден или произошла ошибка чтения — возвращаем 500
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to read data file", e);
        }
    }
}
