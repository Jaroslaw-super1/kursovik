package org.example.controller;

import org.example.config.AppConfig.PollingProperties;
import org.example.dto.PollingRequest;
import org.example.dto.PollingStatusResponse;
import org.example.service.PollingService;
import org.example.storage.WriteMode;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/polling")
public class PollingController {
    private final PollingService service;
    private final PollingProperties properties;

    public PollingController(PollingService service, PollingProperties properties) {
        this.service = service;
        this.properties = properties;
    }

    @PostMapping("/start")
    public void start(@RequestBody(required = false) PollingRequest request) {
        // Если тело запроса не передано (curl -X POST без -d), создаем пустой объект
        if (request == null) {
            request = new PollingRequest(null, null, null, null, null, null);
        }

        // Подставляем значения по умолчанию из application.yml, если поля не переданы
        int n = request.n() != null ? request.n() : properties.n();
        int t = request.t() != null ? request.t() : properties.t();
        String format = request.format() != null ? request.format() : properties.format();
        String output = request.output() != null ? request.output() : properties.output();

        String modeStr = request.mode() != null ? request.mode().toUpperCase() : "CREATE"; // По умолчанию CREATE
        WriteMode mode;
        try {
            mode = WriteMode.valueOf(modeStr);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown mode: " + request.mode());
        }

        Map<String, List<Map<String, String>>> sources = request.sources() != null
                ? request.sources()
                : properties.sources();

        // Передаем mode в сервис
        service.startPolling(n, t, format, output, mode, sources);
    }

    @PostMapping("/stop")
    public void stop() {
        service.stopPolling();
    }

    @GetMapping("/status")
    public PollingStatusResponse status() {
        return service.getStatus();
    }
}
