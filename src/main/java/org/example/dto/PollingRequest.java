package org.example.dto;

import java.util.List;
import java.util.Map;

// DTO для тела запроса POST /polling/start.
// Все поля необязательны (nullable), чтобы при отсутствии значения
// использовать дефолтные настройки из application.yml.
// Если поле sources передано, оно полностью заменяет параметры из конфига.
public record PollingRequest(
        Integer n,
        Integer t,
        String format,
        String output,
        String mode,
        Map<String, List<Map<String, String>>> sources
) {}
