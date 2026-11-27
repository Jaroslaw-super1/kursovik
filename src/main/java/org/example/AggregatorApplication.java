package org.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

// Главный класс приложения (точка входа Spring Boot).
// Аннотация @SpringBootApplication включает автоконфигурацию, сканирование
// компонентов (всех классов с @Component, @Service, @RestController)
// и позволяет запускать встроенный веб-сервер (Tomcat).
@SpringBootApplication
public class AggregatorApplication {

    public static void main(String[] args) {
        // Запускает Spring-контекст, поднимает веб-сервер и начинает слушать порт (по умолчанию 8080)
        SpringApplication.run(AggregatorApplication.class, args);
    }
}
