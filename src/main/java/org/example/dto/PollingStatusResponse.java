package org.example.dto;

import java.util.List;

// DTO для ответа GET /polling/status.
// Содержит информацию о том, запущен ли опрос, какие источники активны,
// а также текущие параметры многопоточности (n и t).
public record PollingStatusResponse(
        boolean running,
        List<String> activeSources,
        int n,
        int t
) {}
