# AGENTS.md — Spending Tracker

Документ для AI-агентов. Здесь описана структура проекта, архитектура и ключевые соглашения.

---

## Описание проекта

**Spending Tracker** — приложение для учёта личных расходов.

- **Версия**: v0.0.1
- **Стадия**: MVP1
- **Назначение**: Мобильное приложение (Android) для фиксации расходов по категориям, просмотра сводок и синхронизации данных с облаком через REST API backend.

---

## Архитектура

```mermaid
graph TD
    Android[Android App<br/>Kotlin + Jetpack Compose] -->|REST API| Backend[Backend<br/>Java 25 + Spring Boot 4.0.4]
    Backend -->|GELF/UDP| Graylog[Graylog]
    Backend -->|/actuator/prometheus| Prometheus[Prometheus] --> Grafana[Grafana]
```

### Backend (`backend/`)

Java 25 + Spring Boot 4.0.4, REST API, Spring Security, OAuth 2.0, JPA, PostgreSQL + Liquibase, Maven.

**Структура пакетов** (`spending.tracker.backend`):
- `config/` — конфигурация (Security, Web, EmailAuthenticationFilter)
- `controller/` — REST контроллеры (User, Category, SubCategory, Spending, Root)
- `dto/` — Request/Response DTOs
- `entity/` — JPA сущности (User, Category, SubCategory, Spending)
- `exception/` — обработка исключений
  - `handler/GlobalExceptionHandler.java` — единая точка обработки
  - `type/` — типы исключений
- `filter/` — `HttpLoggingFilter` (HTTP-логирование, correlation_id)
- `mapper/` — MapStruct мапперы (User, Category, SubCategory, Spending)
- `model/` — внутренние модели
- `repository/` — Spring Data JPA репозитории
- `service/` — бизнес-логика
  - `data/` — Data Services (доступ к данным)
- `validation/` — валидация email через header (`ValidEmailHeader`, `ValidEmailHeaderArgumentResolver`)

**Аутентификация**: email передаётся в заголовке `X-User-Email`, валидируется через `@ValidEmailHeader`

`POST /api/v1/spending` принимает опциональные `clientId` (до 64 символов, `@Size(max = 64)`) и `date`. Повторный `POST` с тем же `clientId` того же пользователя возвращает уже созданную запись вместо дубля, включая гонку двух одновременных запросов (`DataIntegrityViolationException` по уникальному индексу ловится и возвращает существующую запись); `date` позволяет офлайн-клиенту передать дату расхода (без него ставится текущая дата сервера).

**API Endpoints** (Swagger: `http://localhost:8081/swagger-ui/index.html`):

| Модуль | Base URL | Описание |
|--------|----------|----------|
| User | `/api/v1/user` | Управление пользователями |
| Category | `/api/v1/categories` | Категории расходов |
| SubCategory | `/api/v1/subcategories` | Подкатегории |
| Spending | `/api/v1/spending` | Расходы |

### Frontend (Android) (`android/`)

Kotlin + Jetpack Compose + Room (SQLite) + Ktor + Koin, Clean Architecture (Domain → Data → Presentation).
Подключён в `android/` через `git subtree` из https://github.com/Terpsihoransk/spending-tracker-android (ветка `master`).
Правила разработки Android — в [`android/AGENTS.md`](android/AGENTS.md).

