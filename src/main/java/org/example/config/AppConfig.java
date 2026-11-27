package org.example.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.sources.DataSource;
import org.example.storage.CsvStorage;
import org.example.storage.JsonStorage;
import org.example.storage.Storage;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Function;
import java.util.stream.Collectors;

// Класс конфигурации Spring. Здесь мы создаем бины для пула потоков,
// маппинга источников и хранилищ.
@Configuration
@EnableConfigurationProperties(AppConfig.PollingProperties.class)
public class AppConfig {

    // 1. Бин пула потоков (n задач одновременно).
    // destroyMethod = "shutdown" гарантирует, что при остановке Spring контекста
    // пул будет корректно закрыт (требование 2 этапа).
    @Bean(destroyMethod = "shutdown")
    public ScheduledExecutorService pollingExecutor(PollingProperties props) {
        return Executors.newScheduledThreadPool(props.n());
    }

    // 2. Собираем все реализации DataSource в Map (ключ = имя источника).
    // Spring автоматически передаст сюда список всех бинов, реализующих DataSource.
    @Bean
    public Map<String, DataSource> dataSources(List<DataSource> sourceList) {
        return sourceList.stream()
                .collect(Collectors.toMap(DataSource::getName, Function.identity()));
    }

    // 3. Создаем бины хранилищ явно, чтобы передать им ObjectMapper (для JSON).
    @Bean
    public JsonStorage jsonStorage(ObjectMapper mapper) {
        return new JsonStorage(mapper);
    }

    @Bean
    public CsvStorage csvStorage() {
        return new CsvStorage();
    }

    // 4. Собираем хранилища в Map (ключ = формат).
    @Bean
    public Map<String, Storage> storages(JsonStorage jsonStorage, CsvStorage csvStorage) {
        return Map.of(
                "json", jsonStorage,
                "csv", csvStorage
        );
    }

    // 5. Класс для чтения настроек из application.yml
    @ConfigurationProperties(prefix = "polling")
    public record PollingProperties(
            int n,
            int t,
            String format,
            String output,
            Map<String, List<Map<String, String>>> sources
    ) {}
}
