package org.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// @SpringBootApplication — это "магическая" аннотация, которая объединяет три другие:
// 1. @Configuration — говорит, что класс может содержать бины (настройки).
// 2. @EnableAutoConfiguration — Spring сам настраивает Tomcat, Jackson и т.д. (автоконфигурация).
// 3. @ComponentScan — Spring сканирует пакет org.example и все вложенные пакеты,
//    чтобы найти @Component, @Service, @RestController и создать из них объекты (бины).
@SpringBootApplication
public class AggregatorApplication {

    public static void main(String[] args) {
        // SpringApplication.run() — главный метод запуска.
        // Что происходит внутри:
        // 1. Создается IoC-контейнер Spring.
        // 2. Запускается сканирование компонентов (@ComponentScan).
        // 3. Создаются все бины (AppConfig, PollingService, Источники и т.д.).
        // 4. Запускается встроенный веб-сервер Tomcat на порту 8080.
        // 5. Приложение блокируется и ждет входящих HTTP-запросов (curl).
        SpringApplication.run(AggregatorApplication.class, args);
    }
}
