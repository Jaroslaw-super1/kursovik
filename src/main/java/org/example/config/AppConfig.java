package org.example.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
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
import java.util.TimeZone;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.function.Function;
import java.util.stream.Collectors;

// @Configuration — говорит Spring: "Это класс с настройками, здесь есть методы-фабрики".
// @EnableConfigurationProperties — активирует привязку application.yml к record-классу PollingProperties.
@Configuration
@EnableConfigurationProperties(AppConfig.PollingProperties.class)
public class AppConfig {

    // НОВЫЙ БИН: Настраиваем ObjectMapper (Jackson) вручную.
    // Это нужно, чтобы заставить его писать время в московском часовом поясе (+03:00), а не в UTC (Z).
    @Bean
    public ObjectMapper objectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        // Подключаем поддержку java.time.* (ZonedDateTime, LocalDate и т.д.)
        mapper.registerModule(new JavaTimeModule());
        // Отключаем запись дат в виде чисел (timestamps)
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        // Принудительно ставим московское время
        mapper.setTimeZone(TimeZone.getTimeZone("Europe/Moscow"));
        return mapper;
    }

    // @Bean — говорит Spring: "Вызови этот метод один раз при старте и положи результат в контейнер (IoC)".
    // destroyMethod = "shutdown" — при выключении Spring вызовет метод shutdown() у этого пула, чтобы закрыть потоки.
    @Bean(destroyMethod = "shutdown")
    public ScheduledThreadPoolExecutor pollingExecutor(PollingProperties props) {
        // Создаем пул потоков. Spring сам передаст сюда props (из application.yml) благодаря @ConfigurationProperties ниже.
        return new ScheduledThreadPoolExecutor(props.n());
    }

    // @Bean — создает Map, где ключ — имя источника (например, "moex"), значение — сам объект.
    // Spring автоматически найдет ВСЕ классы, реализующие интерфейс DataSource (@Component), и передаст их сюда в списке sourceList.
    @Bean
    public Map<String, DataSource> dataSources(List<DataSource> sourceList) {
        return sourceList.stream()
                .collect(Collectors.toMap(DataSource::getName, Function.identity()));
    }

    // Создаем хранилище JSON. Spring сам передаст сюда ObjectMapper (тот самый, что мы настроили выше).
    @Bean
    public JsonStorage jsonStorage(ObjectMapper mapper) {
        return new JsonStorage(mapper);
    }

    // Создаем хранилище CSV.
    @Bean
    public CsvStorage csvStorage() {
        return new CsvStorage();
    }

    // Собираем хранилища в Map. Ключ — формат ("json", "csv").
    // Spring автоматически внедрит сюда созданные выше JsonStorage и CsvStorage.
    @Bean
    public Map<String, Storage> storages(JsonStorage jsonStorage, CsvStorage csvStorage) {
        return Map.of(
                "json", jsonStorage,
                "csv", csvStorage
        );
    }

    // @ConfigurationProperties(prefix = "polling") — магия Spring Boot.
    // Она берет YAML-файл (application.yml), ищет секцию "polling" и автоматически заполняет поля этого record.
    // Никакого ручного парсинга YAML писать не нужно.
    @ConfigurationProperties(prefix = "polling")
    public record PollingProperties(
            int n,
            int t,
            String format,
            String output,
            Map<String, List<Map<String, String>>> sources
    ) {}
}
