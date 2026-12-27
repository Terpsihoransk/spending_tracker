# Временный стенд Spending Tracker

Пилот универсальной схемы стендов: backend + PostgreSQL в Docker Compose, отдельный compose-проект на каждый стенд, публикация только на `127.0.0.1`, автоматическое удаление по TTL.

## Состав

- `stand/compose.yml` — `app` (Spring Boot) + `db` (PostgreSQL 19) с healthcheck и лимитами памяти.
- `stand/Dockerfile` — образ приложения из готового jar `backend/target/spending-tracker-backend-0.0.1-SNAPSHOT.jar`; секреты и `.env` в образ не копируются.
- `stand/smoke.sh` — проверка API: пользователь, категория, подкатегория, расход и чтение списков.

## Запуск

Перед сборкой образа нужен свежий jar (обычно его собирает CI/GitHub; локально — один раз вручную):

```bash
cd /home/kate/Yandex.Disk/OpenCode_share/spending_tracker
bash -lc 'mvn -q -pl backend package -DskipTests'
```

Управление стендом на kate-server:

```bash
standctl up spending_tracker --ttl 14400
standctl smoke spending_tracker
standctl status spending_tracker
standctl logs spending_tracker 100
standctl down spending_tracker
standctl list
standctl gc
```

`standctl` — общий скрипт `/home/kate/Yandex.Disk/OpenCode_share/server-ops/scripts/standctl` (симлинк `/home/kate/.local/bin/standctl`).

Стенд получает свободный порт начиная с `18080`, отдельный compose-проект `stand-<имя>`, отдельную БД и сгенерированный пароль. По истечении TTL стенд удаляется командой `standctl gc` (в будущем — таймером systemd).

## Приёмка API

После `standctl up` доступны:

- `http://127.0.0.1:<port>/` — корневой ответ API;
- `http://127.0.0.1:<port>/swagger-ui/index.html` — Swagger UI;
- `http://127.0.0.1:<port>/actuator/health` — healthcheck;
- `http://127.0.0.1:<port>/api/v1/` — REST API.

`standctl smoke spending_tracker` создаёт тестового пользователя и проверяет все основные слои.

## GitHub Actions

`.github/workflows/stand.yml` (Stand CI) содержит четыре job-а:

- `backend` — `mvn -B clean verify` на JDK 25, артефакт `backend-jar`;
- `android` — `./gradlew assembleDebug test` на JDK 25 + Android SDK 37, артефакт `android-debug-apk`;
- `stand-image` — на push в `master`/`workflow_dispatch` собирает `stand/Dockerfile` и пушит образ в GHCR `ghcr.io/<owner>/spending-tracker-stand:<sha>` и `:latest`;
- `deploy-stand` — ручной `workflow_dispatch` с `deploy_stand=true`; выполняется на self-hosted runner с метками `linux`, `kate-server` (на kate-server его ещё нужно зарегистрировать), логинится в GHCR, вызывает `standctl up spending_tracker --image ...` и `standctl smoke spending_tracker`. Стенд остаётся живым с TTL 4 часа до `standctl gc`/`standctl down`.

Пакет GHCR должен быть доступен runner-пользователю (или runner логинится через `docker/login-action` в job-е). Токены и пароли не хардкодятся в workflow и не выводятся в лог. Репозиторий публичный, поэтому self-hosted runner на kate-server без отдельного решения владельца не регистрируется: `deploy-stand` оставлен ручным (`workflow_dispatch`) и требует либо приватного/контролируемого runner-а, либо другого канала доставки; обычные `backend`/`android` идут на GitHub-hosted runner.

## Android-проверка через android-runner

Вместо ручного управления эмулятором используй очередь `/home/kate/.local/bin/android-runner` (общий скрипт из `server-ops/scripts/android-runner`):

```bash
# на сервере: стенд и обратный туннель порта стенда на ноутбук
standctl up spending_tracker --ttl 1800
PORT=$(standctl status spending_tracker | python3 -c 'import json,sys; print(json.load(sys.stdin)["port"])')
ssh -fN -R 127.0.0.1:"$PORT":127.0.0.1:"$PORT" gigabit

# 1) собрать APK на «Гигабите» с нужным BASE_URL (как раньше)
# 2) запустить проверку: раннер сам возьмёт очередь, поднимет Pixel_6,
#    установит APK, выполнит команду и в finally остановит эмулятор/удалит temp
android-runner run --avd Pixel_6 --label spt-14 --timeout 600 \
  --apk /tmp/opencode/app-debug-stand.apk --package spending.tracker.android -- \
  bash -lc 'echo "serial=$ANDROID_SERIAL"; "$ANDROID_RUNNER_ADB" -s "$ANDROID_SERIAL" shell getprop sys.boot_completed'
```

Раннер:
- берёт FIFO-талон в `/home/kate/.local/state/android-runner/queue` и эксклюзивный `flock` на `/home/kate/.local/state/android-runner/device.lock` — второй агент ждёт в очереди;
- для `--avd` сам запускает эмулятор на «Гигабите» через SSH/WMI, ждёт `sys.boot_completed=1`; `--serial emulator-5554` / адрес телефона использует готовое устройство без остановки;
- если передан `--artifacts-dir`, сохраняет `screenshot.png`, `logcat.txt` и `result.json` (каталог не удаляется);
- всегда в `finally` удаляет пакет (если передан `--package`), останавливает поднятый эмулятор (`adb emu kill`, fallback по порту), удаляет временный каталог и SSH-туннель, если создал его сам, освобождает lock даже при ошибке/таймауте/SIGTERM;
- `android-runner status` показывает holder/очередь/устройства, `android-runner list-avds` — доступные AVD.

Пример запуска сервера с очисткой:

```bash
android-runner run --avd Pixel_6 -- -- bash -lc '...'
```

После проверки вручную останови стенд (`standctl down spending_tracker` или дождись TTL), убей обратный SSH-туннель (`pgrep -f "ssh .*-R 127.0.0.1:$PORT"`), удали APK и временные каталоги. Правило уборки после агента распространяется и на стенд, и на раннер.