Расходы сохраняются офлайн-first: `addSpending` пишет запись в Room со статусом `PENDING` и сразу возвращает результат, а фоновая отправка (`SyncManager` + `SpendingRepositoryImpl.syncPendingSpendings`) шлёт `POST /api/v1/spending` с `clientId`; серверный `id` и `syncStatus = SYNCED` проставляются после ответа. Room версии 5 (`localId`, `remoteId`, `clientId`, `syncStatus`, `lastError`, явная `MIGRATION_4_5`), обновление списка с сервера не удаляет и не перетирает несинхронизированные записи. Автосинхронизация запускается при старте приложения, при появлении сети (`ACCESS_NETWORK_STATE`, `ConnectivityManager.NetworkCallback`), по таймауту 30 с, пока сервер недоступен или есть pending-записи, и периодическим `WorkManager` (`NetworkType.CONNECTED`, каждые 15 мин) для доставки очереди, когда процесса приложения уже нет (свайп из недавних или выгрузка процесса); после принудительной остановки (`force-stop`) Android снимает задания `WorkManager`, и доставка произойдёт при следующем запуске приложения. Недоступность сервера — только сетевые сбои (`IOException`, таймауты), запросы ограничены 30 с (`HTTP_TIMEOUT_MS`); ответ 4xx/5xx или несетевой сбой помечает запись `ERROR` с короткой человекочитаемой причиной (`lastError`, технический текст ошибки — только в `Log.w`) и не повторяется автоматически — в карточке показывается причина и кнопка «Повторить». Пока связь не подтверждена, карточка остаётся «Не синхронизировано» и не показывает «Синхронизируется…» одновременно с баннером недоступности. Общий баннер в `MainActivity` показывает «Нет связи с сервером» (приоритетнее) / «Данные синхронизируются» (только после подтверждённой связи); его live region-узел всегда смонтирован и имеет ненулевую высоту для TalkBack. Долгое нажатие на карточку расхода открывает диалог подтверждения удаления (то же подтверждение — у кнопки «Удалить» в шите редактирования); ошибки экранов показываются snackbar из строковых ресурсов `strings.xml`, а `errorMessageRes` захватывается в локальное состояние с ключом показанного сообщения и сбрасывается сразу через `clearError()`, не дожидаясь закрытия snackbar, чтобы ошибка не повторялась при пересоздании композиции; повторная ошибка с тем же текстом получает новый ключ и показывается снова, а незавершённое сообщение переживает поворот экрана (`rememberSaveable`); `AppNavHost` выбирает стартовый экран после первого значения сессии и запоминает его (`rememberSaveable`), поэтому поворот сохраняет текущую вкладку и snackbar на «Категориях»/«Профиле». Список вкладок `Destination.bottomBarItems` инициализируется лениво (`by lazy`), чтобы холодный старт с сохранённой сессией не падал в `BottomBar`; в форме редактирования дату расхода можно выбрать через `DatePicker`, для нового расхода её подставляет сервер. Подробнее — в [`android/documentation/how_start_app.md`](android/documentation/how_start_app.md).

Синхронизация с исходным репозиторием:

```bash
git subtree pull --prefix=android https://github.com/Terpsihoransk/spending-tracker-android.git master
```

### Инфраструктура

- `docker-compose.yml` — сервисы `app`, `prometheus`, `grafana`, `node-exporter`; `graylog`, `mongo`, `opensearch` включаются профилем `graylog` и по умолчанию отключены (`LOGSTASH_ENABLED=false`).
- `Dockerfile` — сборка образа приложения (jar).
- `prometheus.yml` — конфигурация сбора метрик (app, postgres/node exporters); `alert.rules.yml` — правила алертов по памяти и swap хоста (подключены в `prometheus.yml`, Alertmanager не настроен).
- `.env` — переменные окружения (БД, порты, секреты Graylog).

---

## Модель данных

### Entities

```mermaid
erDiagram
    USER {
        Long id PK
        String email UK
    }
    CATEGORY {
        Long id PK
        String name UK
        Long user_id FK
    }
    SUBCATEGORY {
        Long id PK
        String name UK
        Long category_id FK
    }
    SPENDING {
        Long id PK
        BigDecimal amount
        Long category_id FK
        Long subcategory_id FK
        LocalDate date
        String description
        String client_id
        Long user_id FK
    }

    USER ||--o{ CATEGORY : ""
    CATEGORY ||--o{ SUBCATEGORY : ""
    USER ||--o{ SPENDING : ""
    CATEGORY ||--o{ SPENDING : ""
    SUBCATEGORY ||--o{ SPENDING : ""
```

### Категории расходов (по умолчанию)

Продукты, еда, доставки | Авто и транспорт | Кредиты | Я | Услуги | Сигареты | Образование | Вредности | Кафе и рестораны, развлечения | Кошка | Квартира и обязательные платежи | Дом и уют | Работа, корпоративы | Подарки | Подписки | Вклад | Семья | Иное

