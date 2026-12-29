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
- Используйте паттерн **Offline-first**: UI всегда подписывается на Flow из Room; `refreshSpendings` подтягивает список с сервера, а новые расходы сохраняются локально со статусом `PENDING` и уходят на `/api/v1/spending` фоновой синхронизацией. Обновление с сервера не удаляет и не перетирает несинхронизированные записи.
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
- В `EmailEntryViewModelTest` корутины ViewModel гоняются на `StandardTestDispatcher` (`runTest(testDispatcher)` и `advanceUntilIdle()`): это убирает разовое падение с `UnsupportedOperationException` в `UnconfinedTestDispatcher` и делает тест детерминированным.
- Compose UI-тесты используют `androidx.compose.ui.test.junit4.v2.createComposeRule`; устаревший `junit4.createComposeRule` не подключается, чтобы не давать предупреждение о deprecation в выводе `./gradlew test`.

### 7. Секреты и google-services.json
- `android/app/google-services.json` не коммитить: файл указан в `.gitignore`, в CI восстанавливается из секрета репозитория `GOOGLE_SERVICES_JSON`.
- Google API key из ранее закоммиченного файла желательно отозвать или заменить в Google Cloud Console и обновить секрет; подробности — в [`../documentation/history/google-services-key.md`](../documentation/history/google-services-key.md).

