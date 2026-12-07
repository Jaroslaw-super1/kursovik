package org.example.scheduler;

import org.example.model.AggregatedRecord;
import org.example.sources.DataSource;
import org.example.storage.Storage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PollingSchedulerTest {

    private ScheduledThreadPoolExecutor executor;

    @TempDir
    Path tempDir;

    @AfterEach
    void tearDown() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    @Test
    void startRunsTasksAndRespectsConcurrencyLimit() throws Exception {
        executor = new ScheduledThreadPoolExecutor(2);
        PollingScheduler scheduler = new PollingScheduler(executor,
                new org.example.config.AppConfig.PollingProperties(2, 10, "json", "data.json", Map.of()));

        CountDownLatch started = new CountDownLatch(2); // ждём пока 2 задачи одновременно выполняются
        CountDownLatch allowFinish = new CountDownLatch(1);
        AtomicInteger runningNow = new AtomicInteger();
        AtomicInteger maxSeen = new AtomicInteger();

        DataSource source = mock(DataSource.class);
        when(source.getName()).thenReturn("moex");
        when(source.fetch(any())).thenAnswer(inv -> {
            int now = runningNow.incrementAndGet();
            maxSeen.accumulateAndGet(now, Math::max);
            started.countDown();
            // держим задачи, чтобы зафиксировать параллельность
            allowFinish.await(2, TimeUnit.SECONDS);
            runningNow.decrementAndGet();
            return List.of(new AggregatedRecord("moex", ZonedDateTime.now(), Map.of("k", "v")));
        });

        Storage storage = mock(Storage.class);
        Map<String, List<Map<String, String>>> params = Map.of("moex", List.of(
                Map.of("ticker", "A"),
                Map.of("ticker", "B"),
                Map.of("ticker", "C")
        ));

        scheduler.start(2, 10, params, Map.of("moex", source), storage, tempDir.resolve("data.json"));

        assertThat(started.await(2, TimeUnit.SECONDS)).as("two tasks should run in parallel").isTrue();
        assertThat(maxSeen.get()).isLessThanOrEqualTo(2); // не больше n
        assertThat(maxSeen.get()).isGreaterThanOrEqualTo(2);

        allowFinish.countDown();
        scheduler.stop();

        await().atMost(2, TimeUnit.SECONDS).untilAsserted(() -> verify(storage, atLeast(2)).save(any(), any(), any()));
    }

    @Test
    void startThrowsOnUnknownSource() {
        executor = new ScheduledThreadPoolExecutor(1);
        PollingScheduler scheduler = new PollingScheduler(executor,
                new org.example.config.AppConfig.PollingProperties(1, 10, "json", "data.json", Map.of()));

        assertThatThrownBy(() -> scheduler.start(1, 1, Map.of("bad", List.of(Map.of("x", "1"))),
                Map.of(), mock(Storage.class), tempDir.resolve("d.json")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unknown source");
    }

    @Test
    void startValidatesNAndT() {
        executor = new ScheduledThreadPoolExecutor(1);
        PollingScheduler scheduler = new PollingScheduler(executor,
                new org.example.config.AppConfig.PollingProperties(1, 10, "json", "data.json", Map.of()));
        Storage storage = mock(Storage.class);

        assertThatThrownBy(() -> scheduler.start(0, 1, Map.of(), Map.of(), storage, tempDir.resolve("d.json")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> scheduler.start(1, -1, Map.of(), Map.of(), storage, tempDir.resolve("d.json")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void stopPreventsRescheduling() throws Exception {
        executor = new ScheduledThreadPoolExecutor(1);
        PollingScheduler scheduler = new PollingScheduler(executor,
                new org.example.config.AppConfig.PollingProperties(1, 0, "json", "data.json", Map.of()));

        AtomicInteger calls = new AtomicInteger();
        DataSource source = mock(DataSource.class);
        when(source.getName()).thenReturn("moex");
        when(source.fetch(any())).thenAnswer(inv -> {
            calls.incrementAndGet();
            return List.of(new AggregatedRecord("moex", ZonedDateTime.now(), Map.of()));
        });

        scheduler.start(1, 0, Map.of("moex", List.of(Map.of("ticker", "A"))),
                Map.of("moex", source), mock(Storage.class), tempDir.resolve("d.json"));

        await().atMost(2, TimeUnit.SECONDS).untilAsserted(() -> assertThat(calls.get()).isGreaterThanOrEqualTo(1));
        scheduler.stop();
        int afterStop = calls.get();

        // даём немного времени; счётчик не должен расти бесконечно из-за перепланирования
        Thread.sleep(200);
        assertThat(scheduler.isRunning()).isFalse();
        assertThat(calls.get()).isLessThanOrEqualTo(afterStop + 2);
    }
}
