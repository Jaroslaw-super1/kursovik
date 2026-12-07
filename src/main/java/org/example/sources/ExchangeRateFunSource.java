package org.example.sources;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.model.AggregatedRecord;
import org.example.http.HttpClientWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

// Источник курсов валют: запрашивает exchangerate.fun.
// Параметр base учитывается (например RUB/EUR), что делает наборы параметров реально разными.
@Component
public record ExchangeRateFunSource(HttpClientWrapper http, ObjectMapper mapper) implements DataSource {

    private static final Logger log = LoggerFactory.getLogger(ExchangeRateFunSource.class);
    private static final String BASE_URL = "https://api.exchangerate.fun/latest?base=";

    @Override
    public String getName() {
        return "exchangerate";
    }

    @Override
    public List<AggregatedRecord> fetch(Map<String, String> params) {
        String base = params.getOrDefault("base", "RUB").toUpperCase(Locale.ROOT);
        String url = BASE_URL + base;

        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("base", base);
        fields.put("timestamp", null);

        try {
            String body = http().get(url);
            JsonNode root = mapper().readTree(body);

            if (root.has("timestamp")) {
                fields.put("timestamp", root.get("timestamp").asLong());
            }

            JsonNode rates = root.path("rates");
            if (rates.isObject()) {
                if ("RUB".equals(base)) {
                    // Для RUB удобно показать привычные курсы и цену золота за грамм
                    fields.put("usdRub", invert(rates, "USD"));
                    fields.put("cnyRub", invert(rates, "CNY"));
                    if (rates.has("XAU") && rates.get("XAU").asDouble() > 0) {
                        fields.put("xauRubPerGram",
                                BigDecimal.valueOf(1.0 / rates.get("XAU").asDouble() / 31.1034768)
                                        .setScale(2, RoundingMode.HALF_UP));
                    }
                } else {
                    // Для других баз сохраняем несколько ключевых курсов как есть
                    putRate(fields, rates, "USD");
                    putRate(fields, rates, "RUB");
                    putRate(fields, rates, "CNY");
                    putRate(fields, rates, "XAU");
                }
            }
        } catch (IOException e) {
            log.error("Network or JSON parsing error while fetching exchangerate.fun (base={})", base, e);
        } catch (RuntimeException e) {
            log.error("Unexpected data format from exchangerate.fun (base={})", base, e);
        }

        return List.of(new AggregatedRecord(getName(), ZonedDateTime.now(ZoneId.of("Europe/Moscow")), fields));
    }

    private void putRate(Map<String, Object> fields, JsonNode rates, String code) {
        if (rates.has(code) && rates.get(code).isNumber()) {
            fields.put(code.toLowerCase(Locale.ROOT) + "Rate", rates.get(code).numberValue());
        } else {
            fields.put(code.toLowerCase(Locale.ROOT) + "Rate", null);
        }
    }

    /**
     * "сколько единиц валюты за 1 ₽" -> "сколько рублей за 1 единицу валюты"
     */
    private Object invert(JsonNode rates, String code) {
        if (!rates.has(code)) return null;
        double v = rates.get(code).asDouble();
        if (v <= 0) return null;
        return BigDecimal.valueOf(1.0 / v).setScale(4, RoundingMode.HALF_UP);
    }
}
