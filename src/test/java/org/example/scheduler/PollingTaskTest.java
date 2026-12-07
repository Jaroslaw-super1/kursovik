package org.example.scheduler;

import org.example.model.AggregatedRecord;
import org.example.sources.DataSource;
import org.example.storage.Storage;
import org.example.storage.WriteMode;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.mockito.Mockito.*;

class PollingTaskTest {

    @Test
    void runFetchesSavesAndReschedulesWhenRunning() throws Exception {
        DataSource source = mock(DataSource.class);
        Storage storage = mock(Storage.class);
        ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
        AtomicBoolean running = new AtomicBoolean(true);
        Path out = Path.of("data.json");
        Map<String, String> params = Map.of("ticker", "USD000UTSTOM");
        List<AggregatedRecord> records = List.of(new AggregatedRecord("moex", ZonedDateTime.now(), Map.of("k", "v")));

        when(source.getName()).thenReturn("moex");
        when(source.fetch(params)).thenReturn(records);
        when(executor.isShutdown()).thenReturn(false);

        PollingTask task = new PollingTask(source, params, storage, out, 5, executor, running);
        task.run();

        verify(source).fetch(params);
        verify(storage).save(records, out, WriteMode.APPEND);
        verify(executor).schedule(task, 5, TimeUnit.SECONDS);
    }

    @Test
    void runDoesNothingWhenStopped() throws Exception {
        DataSource source = mock(DataSource.class);
        Storage storage = mock(Storage.class);
        ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
        AtomicBoolean running = new AtomicBoolean(false);

        PollingTask task = new PollingTask(source, Map.of(), storage, Path.of("x"), 1, executor, running);
        task.run();

        verifyNoInteractions(source, storage, executor);
    }

    @Test
    void runHandlesErrorAndStillReschedules() throws Exception {
        DataSource source = mock(DataSource.class);
        Storage storage = mock(Storage.class);
        ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
        AtomicBoolean running = new AtomicBoolean(true);

        when(source.getName()).thenReturn("weather");
        when(source.fetch(any())).thenThrow(new RuntimeException("boom"));
        when(executor.isShutdown()).thenReturn(false);

        PollingTask task = new PollingTask(source, Map.of("city", "Moscow"), storage, Path.of("d.json"), 2, executor, running);
        task.run();

        verify(storage, never()).save(any(), any(), any());
        verify(executor).schedule(task, 2, TimeUnit.SECONDS);
    }

    @Test
    void runDoesNotRescheduleWhenExecutorShutdown() throws Exception {
        DataSource source = mock(DataSource.class);
        Storage storage = mock(Storage.class);
        ScheduledExecutorService executor = mock(ScheduledExecutorService.class);
        AtomicBoolean running = new AtomicBoolean(true);

        when(source.getName()).thenReturn("moex");
        when(source.fetch(any())).thenReturn(List.of());
        when(executor.isShutdown()).thenReturn(true);

        PollingTask task = new PollingTask(source, Map.of(), storage, Path.of("d.json"), 1, executor, running);
        task.run();

        verify(executor, never()).schedule(any(Runnable.class), anyLong(), any());
    }
}
