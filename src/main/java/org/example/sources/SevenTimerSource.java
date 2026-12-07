package org.example.sources;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.model.AggregatedRecord;
import org.example.http.HttpClientWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Источник погоды: запрашивает 7Timer! по координатам города и берёт первый
// элемент dataseries (прогноз на +N часов от init) — температуру, ветер, облачность.
// Использован record для автоматического создания конструктора и полей.
@Component
public record SevenTimerSource(HttpClientWrapper http, ObjectMapper mapper) implements DataSource {

    private static final Logger log = LoggerFactory.getLogger(SevenTimerSource.class);

    @Override
    public String getName() {
        return "weather";
    }

    @Override
    public List<AggregatedRecord> fetch(Map<String, String> params) {
        // 1. Достаем город из переданных параметров (по умолчанию Санкт-Петербург)
        String city = params.getOrDefault("city", "Saint Petersburg");

        // 2. Определяем координаты в зависимости от города (для выполнения требования "2 набора параметров")
        double lat = 59.9343;
        double lon = 30.3351;
        if ("Moscow".equalsIgnoreCase(city)) {
            lat = 55.7558;
            lon = 37.6173;
        }

        // 3. Формируем URL с нужными координатами
        String url = String.format("https://www.7timer.info/bin/api.pl?lon=%s&lat=%s&product=civil&output=json", lon, lat);

        // 4. Создаем Map для хранения извлеченных полей
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("city", city); // Записываем город, для которого делали запрос
        fields.put("init", null);
        fields.put("timepoint", null);
        fields.put("temperature", null);
        fields.put("windSpeed", null);
        fields.put("windDirection", null);
        fields.put("cloudCover", null);
        fields.put("precipitation", null);

        try {
            // 5. Выполняем HTTP-запрос с помощью обертки http()
            log.info("Calling 7Timer for city {}: {}", city, url);
            String body = http().get(url);
            log.info("Got {} bytes from 7Timer", body.length());

            // 6. Парсим ответ от API в JSON-дерево с помощью mapper()
            JsonNode root = mapper().readTree(body);

            // 7. Извлекаем время инициализации прогноза (если оно есть)
            if (root.hasNonNull("init")) {
                fields.put("init", root.get("init").asText());
            }

            // 8. Достаем массив с прогнозами
            JsonNode dataSeries = root.path("dataseries");

            // 9. Если массив не пустой, берем первый элемент (ближайший прогноз)
            if (dataSeries.isArray() && !dataSeries.isEmpty()) {
                JsonNode first = dataSeries.get(0);

                // 10. Извлекаем конкретные значения (температуру, ветер и т.д.)
                putNum(fields, "timepoint",     first.path("timepoint"));
                putNum(fields, "temperature",   first.path("temp2m"));
                putNum(fields, "windSpeed",     first.path("wind10m").path("speed"));
                putText(fields, "windDirection", first.path("wind10m").path("direction"));
                putNum(fields, "cloudCover",    first.path("cloudcover"));
                putText(fields, "precipitation", first.path("prec_type"));
            }
        } catch (IOException e) {
            // 11. Ловим только сетевые ошибки и ошибки парсинга JSON
            log.error("Network or JSON parsing error while fetching weather for {}", city, e);
        } catch (RuntimeException e) {
            // 12. Ловим ошибки логики (например, если формат данных резко изменился)
            log.error("Unexpected data format from 7Timer for {}", city, e);
        }

        // 13. Возвращаем готовую запись (используем getName() и текущее время)
        return List.of(new AggregatedRecord(getName(), ZonedDateTime.now(ZoneId.of("Europe/Moscow")), fields));
    }

    // Вспомогательный метод для безопасного парсинга чисел
    private void putNum(Map<String, Object> f, String k, JsonNode n) {
        if (n.isNumber()) {
            f.put(k, n.numberValue());
        } else if (n.isTextual() && !n.asText().isBlank()) {
            try { f.put(k, Double.parseDouble(n.asText())); }
            catch (NumberFormatException ignored) {}
        }
    }

    // Вспомогательный метод для безопасного парсинга строк
    private void putText(Map<String, Object> f, String k, JsonNode n) {
        if (n.isTextual()) f.put(k, n.asText());
    }
}
