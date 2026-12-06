package org.example.sources;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.http.HttpClientWrapper;
import org.example.model.AggregatedRecord;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SevenTimerSourceTest {

    private final HttpClientWrapper http = mock(HttpClientWrapper.class);
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private final SevenTimerSource source = new SevenTimerSource(http, mapper);

    @Test
    void getNameReturnsWeather() {
        assertThat(source.getName()).isEqualTo("weather");
    }

    @Test
    void fetchParsesMoscowForecast() throws Exception {
        String json = """
                {
                  "init": "2026120612",
                  "dataseries": [
                    {"timepoint": 3, "temp2m": 5, "cloudcover": 7, "prec_type": "rain",
                     "wind10m": {"speed": 4, "direction": "NE"}}
                  ]
                }
                """;
        when(http.get(anyString())).thenReturn(json);

        List<AggregatedRecord> records = source.fetch(Map.of("city", "Moscow"));

        assertThat(records).hasSize(1);
        AggregatedRecord r = records.get(0);
        assertThat(r.source()).isEqualTo("weather");
        assertThat(r.fields().get("city")).isEqualTo("Moscow");
        assertThat(r.fields().get("init")).isEqualTo("2026120612");
        assertThat(((Number) r.fields().get("timepoint")).intValue()).isEqualTo(3);
        assertThat(((Number) r.fields().get("temperature")).intValue()).isEqualTo(5);
        assertThat(((Number) r.fields().get("windSpeed")).intValue()).isEqualTo(4);
        assertThat(r.fields().get("windDirection")).isEqualTo("NE");
        assertThat(r.fields().get("precipitation")).isEqualTo("rain");

        verify(http).get(contains("lon=37.6173"));
        verify(http).get(contains("lat=55.7558"));
    }

    @Test
    void fetchUsesDefaultCityCoordinates() throws Exception {
        when(http.get(anyString())).thenReturn("{\"init\":\"x\",\"dataseries\":[]}");

        source.fetch(Map.of());

        verify(http).get(contains("lon=30.3351"));
        verify(http).get(contains("lat=59.9343"));
    }

    @Test
    void fetchHandlesHttpErrorGracefully() throws Exception {
        when(http.get(anyString())).thenThrow(new IOException("timeout"));

        List<AggregatedRecord> records = source.fetch(Map.of("city", "Moscow"));

        assertThat(records).hasSize(1);
        assertThat(records.get(0).fields().get("city")).isEqualTo("Moscow");
        assertThat(records.get(0).fields().get("temperature")).isNull();
    }
}
