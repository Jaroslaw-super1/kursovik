package org.example.storage;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.model.AggregatedRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonStorageTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private final JsonStorage storage = new JsonStorage(mapper);

    @TempDir
    Path tempDir;

    private AggregatedRecord rec(String source, String key, Object value) {
        return new AggregatedRecord(source, ZonedDateTime.parse("2026-12-06T12:00:00Z"), Map.of(key, value));
    }

    @Test
    void saveCreateAndLoadRoundTrip() throws Exception {
        Path file = tempDir.resolve("data.json");
        storage.save(List.of(rec("moex", "LAST", 90.5)), file, WriteMode.CREATE);

        List<AggregatedRecord> loaded = storage.load(file);

        assertThat(loaded).hasSize(1);
        assertThat(loaded.get(0).source()).isEqualTo("moex");
        assertThat(((Number) loaded.get(0).fields().get("LAST")).doubleValue()).isEqualTo(90.5);
    }

    @Test
    void saveAppendAddsRecords() throws Exception {
        Path file = tempDir.resolve("data.json");
        storage.save(List.of(rec("moex", "LAST", 1)), file, WriteMode.CREATE);
        storage.save(List.of(rec("weather", "temp", 2)), file, WriteMode.APPEND);

        List<AggregatedRecord> loaded = storage.load(file);

        assertThat(loaded).hasSize(2);
        assertThat(loaded).extracting(AggregatedRecord::source).containsExactly("moex", "weather");
    }

    @Test
    void loadMissingFileReturnsEmptyList() throws Exception {
        List<AggregatedRecord> loaded = storage.load(tempDir.resolve("missing.json"));
        assertThat(loaded).isEmpty();
    }

    @Test
    void loadEmptyFileReturnsEmptyList() throws Exception {
        Path file = tempDir.resolve("empty.json");
        Files.createFile(file);

        List<AggregatedRecord> loaded = storage.load(file);

        assertThat(loaded).isEmpty();
    }

    @Test
    void readRawReturnsFileContent() throws Exception {
        Path file = tempDir.resolve("data.json");
        storage.save(List.of(rec("moex", "LAST", 1)), file, WriteMode.CREATE);

        String raw = storage.readRaw(file);

        assertThat(raw).contains("\"source\"").contains("\"moex\"");
    }

    @Test
    void readRawMissingFileThrows() {
        assertThatThrownBy(() -> storage.readRaw(tempDir.resolve("nope.json")))
                .isInstanceOf(java.io.IOException.class);
    }
}
