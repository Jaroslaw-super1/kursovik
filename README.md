последовательными (от запуска до получения данных) и добавил информацию про mode.
markdown

# Многопоточный агрегатор данных из REST API (Этап 2)

Spring Boot приложение, которое в многопоточном режиме опрашивает несколько открытых REST API, приводит ответы к единой модели и потокобезопасно сохраняет их в файл (JSON или CSV).
Управление опросом (запуск, остановка, настройка) осуществляется через собственный REST API.

## Содержание
1. [Источники данных](#источники-данных)
2. [Требования и запуск](#требования-и-запуск)
3. [Конфигурация](#конфигурация)
4. [Сценарий работы (Пошаговая инструкция)](#сценарий-работы-пошаговая-инструкция)
5. [REST-эндпоинты](#rest-эндпоинты)
6. [Структура проекта](#структура-проекта)
7. [Архитектурные решения](#архитектурные-решения)
8. [Логирование](#логирование)

---

## Источники данных

| Имя | API | Параметры (примеры) | Что получает |
|---|---|---|---|
| `moex` | MOEX ISS | `ticker=USD000UTSTOM` | Текущие торги по валютам и золоту: `LAST`, `OPEN`, `BID`, `OFFER`, объёмы, изменение за день |
| `weather` | 7Timer! | `city=Saint Petersburg` | Погода: температура, скорость и направление ветра, облачность, осадки |
| `exchangerate` | exchangerate.fun | `base=RUB` | Курсы к рублю: доллар, юань, золото за грамм |

---

## Требования и запуск

- **JDK 17** или новее
- **Gradle** (в проекте есть wrapper — `./gradlew`)

**Сборка проекта:**
```bash
./gradlew clean build
```
Запуск приложения (Spring Boot):
bash
```
./gradlew bootRun
```
После запуска сервер будет доступен по адресу http://localhost:8080.
Конфигурация

Все настройки по умолчанию вынесены в файл src/main/resources/application.yml:
yaml
```
polling:
  n: 3                  # Максимальное число одновременно выполняемых задач (потоков)
  t: 10                 # Интервал опроса в секундах (после завершения предыдущего)
  output: data.json     # Путь к файлу результатов
  format: json          # Формат по умолчанию (json или csv)
  sources:              # Наборы параметров запросов (минимум 2 на каждый API)
    moex:
      - ticker: USD000UTSTOM
      - ticker: CNYRUB_TOM
    weather:
      - city: "Saint Petersburg"
      - city: "Moscow"
    exchangerate:
      - base: RUB
      - base: EUR
```
Сценарий работы (Пошаговая инструкция)

Выполняйте эти команды строго по порядку в отдельном терминале, пока приложение запущено в другом.
Шаг 1: Запуск опроса

Запускаем опрос с настройками по умолчанию (из application.yml). По умолчанию данные будут дописываться в конец файла (APPEND).
bash
```
curl -X POST http://localhost:8080/polling/start
```
Шаг 2: Проверка статуса

Убеждаемся, что опрос запустился и работает.
bash
```
curl http://localhost:8080/polling/status
```
Ожидаемый ответ:
json
```
{"running":true,"activeSources":["moex","weather","exchangerate"],"n":3,"t":10}
```
Шаг 3: Получение данных

Подождите 10-15 секунд, чтобы потоки успели сделать первый опрос и сохранить данные. Затем запросите их:
bash
```
curl http://localhost:8080/data
```
(Вы увидите JSON-массив с записями от MOEX, погоды и курсов валют).
Шаг 4: Фильтрация данных

Получите данные только по конкретному источнику:
bash
```
curl http://localhost:8080/data?source=weather
```
Шаг 5: Остановка опроса

Останавливаем потоки и освобождаем ресурсы.
bash
```
curl -X POST http://localhost:8080/polling/stop
```
REST-эндпоинты
Метод	Эндпоинт	Назначение
POST	/polling/start	Запуск опроса. Тело запроса необязательно.
POST	/polling/stop	Остановка опроса и освобождение потоков.
GET	/polling/status	Статус: запущен ли опрос, активные источники, параметры n и t.
GET	/data	Содержимое файла с результатами. Опциональный параметр ?source=.
Параметры тела /polling/start

Все поля необязательны. Если поле не передано, берется значение из application.yml.

    n (int) — количество потоков.

    t (int) — интервал опроса в секундах.

    format (string) — json или csv.

    output (string) — имя файла.

    mode (string) — create (перезаписывать файл при каждом опросе) или append (дописывать историю).

    sources (object) — свои наборы параметров (полностью заменяют конфиг).

Примеры кастомных запросов (curl)

1. Запуск с сохранением истории (APPEND) и своими тикерами:
bash
```
curl -X POST http://localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{
    "n": 2, 
    "t": 5, 
    "mode": "append",
    "sources": {
      "moex": [
        {"ticker": "SBER"}, 
        {"ticker": "GAZP"}
      ]
    }
  }'
```
2. Запуск с перезаписью файла (CREATE) и сохранением в CSV:
(В файле всегда будут только самые свежие данные)
bash
```
curl -X POST http://localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{"format": "csv", "output": "my_data.csv", "mode": "create"}'
```
3. Ошибочный сценарий (409 Conflict):
Попытка запустить опрос, когда он уже работает, вернет ошибку:
bash
```
curl -X POST http://localhost:8080/polling/start
# Ответ: {"error": "Polling is already running"}
```
4. Ошибочный сценарий (400 Bad Request):
Передача неверного формата:
bash
```
curl -X POST http://localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{"format": "xml"}'
# Ответ: {"error": "Unknown format: xml"}
```
Структура проекта
text
```
src/main/java/org/example/
├── AggregatorApplication.java  — Точка входа Spring Boot
├── config/
│   ├── AppConfig.java          — Настройка пула потоков (Bean) и сборка Map
│   └── GlobalExceptionHandler.java — Обработка 400 и 409 ошибок
├── controller/
│   ├── DataController.java     — GET /data
│   └── PollingController.java  — POST /polling/start, /stop, GET /status
├── dto/
│   ├── PollingRequest.java     — DTO для тела старта
│   └── PollingStatusResponse.java — DTO для статуса
├── core/
│   └── AggregatedRecord.java   — Единая модель (record)
├── scheduler/
│   ├── PollingScheduler.java   — Управление пулом потоков
│   └── PollingTask.java        — Задача (Runnable), выполняемая в потоке
├── service/
│   └── PollingService.java     — Бизнес-логика (состояние, вызов планировщика)
├── sources/
│   ├── DataSource.java         — Интерфейс источника
│   ├── MoexCurrencySource.java
│   ├── SevenTimerSource.java
│   └── ExchangeRateFunSource.java
├── storage/
│   ├── Storage.java            — Интерфейс (save, load, readRaw)
│   ├── JsonStorage.java        — Потокобезопасная запись JSON
│   ├── CsvStorage.java         — Потокобезопасная запись CSV
│   └── WriteMode.java          — CREATE / APPEND
└── http/
    └── HttpClientWrapper.java  — Единственное место с HTTP-вызовами
```
Архитектурные решения

    Пул потоков объявлен бином: В AppConfig создается ScheduledThreadPoolExecutor. При остановке Spring контекста вызывается destroyMethod = "shutdown", что гарантирует корректное завершение.

    Разделение ответственности (SRP):

        Controller — принимает HTTP-запросы.

        PollingService — хранит состояние (запущен/остановлен).

        PollingScheduler — управляет временем и потоками.

        PollingTask — инкапсулирует логику одного опроса.

    Потокобезопасность: Классы JsonStorage и CsvStorage используют synchronized методы save, чтобы несколько потоков не писали в файл одновременно.

    Внедрение зависимостей (DIP): Все зависимости передаются через конструкторы. Spring собирает реализации DataSource в Map.

    Расширяемость (OCP): Чтобы добавить новый API, достаточно создать класс с @Component, реализующий DataSource.

Логирование

Логи пишутся в консоль и в файл app.log. Каждый опрос логируется двумя строками (с точностью до миллисекунд):
text
```
14:45:02.123 [START] weather {city=Saint Petersburg}
14:45:03.456 [END] weather {city=Saint Petersburg} OK
14:45:04.789 [START] moex {ticker=SBER}
14:45:05.012 [END] moex {ticker=SBER} ERROR: HTTP 500
```