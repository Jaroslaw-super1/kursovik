# Многопоточный агрегатор данных из REST API (Этап 2)

Spring Boot-приложение, которое в многопоточном режиме опрашивает несколько открытых REST API, приводит ответы к единой модели и потокобезопасно сохраняет их в файл (`json` или `csv`).
Управление опросом выполняется через REST API.

## Источники данных

| Имя | API | Параметры (из `application.yml`) | Что забирается |
|---|---|---|---|
| `moex` | MOEX ISS | `ticker=USD000UTSTOM`, `ticker=CNYRUB_TOM` | Данные торгов (`LAST`, `OPEN`, `BID`, `OFFER`, объёмы, `change` и др.) |
| `weather` | 7Timer! | `city=Saint Petersburg`, `city=Moscow` | Прогноз: температура, ветер, облачность, осадки |
| `exchangerate` | exchangerate.fun | `base=RUB`, `base=EUR` | Курсы валют (для `RUB` также расчёт `usdRub`, `cnyRub`, `xauRubPerGram`) |

> Для каждого источника в конфигурации задано минимум 2 набора параметров.

## Требования и запуск

- JDK **25** (в `build.gradle.kts` настроен toolchain Java 25)
- Gradle Wrapper (`./gradlew`)

Сборка:

```bash
./gradlew clean build
```

Запуск:

```bash
./gradlew bootRun
```

Приложение поднимется на `http://localhost:8080`.

## Конфигурация (`src/main/resources/application.yml`)

```yaml
server:
  port: 8080

polling:
  n: 3                  # максимум одновременно выполняемых задач
  t: 10                 # интервал (сек) после завершения предыдущего опроса этой же задачи
  output: data.json     # файл результата по умолчанию
  format: json          # json или csv
  sources:              # наборы параметров для каждого API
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

Если поле не передано в `POST /polling/start`, используется значение по умолчанию из `application.yml`.
Если передан `sources`, он **полностью заменяет** наборы из конфигурации.

## REST API (4 эндпоинта)

| Метод | Эндпоинт | Назначение |
|---|---|---|
| `POST` | `/polling/start` | Запуск опроса (параметры опциональны) |
| `POST` | `/polling/stop` | Остановка опроса |
| `GET` | `/polling/status` | Статус опроса и текущие параметры |
| `GET` | `/data` | Чтение данных из файла (опционально `?source=`) |

### Тело запроса `POST /polling/start` (все поля опциональны)

```json
{
  "n": 3,
  "t": 10,
  "format": "json",
  "output": "data.json",
  "mode": "create",
  "sources": {
    "moex": [{"ticker": "USD000UTSTOM"}],
    "weather": [{"city": "Moscow"}],
    "exchangerate": [{"base": "RUB"}]
  }
}
```

- `mode`: `create` (очистить/пересоздать файл перед стартом) или `append` (дописывать историю).
- `sources`: если передан, заменяет конфигурацию целиком.

## Демонстрация всех 4 эндпоинтов (пошагово)

Запускайте команды в отдельном терминале при работающем приложении.

### 1) `POST /polling/start` — запуск

```bash
curl -i -X POST http://localhost:8080/polling/start
```

Ожидаемо: `HTTP/1.1 200` (тело пустое).

### 2) `GET /polling/status` — проверка статуса

```bash
curl -s http://localhost:8080/polling/status
```

Пример ответа:

```json
{"running":true,"activeSources":["moex","weather","exchangerate"],"n":3,"t":10}
```

### 3) `GET /data` — получить сохранённые данные

Подождите 10–15 секунд после старта, затем:

```bash
curl -s http://localhost:8080/data
```

Пример (сокращённо): JSON-массив записей `AggregatedRecord` с полями `source`, `fetchedAt`, `fields`.

### 4) `POST /polling/stop` — остановка

```bash
curl -i -X POST http://localhost:8080/polling/stop
```

Ожидаемо: `HTTP/1.1 200`.

Проверка после остановки:

```bash
curl -s http://localhost:8080/polling/status
```

Пример: `"running":false`.

## Демонстрация тонкостей / важных сценариев

### A. Все 4 эндпоинта + фильтрация `GET /data?source=...`

```bash
curl -i -X POST http://localhost:8080/polling/start
curl -s http://localhost:8080/polling/status
sleep 15
curl -s "http://localhost:8080/data?source=weather"
curl -i -X POST http://localhost:8080/polling/stop
```

Что показывает:
- запуск/статус/чтение/остановка работают;
- `source` фильтрует записи по конкретному источнику.

### B. Повторный старт уже запущенного опроса -> `409 Conflict`

```bash
curl -i -X POST http://localhost:8080/polling/start
curl -i -X POST http://localhost:8080/polling/start
```

Ожидаемо (второй запрос):

```json
{"error":"Polling is already running"}
```
HTTP-код: `409`.

### C. Неверные параметры -> `400 Bad Request`

Неизвестный формат:

```bash
curl -i -X POST http://localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{"format":"xml"}'
```

Неизвестный режим:

```bash
curl -i -X POST http://localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{"mode":"rewrite"}'
```

Неизвестный источник:

```bash
curl -i -X POST http://localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{"sources":{"unknown":[{"x":"1"}]}}'
```

Ожидаемо: HTTP `400` и JSON с полем `error`.

### D. Кастомные `n`, `t`, `mode`, `output`, `format` (переопределение дефолтов)

Запуск с кастомными параметрами (меньше потоков, чаще опрос, CSV, режим append):

```bash
curl -i -X POST http://localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{
    "n": 2,
    "t": 5,
    "format": "csv",
    "output": "data.csv",
    "mode": "append"
  }'

