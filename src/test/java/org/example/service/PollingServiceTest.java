package org.example.service;

import org.example.config.AppConfig.PollingProperties;
import org.example.dto.PollingStatusResponse;
import org.example.scheduler.PollingScheduler;
import org.example.sources.DataSource;
import org.example.storage.Storage;
import org.example.storage.WriteMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PollingServiceTest {

    private PollingScheduler scheduler;
    private Storage jsonStorage;
    private Storage csvStorage;
    private DataSource source;
    private PollingProperties properties;
    private PollingService service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        scheduler = mock(PollingScheduler.class);
        jsonStorage = mock(Storage.class);
        csvStorage = mock(Storage.class);
        source = mock(DataSource.class);
        when(source.getName()).thenReturn("moex");

        properties = new PollingProperties(3, 10, "json", "data.json", Map.of(
                "moex", List.of(Map.of("ticker", "USD000UTSTOM"))
        ));

        service = new PollingService(
                scheduler,
                Map.of("moex", source),
                Map.of("json", jsonStorage, "csv", csvStorage),
                properties
        );
    }

    @Test
    void startPollingStartsSchedulerAndUpdatesStatus() {
        when(scheduler.getCurrentN()).thenReturn(2);
        when(scheduler.getCurrentT()).thenReturn(5);

        Map<String, List<Map<String, String>>> params = Map.of("moex", List.of(Map.of("ticker", "SBER")));
        service.startPolling(2, 5, "json", "out.json", WriteMode.APPEND, params);

        verify(scheduler).start(eq(2), eq(5), eq(params), anyMap(), eq(jsonStorage), eq(Path.of("out.json")));

        PollingStatusResponse status = service.getStatus();
        assertThat(status.running()).isTrue();
        assertThat(status.n()).isEqualTo(2);
        assertThat(status.t()).isEqualTo(5);
        assertThat(status.activeSources()).containsExactly("moex");
        assertThat(service.getCurrentFormat()).isEqualTo("json");
        assertThat(service.getCurrentOutput()).isEqualTo("out.json");
    }

    @Test
    void startPollingCreateModeDeletesExistingFile() throws Exception {
        Path existing = tempDir.resolve("data.json");
        Files.writeString(existing, "old");
        assertThat(existing).exists();

        service.startPolling(1, 1, "json", existing.toString(), WriteMode.CREATE,
                Map.of("moex", List.of(Map.of("ticker", "A"))));

        assertThat(existing).doesNotExist();
        verify(scheduler).start(anyInt(), anyInt(), anyMap(), anyMap(), any(), eq(existing));
    }

    @Test
    void startPollingRejectsWhenAlreadyRunning() {
        service.startPolling(1, 1, "json", "out.json", WriteMode.APPEND, Map.of("moex", List.of(Map.of("ticker", "A"))));

        assertThatThrownBy(() -> service.startPolling(1, 1, "json", "out.json", WriteMode.APPEND, Map.of("moex", List.of(Map.of("ticker", "A")))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already running");
    }

    @Test
    void startPollingValidatesFormatAndOutput() {
        Map<String, List<Map<String, String>>> params = Map.of("moex", List.of(Map.of("ticker", "A")));

        assertThatThrownBy(() -> service.startPolling(1, 1, "xml", "out", WriteMode.CREATE, params))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown format");

        assertThatThrownBy(() -> service.startPolling(1, 1, "", "out", WriteMode.CREATE, params))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> service.startPolling(1, 1, "json", " ", WriteMode.CREATE, params))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> service.startPolling(1, 1, "json", "out.json", WriteMode.CREATE, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void stopPollingStopsSchedulerAndUpdatesStatus() {
        when(scheduler.getCurrentN()).thenReturn(3);
        when(scheduler.getCurrentT()).thenReturn(10);
        service.startPolling(1, 1, "json", "out.json", WriteMode.APPEND, Map.of("moex", List.of(Map.of("ticker", "A"))));

        service.stopPolling();

        verify(scheduler).stop();
        assertThat(service.getStatus().running()).isFalse();
    }

    @Test
    void defaultStatusUsesConfigValues() {
        when(scheduler.getCurrentN()).thenReturn(3);
        when(scheduler.getCurrentT()).thenReturn(10);

        PollingStatusResponse status = service.getStatus();

        assertThat(status.running()).isFalse();
        assertThat(status.activeSources()).contains("moex");
        assertThat(status.n()).isEqualTo(3);
        assertThat(status.t()).isEqualTo(10);
    }
}
