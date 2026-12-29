# Spending Tracker

Приложение для учёта личных расходов.

**Версия**: v0.0.1 (MVP1) — 01.01.2026

![img.png](img.png)

## О проекте

**Spending Tracker** — приложение для фиксации личных расходов по категориям и подкатегориям, просмотра сводок и синхронизации данных с облаком. Backend предоставляет REST API поверх PostgreSQL.

- **Backend** (`backend/`) — Java 25 + Spring Boot 4.0.4, REST API, Spring Security, PostgreSQL + Liquibase, логирование в Graylog, метрики Prometheus.
- **Android** (`android/`) — Kotlin, Jetpack Compose, Room, Ktor, Koin.

## Архитектура

```mermaid
graph TD
    Android[Android App<br/>Kotlin + Jetpack Compose] -->|REST API| Backend[Backend<br/>Java 25 + Spring Boot 4.0.4]
    Backend -->|GELF/UDP| Graylog[Graylog]
    Backend -->|/actuator/prometheus| Prometheus[Prometheus] --> Grafana[Grafana]
```

## Модули проекта

| Модуль | Статус | Репозиторий |
|--------|--------|-------------|
| `backend` | ✅ Готов | https://github.com/Terpsihoransk/spending_tracker |
| `android` | ✅ Готов | https://github.com/Terpsihoransk/spending-tracker-android (подключён через `git subtree` в `android/`) |

## Структура репозитория

```
spending_tracker/
├── backend/                    # Java 25 + Spring Boot 4.0.4 (REST API)
│   └── src/
│       ├── main/java/spending/tracker/backend/
│       │   ├── config/         # Security, Web, EmailAuthenticationFilter
│       │   ├── controller/     # REST контроллеры
│       │   ├── dto/            # Request/Response DTO
│       │   ├── entity/         # JPA сущности
│       │   ├── exception/      # Обработка исключений
│       │   ├── filter/         # HttpLoggingFilter (логирование + correlation_id)
│       │   ├── mapper/         # MapStruct мапперы
│       │   ├── model/          # Внутренние модели
│       │   ├── repository/     # Spring Data JPA репозитории
│       │   ├── service/        # Бизнес-логика + data-сервисы
│       │   └── validation/     # Валидация X-User-Email
│       ├── main/resources/
│       │   ├── application.yml
│       │   ├── logback-spring.xml
│       │   └── db/changelog/   # Liquibase миграции
│       └── test/               # H2, профиль test, TestDataUtils
├── android/                    # Kotlin + Jetpack Compose (android-приложение)
│   ├── app/                    # Код приложения (Room, Ktor, Koin)
│   ├── documentation/          # Спецификация API и планы Android
│   ├── gradle/                 # Wrapper и libs.versions.toml
│   └── build.gradle.kts
├── .agents/
│   └── rules/                  # Правила для AI-агентов (testing_rules.md)
├── documentation/              # Спецификация API, планы, история
├── docker-compose.yml          # app, Prometheus, Grafana, node-exporter; Graylog/Mongo/OpenSearch — профиль graylog
├── Dockerfile
├── alert.rules.yml             # Правила алертов Prometheus (память и swap хоста)
├── prometheus.yml              # Конфигурация сбора метрик
└── pom.xml                     # Родительский Maven (модуль backend)
```

## Запуск

### Backend локально

Требуется установленный JDK 25 и PostgreSQL. Параметры подключения задаются переменными окружения:

| Переменная | Описание |
|-----------|----------|
| `DB_HOST`, `DB_PORT`, `DB_NAME` | Подключение к PostgreSQL |
| `DB_USERNAME`, `DB_PASSWORD` | Учётные данные БД |
| `SERVER_PORT`, `SERVER_ADDRESS` | Порт и адрес HTTP-сервера (по умолчанию `8081`) |
| `GRAYLOG_HOST`, `GRAYLOG_PORT` | Отправка логов в Graylog (GELF/UDP) |

```bash
# Сборка
mvn clean install

# Запуск backend
cd backend && mvn spring-boot:run
```

Swagger UI: `http://localhost:8081/swagger-ui/index.html`

### Через Docker Compose

```bash
# Собрать jar
mvn clean package

# Поднять инфраструктуру и приложение
docker-compose up -d --build

# Остановить
docker-compose down
```

`docker-compose.yml` поднимает `app`, `prometheus`, `grafana` и `node-exporter`. `graylog`, `mongo` и `opensearch` включаются профилем `graylog` (`docker compose --profile graylog up -d`); по умолчанию они отключены и `LOGSTASH_ENABLED=false`. Секреты и параметры подключения хранятся в `.env`.