curl -s http://localhost:8080/polling/status
sleep 12
curl -s http://localhost:8080/data | head -c 400 && echo
curl -i -X POST http://localhost:8080/polling/stop
```

Что показывает:
- используются переданные `n/t`;
- результат пишется в `data.csv`;
- `GET /data` читает **текущий** файл/формат запуска (не только дефолт из `application.yml`).

### E. Полная замена `sources` (и демонстрация разных наборов параметров)

```bash
curl -i -X POST http://localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{
    "n": 2,
    "t": 5,
    "sources": {
      "moex": [
        {"ticker": "USD000UTSTOM"},
        {"ticker": "CNYRUB_TOM"}
      ],
      "weather": [
        {"city": "Saint Petersburg"},
        {"city": "Moscow"}
      ],
      "exchangerate": [
        {"base": "RUB"},
        {"base": "EUR"}
      ]
    }
  }'
```

Что показывает:
- переданный `sources` заменяет дефолтный набор;
- у каждого API используется минимум 2 набора параметров;
- для `exchangerate` параметр `base` реально влияет на запрос/результат (`RUB` и `EUR` дают разные данные).

### F. Режим `create` vs `append`

`create` — перед стартом удаляет старый файл (новый цикл начинается "с нуля"):

```bash
curl -i -X POST http://localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{"mode":"create","output":"data.json","format":"json"}'
```

`append` — дописывает новые записи в существующий файл:

```bash
curl -i -X POST http://localhost:8080/polling/start \
  -H "Content-Type: application/json" \
  -d '{"mode":"append","output":"data.json","format":"json"}'
```

## Логирование (требование этапа 2)

Логи пишутся в консоль и в `app.log` (см. `src/main/resources/logback.xml`).

Для каждого опроса фиксируются две строки:
- `[START] ...` перед запросом
- `[END] ... OK/ERROR` после завершения (успех, ошибка, таймаут)

В логах указываются:
- время с точностью до миллисекунд
- событие (`START`/`END`)
- имя API
- параметры запроса
- результат (`OK` или `ERROR: ...`)

Пример:

```text
14:45:02.123 INFO  PollingLogger - [START] weather {city=Saint Petersburg}
14:45:03.456 INFO  PollingLogger - [END] weather {city=Saint Petersburg} OK
14:45:04.789 INFO  PollingLogger - [START] moex {ticker=SBER}
14:45:05.012 ERROR PollingLogger - [END] moex {ticker=SBER} ERROR: HTTP 500
```

Проверка логов во время работы:

```bash
tail -f app.log
```

## Как устроено (кратко по архитектуре)

- `controller/*` — тонкие REST-контроллеры (без бизнес-логики опроса)
- `service/PollingService` — состояние запуска, валидация, выбор storage/режима
- `scheduler/PollingScheduler` — отдельный компонент управления потоками и расписанием
- `scheduler/PollingTask` — одна задача опроса (START/END, сохранение, перепланирование)
- `sources/*` — реализации источников (`DataSource`)
- `http/HttpClientWrapper` — единая точка HTTP-запросов
- `storage/*` — потокобезопасное сохранение/чтение JSON и CSV
- `config/AppConfig` — бины Spring (в т.ч. `ScheduledThreadPoolExecutor`)

## Важные детали реализации

- Пул потоков создан как Spring Bean (`ScheduledThreadPoolExecutor`) и закрывается при остановке контекста (`destroyMethod="shutdown"`).
- Одновременно выполняется не более `n` задач (ограничение пула).
- Повторный опрос той же задачи планируется через `t` секунд **после завершения** предыдущего опроса.
- Запись в файл потокобезопасная (`synchronized` в storage).
- Контроллеры возвращают `400` для неверных параметров и `409` для повторного запуска.
- HTTP-запросы к внешним API выполняются только в `HttpClientWrapper` (единая точка сетевого доступа).
- Для учебного окружения в `HttpClientWrapper` включён trust-all SSL (обход проверки сертификатов), иначе на некоторых машинах MOEX падает с `PKIX path building failed`. Для продакшена так делать нельзя.
