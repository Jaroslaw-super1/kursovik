// GlobalExceptionHandler.java
package org.example.config;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

// @RestControllerAdvice — глобальный перехватчик исключений для всех @RestController.
// Если любой контроллер выбросит ошибку, Spring вызовет соответствующий метод отсюда.
@RestControllerAdvice
public class GlobalExceptionHandler {

    // @ExceptionHandler — ловит конкретное исключение (IllegalStateException).
    // @ResponseStatus — принудительно ставит HTTP-код 409 (Conflict).
    // Возвращает Map — Spring автоматически конвертирует его в JSON: {"error": "текст ошибки"}.
    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.CONFLICT) // 409
    public Map<String, String> handleConflict(IllegalStateException e) {
        return Map.of("error", e.getMessage());
    }

    // Ловит IllegalArgumentException (например, при неверном формате файла).
    // Возвращает HTTP-код 400 (Bad Request) в виде JSON.
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST) // 400
    public Map<String, String> handleBadRequest(IllegalArgumentException e) {
        return Map.of("error", e.getMessage());
    }
}
