# Google API key и google-services.json

Файл `android/app/google-services.json` содержит Google API key проекта Firebase `spending-tracker-android-b5e5e` для пакета `spending.tracker.android`. До 27.12.2026 файл лежал в публичном репозитории `Terpsihoransk/spending_tracker`: сначала как `app/google-services.json` в начальном коммите, затем как `android/app/google-services.json` после подключения `android/` через subtree. 20.12.2026 GitHub secret scanning создал алерт №1 (`google_api_key`, `publicly_leaked: true`).

## Что сделано 27.12.2026

- Файл добавлен в `.gitignore` и убран из индекса через `git rm --cached`; локально файл остаётся на диске.
- Android-джоб в `.github/workflows/stand.yml` восстанавливает `android/app/google-services.json` из секрета репозитория `GOOGLE_SERVICES_JSON`. Если секрет не задан, джоб падает с ошибкой.
- История всех ветвей и тега `mvp3` переписана через `git filter-repo`: пути `app/google-services.json` и `android/app/google-services.json` удалены из всех коммитов. Переписанные ветви и тег отправлены force-push.
- Алерт secret scanning №1 закрыт владельцем как `revoked` 27.12.2026.

## Что осталось сделать

- Ключ из старого `google-services.json` желательно отозвать или заменить в Google Cloud Console проекта `spending-tracker-android-b5e5e`. GitHub хранит старые объекты после force-push: старый коммит и файл по-прежнему доступны по прямой ссылке через SHA, а закрытие алерта ключ не отзывает.
- Новый ключ ограничить Android-приложением `spending.tracker.android` (SHA-1 debug- и release-сертификатов) и только нужными API.
- После замены ключа обновить секрет `GOOGLE_SERVICES_JSON` содержимым нового `google-services.json`:

```bash
GH_CONFIG_DIR=/home/kate/.config/gh gh secret set GOOGLE_SERVICES_JSON \
  --repo Terpsihoransk/spending_tracker < android/app/google-services.json
```

Сам файл `google-services.json` в git не добавлять.