### Категории доходов (по умолчанию)

Кешбеки | Налоговый вычет | Иные доходы | Зарплата

---

## Технологии

### Backend

| Компонент | Версия / примечание |
|-----------|---------------------|
| Java | 25 |
| Spring Boot | 4.0.4 |
| Lombok | 1.18.44 |
| MapStruct | 1.6.3 |
| SpringDoc OpenAPI | 3.0.3 |
| PostgreSQL | — (продакшн-БД) |
| Liquibase | 5.0.2 (`spring-boot-starter-liquibase`, миграции при старте) |
| H2 Database | — (только тесты) |
| Actuator + Micrometer Prometheus | — |
| logstash-logback-encoder | 9.0 |
| logback-gelf | 6.1.2 |
| java-dotenv | 5.2.2 |

### Сборка и запуск

```bash
# Сборка
mvn clean install

# Запуск backend
cd backend && mvn spring-boot:run

# Запуск тестов
cd backend && mvn test

# Запуск в Docker
mvn clean package
docker-compose up -d --build
```

---

## Ключевые соглашения

### Ветки, коммиты и pull request

- Ветка создаётся от `master`; в имени после префикса указывается ID задачи из YouTrack (`idReadable`): `feature/SPT-12-...`, `fix/SPT-34-...`, `docs/SPT-40-...`, `chore/SPT-42-...`.
- Заголовок PR: `<ID задачи> <название задачи из YouTrack>` без двоеточия после ID, например `SPT-2 Исправить падение при сохранении расхода`.
- Коммиты: Conventional Commits на английском, повелительное наклонение, первая строка до 72 символов.
- В PR добавляется ссылка на задачу YouTrack; после push проверь, что PR открыт.

### Паттерн Service Layer

```
Controller -> Service -> DataService -> Repository
                |
                v
             Mapper (MapStruct)
```

1. **Controller** — обработка HTTP, валидация, документация OpenAPI
2. **Service** — бизнес-логика, маппинг DTO -> Model
3. **DataService** — доступ к данным (find/save/update/delete)
4. **Mapper** — преобразование между слоями

### База данных и миграции

- Продакшн-БД — PostgreSQL; параметры подключения берутся из переменных окружения (`DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`).
- Миграции — Liquibase через `spring-boot-starter-liquibase`: автоконфигурация Spring Boot 4 запускает changelog при старте (`spring.liquibase.enabled: true` в `application.yml`), применённые changeset хранятся в таблице `DATABASECHANGELOG`. В `backend/pom.xml` указан стартер, прямой зависимости `liquibase-core` нет: `liquibase-core` 5.0.2 приходит транзитивно через `spring-boot-liquibase` 4.0.4.
- Changelog: `backend/src/main/resources/db/changelog/db.changelog-master.xml` (изменения в `db/changelog/mvp1/`). V1–V4 создают таблицы, в них `createSequence` стоит перед `addDefaultValue` и добавлены `validCheckSum` старых контрольных сумм; V5 (`V5__drop_google_sheets_id_column.xml`) удаляет `users.google_sheets_id`, а если колонки нет — помечается `MARK_RAN`; V6 (`V6__add_spending_client_id.xml`) двумя changeset'ами добавляет `spendings.client_id` и уникальный индекс `idx_spendings_user_client_id` по `(user_id, client_id)` для идемпотентного создания офлайн-расходов; у первого changeset указан `validCheckSum` прежней объединённой версии, у второго своя `preConditions` с `not(indexExists)` и `MARK_RAN`, чтобы индекс создавался и при уже существующей колонке.
- В тестах Liquibase отключён, используется H2 in-memory (`application-test.yml`, `ddl-auto: create-drop`).
- Поле `Spending.clientId` размечено `@Column(name = "client_id", length = 64)`, поэтому Hibernate `ddl-auto=update` не расширяет колонку V6 (`varchar(64)`) до `varchar(255)`; длину колонки в H2 проверяет `SpendingSchemaTest`.

### Логирование и мониторинг