### Тесты

```bash
cd backend && mvn test
```

Тесты используют H2 in-memory и профиль `test`. Обязательные правила оформления тестов — в [`.agents/rules/testing_rules.md`](.agents/rules/testing_rules.md).

### Android

Wrapper `android/gradlew` хранится в репозитории с битом исполнения, `bash` не нужен. Если `JAVA_HOME` или `ANDROID_HOME` не заданы в окружении, передайте их явно:

```bash
cd android
./gradlew assembleDebug test
```

Для сборки нужен `android/app/google-services.json` (Firebase). В git он не хранится и указан в `.gitignore`, CI восстанавливает его из секрета репозитория `GOOGLE_SERVICES_JSON`. Ключ из ранее закоммиченного файла желательно отозвать или заменить в Google Cloud Console — подробности в [`documentation/history/google-services-key.md`](documentation/history/google-services-key.md).

Новые расходы сохраняются офлайн-first: запись сразу попадает в Room и отправляется на бэкенд фоновой синхронизацией (`clientId` защищает от дублей, `SyncManager` + периодический `WorkManager` доставляют очередь после выгрузки процесса, а после force-stop — при следующем запуске приложения), отклонённые сервером записи (`ERROR`) показывают причину и кнопку «Повторить», а общий баннер показывает «Нет связи с сервером» / «Данные синхронизируются». Долгое нажатие на карточку расхода открывает диалог подтверждения удаления (как и кнопка «Удалить» в шите редактирования), ошибки экранов показываются в snackbar из строковых ресурсов (`strings.xml`). Запуск в эмуляторе и сценарий офлайн-синхронизации — в [`android/documentation/how_start_app.md`](android/documentation/how_start_app.md), команды и правила Android — в [`android/AGENTS.md`](android/AGENTS.md).

### Миграции БД

При старте приложения миграции применяет Liquibase: автоконфигурация приходит из `spring-boot-starter-liquibase`, в `application.yml` включены `spring.liquibase.enabled: true` и `change-log: classpath:db/changelog/db.changelog-master.xml`. Применённые changeset хранятся в таблице `DATABASECHANGELOG`.

В `backend/pom.xml` подключён стартер `spring-boot-starter-liquibase`, прямой зависимости `liquibase-core` нет: `liquibase-core` 5.0.2 приходит транзитивно через `spring-boot-liquibase` 4.0.4.

Changelog — `backend/src/main/resources/db/changelog/db.changelog-master.xml`, файлы лежат в `mvp1/`: V1–V4 создают таблицы `users`, `categories`, `subcategories`, `spendings`, V5 удаляет колонку `users.google_sheets_id` (если колонки нет — changeset помечается `MARK_RAN`), V6 двумя changeset'ами добавляет `spendings.client_id` и уникальный индекс `idx_spendings_user_client_id` по `(user_id, client_id)` для идемпотентной повторной отправки офлайн-расходов (у первого changeset `validCheckSum` прежней объединённой версии, у второго своя `preConditions` с `not(indexExists)` и `MARK_RAN`). В V1–V4 `createSequence` идёт перед `addDefaultValue` и добавлены `validCheckSum` старых контрольных сумм, чтобы существующие записи в `DATABASECHANGELOG` проходили валидацию.

В тестах Liquibase отключён (`application-test.yml`), схему создаёт Hibernate в H2 in-memory (`ddl-auto: create-drop`). Поле `Spending.clientId` объявлено как `@Column(name = "client_id", length = 64)` — Hibernate `ddl-auto=update` держит длину колонки 64, как в V6; это проверяет `SpendingSchemaTest`.

## Технологии

| Компонент | Версия / примечание |
|-----------|---------------------|
| Java | 25 |
| Spring Boot | 4.0.4 |
| Spring Security / OAuth2 | — |
| Lombok | 1.18.44 |
| MapStruct | 1.6.3 |
| SpringDoc OpenAPI | 3.0.3 |
| PostgreSQL | продакшн-БД |
| Liquibase | 5.0.2 (`spring-boot-starter-liquibase`, миграции при старте) |
| H2 Database | только тесты |
| Actuator + Micrometer Prometheus | метрики |
| logstash-logback-encoder | 9.0 (структурный JSON + маскирование) |
| logback-gelf | 6.1.2 (GELF/UDP транспорт в Graylog) |
| java-dotenv | 5.2.2 |

## API Спецификация

Полная спецификация REST API (контроллеры, методы, DTO, примеры запросов/ответов) описана в файле [`documentation/api_specification.md`](documentation/api_specification.md).

