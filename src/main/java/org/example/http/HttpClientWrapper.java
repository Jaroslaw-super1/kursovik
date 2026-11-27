package org.example.http;

import java.io.IOException; // Импорт исключения для ошибок ввода/вывода
import java.net.URI;        // Для создания адреса запроса
import java.net.http.HttpClient; // Главный класс для отправки запросов
import java.net.http.HttpRequest; // Класс для настройки параметров запроса
import java.net.http.HttpResponse; // Класс для получения ответа
import java.time.Duration; // Для указания таймаутов (временных интервалов)

// Обёртка над HTTP GET на базе современного java.net.http.HttpClient (Java 11+).
// Единственное место с сетевыми вызовами.
// Используется: все источники (MoexCurrencySource, SevenTimerSource, ExchangeRateFunSource).
public class HttpClientWrapper {

    // 1. Создаем один HttpClient на всё приложение
    private final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public String get(String urlStr) throws IOException {
        try {
            // 2. Создаем сам запрос с помощью удобного билдера
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(urlStr))
                    .timeout(Duration.ofSeconds(30))
                    .header("User-Agent", "Mozilla/5.0 (aggregator-coursework)")
                    .header("Accept", "application/json")
                    .GET()
                    .build();

//            Thread.currentThread().interrupt();

            // 3. Отправляем запрос и получаем ответ в виде строки (BodyHandlers.ofString)
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            // 4. Проверяем статус код. Если не 200 — выбрасываем ошибку
            if (response.statusCode() != 200) {
                throw new IOException("HTTP " + response.statusCode() + " for " + urlStr);
            }

            // 5. Возвращаем тело ответа (JSON) как обычную строку
            return response.body();

        } catch (InterruptedException e) {
            // Обязательная обработка: если поток прервут, нужно восстановить флаг прерывания
            Thread.currentThread().interrupt();
            throw new IOException("HTTP request was interrupted", e);
        }
    }
}