- Конфигурация Logback: `backend/src/main/resources/logback-spring.xml`.
- HTTP-логирование — `filter/HttpLoggingFilter`: генерация `correlation_id`, заголовок `X-Correlation-Id`, тела запросов/ответов только на DEBUG (обрезка до 500 символов).
- Логи отправляются в Graylog через GELF/UDP (`logback-gelf`) в структурированном JSON (`logstash-logback-encoder`), если Graylog включён профилем `graylog`; по умолчанию в compose `LOGSTASH_ENABLED=false`. Sensitive-данные (`authorization`, `password`, `token`, JWT) маскируются энкодером.
- Профили Logback: `default` — console + Graylog; `test` — только console (без Graylog).
- Метрики — Actuator (`/actuator/prometheus`), сбор в Prometheus, визуализация в Grafana; алерты по памяти и swap хоста — `alert.rules.yml` (видны в Prometheus UI/API, Alertmanager не настроен).
- Подробности: [`documentation/history/graylog.md`](documentation/history/graylog.md).

### Обработка ошибок

Все исключения обрабатываются в `GlobalExceptionHandler`. Типы исключений в `exception/type/`:

- `ResourceNotFoundException` — ресурс не найден (404); в ответе `error = CATEGORY_NOT_FOUND` для отсутствующей категории расхода, иначе `RESOURCE_NOT_FOUND`
- `DuplicateEntityException` — дублирование (409)
- `DuplicateCategoryException` / `DuplicateSubCategoryException`
- `CategoryInUseException` / `SubCategoryInUseException` — удаление связанных сущностей
- `ForeignKeyException` — нарушение foreign key
- `InvalidEmailException` — некорректный email

### Секреты и google-services.json

`android/app/google-services.json` не коммитится: он в `.gitignore`, а CI (`.github/workflows/stand.yml`) восстанавливает файл из секрета репозитория `GOOGLE_SERVICES_JSON`. Google API key из ранее закоммиченного файла желательно отозвать или заменить в Google Cloud Console и обновить секрет; подробности и история инцидента — в [`documentation/history/google-services-key.md`](documentation/history/google-services-key.md).

### Тесты

Обязательные правила оформления тестов вынесены в [`.agents/rules/testing_rules.md`](.agents/rules/testing_rules.md). Кратко:

- Модификатор доступа класса указывается явно: `public class LogbackMaskingTest { ... }`, а не `class LogbackMaskingTest { ... }`.
- Первый элемент коллекции берётся через `.getFirst()`, а не `.get(0)` (последний — `.getLast()`).
- Интеграционные тесты наследуются от `BaseSpringBootTest` (профиль `test`, H2 in-memory).
- Тестовые данные создаются через `TestDataUtils`.
- `@DisplayName` — на русском языке.

---

## Планы разработки

| План | Файл | Описание |
|------|------|----------|
| Глобальный | [`documentation/history/global_plan.md`](documentation/history/global_plan.md) | Общий план разработки |
| Android | [`documentation/history/android_kotlin_plan.md`](documentation/history/android_kotlin_plan.md) | Создание Android-приложения |
| Backend MVP | [`documentation/plan/mvp_plan_back.md`](documentation/plan/mvp_plan_back.md) | Планы релизов backend |
| Android чек-лист | [`android/documentation/history/checklist.md`](android/documentation/history/checklist.md) | Чек-лист разработки Android |
| Android детальный план | [`android/documentation/history/detailed_android_plan.md`](android/documentation/history/detailed_android_plan.md) | Этапы разработки Android |
| Android MVP | [`android/documentation/plan/mvp_plan.md`](android/documentation/plan/mvp_plan.md) | План и замечания MVP Android |

---

## Полезные ссылки

- Swagger UI: `http://localhost:8081/swagger-ui/index.html`
- Actuator health: `http://localhost:8081/actuator/health`
- Prometheus metrics: `http://localhost:8081/actuator/prometheus`
- Graylog UI: `http://localhost:9000`
- Prometheus UI: `http://127.0.0.1:9090`
- Grafana UI: `http://127.0.0.1:3000`
- API спецификация: [`documentation/api_specification.md`](documentation/api_specification.md)
- Правила тестов: [`.agents/rules/testing_rules.md`](.agents/rules/testing_rules.md)