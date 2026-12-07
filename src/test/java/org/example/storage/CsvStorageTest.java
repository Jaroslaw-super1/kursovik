package org.example.storage;

import org.example.model.AggregatedRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvStorageTest {

    private final CsvStorage storage = new CsvStorage();

    @TempDir
    Path tempDir;

    // ИСПРАВЛЕНО: принимаем ZonedDateTime и используем его, а не создаем новое
    private AggregatedRecord rec(String source, ZonedDateTime time, Map<String, Object> fields) {
        return new AggregatedRecord(source, time, fields);
    }

    @Test
    void saveCreateAndLoadRoundTrip() throws Exception {
        Path file = tempDir.resolve("data.csv");
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("ticker", "USD000UTSTOM");
        fields.put("LAST", 90.5);
        fields.put("change", null);

        // ИСПРАВЛЕНО: ZonedDateTime.parse вместо Instant.parse
        AggregatedRecord record = rec("moex", ZonedDateTime.parse("2026-12-06T12:00:00Z"), fields);

        storage.save(List.of(record), file, WriteMode.CREATE);
        List<AggregatedRecord> loaded = storage.load(file);

        assertThat(loaded).hasSize(1);
        assertThat(loaded.get(0).source()).isEqualTo("moex");

        // ИСПРАВЛЕНО: сравниваем с ZonedDateTime.parse
        assertThat(loaded.get(0).fetchedAt()).isEqualTo(ZonedDateTime.parse("2026-12-06T12:00:00Z"));

        assertThat(loaded.get(0).fields().get("ticker")).isEqualTo("USD000UTSTOM");
        assertThat(((Number) loaded.get(0).fields().get("LAST")).doubleValue()).isEqualTo(90.5);
        assertThat(loaded.get(0).fields().get("change")).isNull();
    }

    @Test
    void saveAppendAddsRecords() throws Exception {
        Path file = tempDir.resolve("data.csv");

        // ИСПРАВЛЕНО: ZonedDateTime.parse
        storage.save(List.of(rec("moex", ZonedDateTime.parse("2026-12-06T12:00:00Z"), Map.of("a", 1))), file, WriteMode.CREATE);
        storage.save(List.of(rec("weather", ZonedDateTime.parse("2026-12-06T12:00:01Z"), Map.of("b", 2))), file, WriteMode.APPEND);

        List<AggregatedRecord> loaded = storage.load(file);

        assertThat(loaded).hasSize(2);
        assertThat(loaded).extracting(AggregatedRecord::source).containsExactly("moex", "weather");
    }

    @Test
    void loadMissingOrEmptyReturnsEmptyList() throws Exception {
        assertThat(storage.load(tempDir.resolve("missing.csv"))).isEmpty();

        Path empty = tempDir.resolve("empty.csv");
        Files.createFile(empty);
        assertThat(storage.load(empty)).isEmpty();
    }

    @Test
    void readRawAndEscapingWork() throws Exception {
        Path file = tempDir.resolve("data.csv");
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("note", "hello, \"world\"");

        // ИСПРАВЛЕНО: ZonedDateTime.parse
        storage.save(List.of(rec("x", ZonedDateTime.parse("2026-12-06T12:00:00Z"), fields)), file, WriteMode.CREATE);

        String raw = storage.readRaw(file);
        List<AggregatedRecord> loaded = storage.load(file);

        assertThat(raw).contains("source,fetchedAt,field,value");
        assertThat(loaded.get(0).fields().get("note")).isEqualTo("hello, \"world\"");
    }

    @Test
    void readRawMissingFileThrows() {
        assertThatThrownBy(() -> storage.readRaw(tempDir.resolve("nope.csv")))
                .isInstanceOf(java.io.IOException.class);
    }
}
