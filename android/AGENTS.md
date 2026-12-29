# Инструкции для ИИ-агентов (AGENTS.md)

Этот файл содержит контекст и правила для ИИ-агентов, работающих над проектом **Spending Tracker Android**.

## Обзор проекта
- **Цель**: Android-приложение для учета расходов с синхронизацией через Backend.
- **Архитектура**: Clean Architecture (Domain -> Data -> Presentation).
- **Стек**: Kotlin 2.3.21, Jetpack Compose, Room, Ktor, Koin.

## Правила разработки

### 1. Архитектурные слои
- **Domain**: Только чистый Kotlin. Никаких зависимостей от Android, Room или Ktor. Модели данных, интерфейсы репозиториев и UseCases.
- **Data**: Реализация репозиториев. Здесь живут Room Entities, DAOs, Ktor API сервисы и DTOs.
- **Presentation**: Jetpack Compose экраны и ViewModels. Используйте StateFlow для передачи состояния в UI.
- **DI**: Все зависимости должны регистрироваться в `AppModule.kt` через Koin.

### 2. Работа с данными
- Используйте паттерн **Offline-first**: данные сначала запрашиваются из сети, сохраняются в Room, и UI всегда подписывается на Flow из Room.
- Для преобразования данных между слоями используйте мапперы в `util/Mappers.kt`.
- При изменении схемы Room поднимайте `AppDatabase.version` в `data/local/database/AppDatabase.kt` и добавляйте явную `Migration` (как `MIGRATION_4_5` для локальных расходов и статусов синхронизации) в `di/AppModule.kt`. `fallbackToDestructiveMigration(dropAllTables = true)` оставлен только страховкой для неизвестных старых схем MVP; данные пользователя при штатном обновлении сохраняются.

### 3. Конфигурация Gradle
- **Важно**: Проект использует AGP 9.2.0 и Kotlin 2.3.21.
- Не используйте устаревший `kotlinOptions`. Вместо него используйте `compilerOptions` (если поддерживается) или стандартные `compileOptions`.
- Все версии библиотек управляются через `gradle/libs.versions.toml`.

### 4. Чек-лист и планы
- Перед началом работы всегда сверяйтесь с `documentation/history/checklist.md`.
- Детальное описание этапов находится в `documentation/history/detailed_android_plan.md`.

### 5. Совместимость
- В gradle.properties установлен флаг android.disallowKotlinSourceSets=false
  (необходим для совместимости KSP с AGP 9.x)

### 6. Тесты HTTP
- HTTP-сценарии в unit-тестах поднимаются через Ktor `MockEngine` (`io.ktor.client.engine.mock`); зависимость `ktor-client-mock` (`libs.ktor.client.mock`) подключена только в `testImplementation`. Локальный `com.sun.net.httpserver.HttpServer` не используется.
- Вспомогательные функции тестов, которым нужны `suspend`-вызовы (например, `httpError` в `EmailEntryViewModelTest`), объявляются `suspend`-функциями и вызываются из `runTest` напрямую; `runBlocking` внутри `runTest` не используется.

### 7. Секреты и google-services.json
- `android/app/google-services.json` не коммитить: файл указан в `.gitignore`, в CI восстанавливается из секрета репозитория `GOOGLE_SERVICES_JSON`.
- Google API key из ранее закоммиченного файла желательно отозвать или заменить в Google Cloud Console и обновить секрет; подробности — в [`../documentation/history/google-services-key.md`](../documentation/history/google-services-key.md).

## Полезные команды
- Сборка: `./gradlew assembleDebug`
- Тесты: `./gradlew test`
- Сборка и тесты одной командой: `./gradlew assembleDebug test`
- Если `JAVA_HOME` или `ANDROID_HOME` не заданы в окружении, передайте их явно: `JAVA_HOME=<JDK 25> ANDROID_HOME=<Android SDK> ./gradlew assembleDebug test`

## Контекст Backend
- Base URL: `http://10.0.2.2:8081/api/v1/` (для эмулятора).
- Порт: 8081 (порт 8080 занят Postgres).
- Сущности: User, Category, SubCategory, Spending.
- Авторизация: заголовок `X-User-Email` с email пользователя; эндпоинты `/user` его не требуют.
