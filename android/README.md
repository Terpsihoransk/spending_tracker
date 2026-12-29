# Spending Tracker Android

Приложение для учёта личных расходов.

**Версия**: v0.0.1 (MVP1) - 01.05.2026

![img.png](img.png)

## Архитектура

- **Domain**: Бизнес-логика и модели.
- **Data**: Room (локальный кэш) + Ktor (REST API); расходы сохраняются офлайн-first и выгружаются очередью pending-записей (`SyncManager`, `clientId` для идемпотентности).
- **Presentation**: Jetpack Compose + MVVM; общий баннер состояния связи и синхронизации в `MainActivity`.
- **DI**: Koin.

## Технологии

- **Kotlin**: 2.3.21
- **JDK**: 17
- **Android SDK**: 37
- **Jetpack Compose**: BOM 2026.04.01
- **Room**: 2.8.4
- **Ktor**: 3.4.3
- **Koin**: 4.2.1

## Сборка и тесты

Команды выполняются из каталога `android/`. Wrapper `gradlew` хранится в репозитории с битом исполнения, вызывать его можно напрямую, без `bash`:

```bash
cd android
./gradlew assembleDebug
./gradlew test
./gradlew assembleDebug test
```

Если `JAVA_HOME` или `ANDROID_HOME` не заданы в окружении, передайте их явно: `JAVA_HOME=<JDK 25> ANDROID_HOME=<Android SDK> ./gradlew assembleDebug test`.

Для сборки нужен `app/google-services.json`: файл лежит в `.gitignore` и в git не коммитится, в CI его содержимое приходит из секрета репозитория `GOOGLE_SERVICES_JSON`. Ключ из ранее закоммиченного файла желательно отозвать или заменить в Google Cloud Console — см. [`../documentation/history/google-services-key.md`](../documentation/history/google-services-key.md).

Запуск в эмуляторе описан в [how_start_app.md](documentation/how_start_app.md).

## Модули проекта

| Модуль | Статус | GitHub                    |
|--------|--------|---------------------------|
| `backend` | ✅ Готов | https://github.com/Terpsihoransk/spending_tracker |
| `android` | ✅ Готов | https://github.com/Terpsihoransk/spending-tracker-android (подключён через `git subtree` в `spending_tracker/android/`) |

## Документация

- [Инструкции для агентов](AGENTS.md)
- [Запуск приложения](documentation/how_start_app.md)
- [Спецификация](documentation/api_specification.md)