### 8. Офлайн-синхронизация расходов
- `SpendingEntity` — Room v5: `localId` (автоинкрементный PK для UI), `remoteId` (серверный id, nullable), `clientId` (UUID для идемпотентного `POST`), `syncStatus` (`PENDING` / `SYNCING` / `SYNCED` / `ERROR`), `lastError`. Для новых записей `addSpending` сразу сохраняет `PENDING` и возвращает успех, отправка идёт в фоне.
- `SpendingRepositoryImpl.syncPendingSpendings` отправляет записи по одной (`POST /api/v1/spending` с `clientId` и `date`), после ответа заменяет локальную запись серверной (`replaceWithSynced` сохраняет `localId` и проставляет `SYNCED`). Недоступность сервера — только `IOException`/таймауты: запись остаётся `PENDING`, `serverReachable = false`. Ответ 4xx/5xx и любой несетевой сбой (ошибка сериализации и т.п.) помечают запись `ERROR` с короткой человекочитаемой причиной в `lastError` (`e.message` остаётся только в `Log.w`), `serverReachable = true`, очередь продолжается; в автоочередь `ERROR` не входит и по таймеру не повторяется — только вручную (`retrySpending`/кнопка «Повторить» в карточке). Пока `serverReachable == false`, запись перед `POST` не переводится в `SYNCING` — карточка остаётся «Не синхронизировано». Таймаут запроса равен `HTTP_TIMEOUT_MS` (30 с).
- `SyncManager` запускается в `SpendingTrackerApp`: `refresh` при старте и смене пользователя, по `ConnectivityManager.NetworkCallback.onAvailable` и каждые 30 с, пока сервер недоступен или есть pending-записи (`PENDING`/`SYNCING`). Дополнительно `SyncWorker` под WorkManager (`PeriodicWorkRequest`, 15 мин, `NetworkType.CONNECTED`, `ExistingPeriodicWorkPolicy.KEEP`) дотягивает очередь, когда процесса приложения уже нет (свайп из недавних или выгрузка процесса). После принудительной остановки (`force-stop`) Android снимает задания `WorkManager`, поэтому очередь уходит при следующем запуске приложения (`SyncManager.refresh` на старте и перепланирование worker). `SyncStatusStore` хранит общее состояние, `SyncStatusViewModel` отдаёт `NONE`/`OFFLINE`/`SYNCING`: `OFFLINE` приоритетнее, `SYNCING` только при подтверждённой связи (`serverReachable == true`); `SyncStatusBanner` в `MainActivity` показывает «Нет связи с сервером» / «Данные синхронизируются»; live region-узел всегда смонтирован и имеет ненулевую высоту (1 dp) даже при `NONE`, меняет `contentDescription` для TalkBack. Подписи статусов в `SpendingCard` используют отдельные контрастные цвета (`SyncStatusPending`/`SyncStatusSyncing`/`SyncStatusError`, >= 4.5:1 на `SurfaceDark`), длинное нажатие на карточку (`combinedClickable` с `onLongClickLabel = R.string.spending_delete_action` — «Удалить расход» для TalkBack) открывает общий диалог подтверждения `DeleteSpendingDialog` (`presentation/components/SpendingComponents.kt`); тот же диалог показывает кнопка «Удалить» в `AddSpendingSheet`; после подтверждения синхронизированная запись удаляется и на сервере (`DELETE`). Нужны разрешения `INTERNET` и `ACCESS_NETWORK_STATE`.
- Пользовательские сообщения экранов — строковые ресурсы `R.string.error_*` (`error_no_connection` для `IOException`, иначе контекстный `error_*`): `CategoriesScreen`, `SpendingsScreen` и `ProfileScreen` показывают `errorMessageRes` в `SnackbarHost` через общий `ErrorSnackbarEffect` (`presentation/components/ErrorSnackbarEffect.kt`): экран захватывает ресурс вместе с ключом показанного сообщения и сразу вызывает `clearError()`, не дожидаясь закрытия snackbar, поэтому при пересоздании композиции ошибка не повторяется, а новая ошибка с тем же текстом получает новый ключ и показывается заново; `pendingRes`/`pendingKey` хранятся в `rememberSaveable`, поэтому snackbar переживает поворот на всех вкладках; `AppNavHost` выбирает стартовый экран после первого значения сессии и запоминает его (`rememberSaveable`), поэтому поворот сохраняет текущую вкладку. `AddSpendingSheet` и `EmailEntryScreen` используют строковые ресурсы `R.string.error_*` для сообщений об ошибках. Подписи и `contentDescription` экранов `CategoriesScreen`, `SpendingsScreen`, `ProfileScreen`, `SpendingCard`, `AddSpendingFab`, `AddSpendingSheet` (включая диалоги категории/подкатегории и выбора даты) и диалога `DeleteSpendingDialog` вынесены в `strings.xml`; дубликаты строк из SPT-20 удалены — переиспользуются общие `action_delete`, `dialog_cancel`, `dialog_save`, `dialog_ok`, `dialog_name_label`, `action_add`, `action_saving` (текст «Нет связи с сервером» используется из общего `error_no_connection`). В форме редактирования `AddSpendingViewModel.preloadSpending` подгружает подкатегории категории расхода через `refreshSubCategories`, поэтому выбранная подкатегория видна в поле и списке сразу после открытия. В режиме редактирования дату расхода можно выбрать через `DatePicker`; для нового расхода дату по умолчанию подставляет сервер. Ошибки API разбираются в `ApiErrorException` общим `HttpResponse.throwIfApiError()` в `Apis.kt` (статус и структурированный `errorCode` из `ApiErrorResponse`) — его используют `createSpending`, `updateSpending`, `SpendingApi.deleteSpending`, `deleteCategory` и `deleteSubCategory`. `CategoriesViewModel` определяет конфликт при удалении по `ApiErrorException.status == 409`, а не по тексту сообщения. `SpendingRepositoryImpl` получает строки через `StringProvider` (зарегистрирован в `AppModule.kt`) без прямой зависимости от `Context`. Общий маппер ошибок в `@StringRes` — `Throwable.toUserMessageRes` в `presentation/ErrorMessageMapper.kt`. UI-тесты на Compose (Robolectric): `SpendingsScreenTest` (snackbar ошибки и немедленный сброс, подтверждение/отмена удаления, метка долгого нажатия), `AddSpendingSheetTest` (подтверждение и успешное удаление в шите), `ErrorSnackbarEffectTest` (повторная ошибка с тем же ресурсом, показ после восстановления состояния), `SyncStatusBannerTest` (live region, ненулевые bounds при `NONE`). Причины `lastError` в карточке выбираются по коду ответа: `error = CATEGORY_NOT_FOUND` — «Категория удалена или недоступна», остальные 4xx — «Сервер отклонил расход», 5xx — «Ошибка ответа сервера», сетевые сбои — `PENDING` с «Нет связи с сервером».
- `SpendingDao.syncForUser` удаляет только отсутствующие на сервере `SYNCED`-записи с `remoteId`; локальные `PENDING`/`SYNCING`/`ERROR` не удаляются и не перетираются ответом сервера. Повторный `POST` с тем же `clientId` на бэкенде возвращает существующую запись (уникальный индекс `user_id` + `client_id`, Liquibase V6), включительно при гонке двух POST (`DataIntegrityViolationException`).

### 9. Навигация
- `Destination.bottomBarItems` инициализируется лениво (`by lazy`). При холодном старте с сохранённой сессией первым берётся `Destination.Spendings.route`, и eager-список в `companion` при инициализации `Destination` получал `null` вместо `Spendings`, из-за чего `BottomBar` падал с NPE; ленивый список разрывает цикл инициализации классов.
- `DestinationTest` выглядит как проблемный сценарий: сначала читает `Destination.Spendings.route`, затем проверяет, что в `bottomBarItems` нет `null` и порядок `spendings` → `categories` → `summary` → `profile` сохранён.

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
