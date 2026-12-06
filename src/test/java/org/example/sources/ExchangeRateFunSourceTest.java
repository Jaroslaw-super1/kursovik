package org.example.sources;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.http.HttpClientWrapper;
import org.example.model.AggregatedRecord;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ExchangeRateFunSourceTest {

    private final HttpClientWrapper http = mock(HttpClientWrapper.class);
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private final ExchangeRateFunSource source = new ExchangeRateFunSource(http, mapper);

    @Test
    void getNameReturnsExchangerate() {
        assertThat(source.getName()).isEqualTo("exchangerate");
    }

    @Test
    void fetchRubBaseCalculatesInvertedRates() throws Exception {
        String json = """
                {
                  "timestamp": 1710000000,
                  "rates": {"USD": 0.0111111, "CNY": 0.08, "XAU": 0.0001}
                }
                """;
        when(http.get(contains("base=RUB"))).thenReturn(json);

        List<AggregatedRecord> records = source.fetch(Map.of("base", "RUB"));

        assertThat(records).hasSize(1);
        Map<String, Object> f = records.get(0).fields();
        assertThat(f.get("base")).isEqualTo("RUB");
        assertThat(((Number) f.get("timestamp")).longValue()).isEqualTo(1710000000L);
        assertThat(((BigDecimal) f.get("usdRub")).doubleValue()).isCloseTo(90.0, org.assertj.core.data.Offset.offset(0.1));
        assertThat(((BigDecimal) f.get("cnyRub")).doubleValue()).isCloseTo(12.5, org.assertj.core.data.Offset.offset(0.01));
        assertThat(f.get("xauRubPerGram")).isInstanceOf(BigDecimal.class);
    }

    @Test
    void fetchUsesBaseParamForEur() throws Exception {
        String json = """
                {
                  "timestamp": 1710000000,
                  "rates": {"USD": 1.08, "RUB": 100.0, "CNY": 7.8, "XAU": 0.00045}
                }
                """;
        when(http.get(anyString())).thenReturn(json);

        List<AggregatedRecord> records = source.fetch(Map.of("base", "EUR"));

        Map<String, Object> f = records.get(0).fields();
        assertThat(f.get("base")).isEqualTo("EUR");
        assertThat(((Number) f.get("usdRate")).doubleValue()).isEqualTo(1.08);
        assertThat(((Number) f.get("rubRate")).doubleValue()).isEqualTo(100.0);
        assertThat(f.get("usdRub")).isNull(); // only for RUB base
        verify(http).get("https://api.exchangerate.fun/latest?base=EUR");
    }

    @Test
    void fetchHandlesHttpErrorGracefully() throws Exception {
        when(http.get(anyString())).thenThrow(new IOException("down"));

        List<AggregatedRecord> records = source.fetch(Map.of("base", "RUB"));

        assertThat(records).hasSize(1);
        assertThat(records.get(0).fields().get("base")).isEqualTo("RUB");
        assertThat(records.get(0).fields().get("usdRub")).isNull();
    }
}
