package org.example.sources;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.http.HttpClientWrapper;
import org.example.model.AggregatedRecord;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class MoexCurrencySourceTest {

    private final HttpClientWrapper http = mock(HttpClientWrapper.class);
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private final MoexCurrencySource source = new MoexCurrencySource(http, mapper);

    @Test
    void getNameReturnsMoex() {
        assertThat(source.getName()).isEqualTo("moex");
    }

    @Test
    void fetchParsesResponseAndCalculatesChange() throws Exception {
        String json = """
                {
                  "securities": {
                    "columns": ["SECID", "BOARDID"],
                    "data": [["USD000UTSTOM", "CETS"]]
                  },
                  "marketdata": {
                    "columns": ["SECID", "LAST", "OPEN", "BID", "OFFER", "VOLTODAY", "VALTODAY", "NUMTRADES", "UPDATETIME"],
                    "data": [["USD000UTSTOM", 90.5, 90.0, 90.4, 90.6, 1000, 90500, 10, "12:34:56"]]
                  }
                }
                """;
        when(http.get(contains("USD000UTSTOM"))).thenReturn(json);

        List<AggregatedRecord> records = source.fetch(Map.of("ticker", "USD000UTSTOM"));

        assertThat(records).hasSize(1);
        AggregatedRecord r = records.get(0);
        assertThat(r.source()).isEqualTo("moex");
        assertThat(r.fetchedAt()).isNotNull();
        assertThat(r.fields().get("ticker")).isEqualTo("USD000UTSTOM");
        assertThat(r.fields().get("SECID")).isEqualTo("USD000UTSTOM");
        assertThat(((Number) r.fields().get("LAST")).doubleValue()).isEqualTo(90.5);
        assertThat(((Number) r.fields().get("OPEN")).doubleValue()).isEqualTo(90.0);
        assertThat(((Number) r.fields().get("change")).doubleValue()).isEqualTo(0.5);
        assertThat(r.fields().get("UPDATETIME")).isEqualTo("12:34:56");

        verify(http).get("https://iss.moex.com/iss/engines/currency/markets/selt/securities/USD000UTSTOM.json?iss.meta=off");
    }

    @Test
    void fetchReturnsRecordWithNullsOnHttpError() throws Exception {
        when(http.get(anyString())).thenThrow(new IOException("boom"));

        List<AggregatedRecord> records = source.fetch(Map.of("ticker", "USD000UTSTOM"));

        assertThat(records).hasSize(1);
        AggregatedRecord r = records.get(0);
        assertThat(r.source()).isEqualTo("moex");
        assertThat(r.fields().get("ticker")).isEqualTo("USD000UTSTOM");
        assertThat(r.fields().get("LAST")).isNull();
        assertThat(r.fields().get("change")).isNull();
    }

    @Test
    void fetchUsesDefaultTicker() throws Exception {
        when(http.get(anyString())).thenThrow(new IOException("no network"));

        source.fetch(Map.of());

        verify(http).get(contains("USD000UTSTOM.json"));
    }
}
