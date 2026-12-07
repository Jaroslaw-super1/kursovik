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
import java.util.Set;

// Источник данных MOEX ISS: запрашивает текущие торги по заданному тикеру.
@Component
public record MoexCurrencySource(HttpClientWrapper http, ObjectMapper mapper) implements DataSource {

    private static final Logger log = LoggerFactory.getLogger(MoexCurrencySource.class);

    private static final String BASE = "https://iss.moex.com/iss/engines/currency/markets/selt/securities/";
    private static final Set<String> FIELDS = Set.of(
            "SECID", "LAST", "OPEN", "BID", "OFFER",
            "BIDDEPTHT", "OFFERDEPTHT", "VOLTODAY", "VALTODAY",
            "NUMTRADES", "UPDATETIME"
    );

    @Override
    public String getName() {
        return "moex";
    }

    @Override
    public List<AggregatedRecord> fetch(Map<String, String> params) {
        // 1. Достаем тикер из переданных параметров (по умолчанию доллар)
        String ticker = params.getOrDefault("ticker", "USD000UTSTOM");

        // 2. Возвращаем список из одной записи для этого тикера
        return List.of(fetchOne(ticker));
    }

    private AggregatedRecord fetchOne(String ticker) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (String f : FIELDS) fields.put(f, null);
        fields.put("ticker", ticker);
        fields.put("change", null);

        try {
            String url = BASE + ticker + ".json?iss.meta=off";
            String body = http().get(url);

            JsonNode root = mapper().readTree(body);
            mergeBlock(root.path("securities"), fields);
            mergeBlock(root.path("marketdata"), fields);

            Object last = fields.get("LAST");
            Object open = fields.get("OPEN");
            if (last instanceof Number && open instanceof Number) {
                double change = ((Number) last).doubleValue() - ((Number) open).doubleValue();
                fields.put("change", change);
            }
        } catch (IOException e) {
            log.error("Network or JSON parsing error while fetching MOEX ticker {}", ticker, e);
        } catch (RuntimeException e) {
            log.error("Unexpected data format from MOEX ticker {}", ticker, e);
        }

        return new AggregatedRecord(getName(), ZonedDateTime.now(ZoneId.of("Europe/Moscow")), fields);
    }

    private void mergeBlock(JsonNode block, Map<String, Object> fields) {
        JsonNode columns = block.path("columns");
        JsonNode data = block.path("data");
        if (!columns.isArray() || !data.isArray() || data.isEmpty()) return;

        JsonNode row = data.get(0);

        for (int i = 0; i < columns.size() && i < row.size(); i++) {
            String col = columns.get(i).asText();
            if (!FIELDS.contains(col)) continue;

            JsonNode val = row.get(i);
            if (!val.isNull() && !val.isMissingNode()) {
                if (val.isNumber()) {
                    fields.put(col, val.numberValue());
                } else {
                    fields.put(col, val.asText());
                }
            }
        }
    }
}
