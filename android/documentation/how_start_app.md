## Что сделать перед запуском в эмуляторе

### Шаг 0 - настройка подключения

`android/config.properties` не хранится в git и нужен, только если значения по умолчанию не подходят. Без файла `android/app/build.gradle.kts` подставляет:
- `BASE_URL` — `http://10.0.2.2:8081/api/v1/` (адрес хоста из эмулятора)
- `HTTP_TIMEOUT_MS` — `30000`
- `HTTP_LOGGING_ENABLED` — `false`

Чтобы переопределить значения, создайте `android/config.properties`:

```properties
BASE_URL=http://10.0.2.2:8081/api/v1/
HTTP_TIMEOUT_MS=30000
HTTP_LOGGING_ENABLED=true
```

### Сборка из командной строки

Debug-APK и тесты можно собрать без Android Studio (wrapper `gradlew` исполняемый, `bash` не нужен):

```bash
cd android
./gradlew assembleDebug test
```

Если `JAVA_HOME` или `ANDROID_HOME` не заданы в окружении, передайте их явно: `JAVA_HOME=<JDK 25> ANDROID_HOME=<Android SDK> ./gradlew assembleDebug test`.

### Шаг 1 — Создай эмулятор (если ещё нет)

В правой панели Android Studio найди иконку `Device Manager` (телефон с маленьким Android)
Нажми `Create Virtual Device`
Выбери `Pixel 6` → `Next`
Выбери системный образ `API 34 (VanillaIceCream)` → `Next` → `Finish`

### Шаг 2 — Запусти эмулятор

В `Device Manager` нажми кнопку ▶️ рядом с созданным устройством. Подожди пока загрузится (1-2 минуты).

### Шаг 3 — Запусти приложение

Вверху Android Studio:

В выпадающем списке убедись что выбрано app
Рядом выбери свой эмулятор
Нажми зелёный ▶️ Run

### Шаг 4 — Проверь логи
Внизу откройся вкладка Logcat. В строке фильтра напиши:
`package:spending.tracker.android`
Там будут видны все запросы к бэку и ошибки.

Для мониторинга соединений, фильтруем логи по: `KtorHttpClient`

### Что должно произойти:

Откроется экран входа: заголовок «Spending Tracker», подпись «Введите свой email, чтобы продолжить», поле Email и кнопка «Продолжить»
Вводишь свой email → приложение создаёт пользователя на бэке
Попадаешь на главный экран со списком расходов