Краткий обзор эндпоинтов:

| Модуль | Метод | Эндпоинт | Описание |
|--------|-------|----------|----------|
| User | POST | `/api/v1/user` | Создать или получить пользователя по email |
| User | GET | `/api/v1/user` | Получить всех пользователей |
| Category | GET | `/api/v1/categories` | Получить категории пользователя |
| Category | GET | `/api/v1/categories/{id}` | Получить категорию по id |
| Category | POST | `/api/v1/categories` | Создать категорию |
| Category | PUT | `/api/v1/categories/{id}` | Обновить категорию |
| Category | DELETE | `/api/v1/categories/{id}` | Удалить категорию |
| SubCategory | GET | `/api/v1/subcategories?categoryId={id}` | Получить подкатегории категории |
| SubCategory | POST | `/api/v1/subcategories` | Создать подкатегорию |
| SubCategory | PUT | `/api/v1/subcategories/{id}` | Обновить подкатегорию |
| SubCategory | DELETE | `/api/v1/subcategories/{id}` | Удалить подкатегорию |
| Spending | GET | `/api/v1/spending` | Получить расходы |
| Spending | GET | `/api/v1/spending/{id}` | Получить расход по id |
| Spending | POST | `/api/v1/spending` | Создать расход (повтор с тем же `clientId` возвращает существующую запись) |
| Spending | PUT | `/api/v1/spending/{id}` | Обновить расход |
| Spending | DELETE | `/api/v1/spending/{id}` | Удалить расход |

Все запросы, кроме `POST /api/v1/user`, требуют заголовок `X-User-Email`.
Swagger UI: `http://localhost:8081/swagger-ui/index.html`

## Логирование и мониторинг

- **Graylog** — структурные JSON-логи через GELF/UDP (профиль `graylog`, по умолчанию отключён; `LOGSTASH_ENABLED=false`). HTTP-запросы логируются фильтром `HttpLoggingFilter` с `correlation_id` и заголовком `X-Correlation-Id`. Sensitive-данные (`authorization`, `password`, `token`, JWT) маскируются на уровне энкодера. Подробности — [`documentation/history/graylog.md`](documentation/history/graylog.md).
- **Prometheus / Grafana** — метрики доступны по `/actuator/prometheus`, сбор настраивается в [`prometheus.yml`](prometheus.yml). В [`alert.rules.yml`](alert.rules.yml) описаны алерты по памяти и swap хоста: `HostMemoryAvailableLow` (меньше 2 GiB `MemAvailable` в течение минуты), `HostMemoryAvailableCritical` (меньше 1 GiB в течение 30 секунд) и `HostSwapFreeLow` (меньше 0,5 GiB свободного swap в течение минуты). Alertmanager не настроен, алерты видны в Prometheus UI и API.
- **Actuator** — эндпоинты `health`, `info`, `prometheus`, `metrics`.

## Общие коды ошибок

| Код | Описание |
|-----|----------|
| `400` | Bad Request — ошибки валидации входных данных |
| `404` | Not Found — ресурс не найден; в теле ответа `error = CATEGORY_NOT_FOUND` для отсутствующей категории расхода, `RESOURCE_NOT_FOUND` для остальных ресурсов |
| `409` | Conflict — дублирование имени или нарушение ограничений (категория/подкатегория используется) |

## Разработка

Ветки создаются от `master` с ID задачи YouTrack в имени: `feature/SPT-12-...`, `fix/SPT-34-...`, `docs/SPT-40-...`. Заголовок pull request — `<ID задачи> <название задачи из YouTrack>` без двоеточия после ID, например `SPT-2 Исправить падение при сохранении расхода`. Коммиты — Conventional Commits на английском. Подробнее — в [`AGENTS.md`](AGENTS.md).

## Документация

| Документ | Описание |
|----------|----------|
| [`AGENTS.md`](AGENTS.md) | Структура проекта, архитектура и соглашения для AI-агентов |
| [`documentation/api_specification.md`](documentation/api_specification.md) | Полная спецификация REST API |
| [`.agents/rules/testing_rules.md`](.agents/rules/testing_rules.md) | Обязательные правила написания тестов |
| [`documentation/history/graylog.md`](documentation/history/graylog.md) | Логирование и интеграция с Graylog |
| [`documentation/history/google-services-key.md`](documentation/history/google-services-key.md) | Google API key, `google-services.json` и его ротация |
| [`documentation/history/global_plan.md`](documentation/history/global_plan.md) | Глобальный план разработки |
| [`documentation/plan/mvp_plan_back.md`](documentation/plan/mvp_plan_back.md) | Планы по релизам backend |