# JecWeb Go

Android-приложение для просмотра торрент-контента: каталог с метаданными TMDB,
стриминг через TorrServer + LibVLC, загрузки, закладки и история просмотров.
Отдельные TV/leanback-экраны с навигацией с пульта (D-pad).

Стек: Kotlin + Jetpack Compose (Material3), OkHttp, Coil, JSoup,
kotlinx-serialization. Минимальный Android — API 26, сборка — SDK 35.

## Сборка

Требуется JDK 17 и Android SDK 35 (платформа + build-tools). Gradle Wrapper
закоммичен в репозиторий — отдельная установка Gradle не нужна:

```bash
./gradlew :app:testDebugUnitTest   # unit-тесты чистой логики
./gradlew :app:assembleDebug       # debug-APK: app/build/outputs/apk/debug/
```

В `app/src/main/jniLibs/arm64-v8a/` лежит готовый `libtorrserver.so` (arm64).
32-битный `armeabi-v7a` для Android TV докладывает CI при сборке (см.
`.github/workflows/build.yml`), локально его можно скачать так же:

```bash
mkdir -p app/src/main/jniLibs/armeabi-v7a
curl -fL -o app/src/main/jniLibs/armeabi-v7a/libtorrserver.so \
  https://github.com/YouROK/TorrServer/releases/latest/download/TorrServer-android-arm7
```

При пуше в `main` CI собирает APK и публикует релиз `build-<номер запуска>`
(versionCode берётся из `GITHUB_RUN_NUMBER`).

## Поиск торрентов: свой JacRed

Публичный `jac.red` с версии 4 закрыл анонимный **нативный** API-поиск ключом
администратора инстанса (`/api/v1.0/torrents` → 404 без ключа), но режим
**Jackett** на сайте (кнопка Jackett → запрос → «Искать») работает без ключа:
эндпоинт `/api/v2.0/indexers/all/results?query=...` отдаёт полноценную выдачу.
Приложение использует именно его:

1. **Публичный jac.red (Jackett v2)** — работает сам, ключей не нужно.
2. **Свой JacRed**: поднимите инстанс
   [jacred-fdb/jacred](https://github.com/jacred-fdb/jacred) (Docker / `jacred.sh`,
   синхронизация FileDB с публичных `/sync/*`), при желании задайте свой `apikey`
   в `init.yaml` и укажите адрес инстанса и ключ в приложении:
   *Настройки → JacRed (поиск торрентов)* (поля `jacred_base_url` / `jacred_api_key`).
   С ключом приложение при недоступности v2 пробует нативный v1.
3. **Резерв**: если JacRed недоступен или дал пустоту, поиск автоматически
   подстраховывается открытым `apibay.org` (без ключей, выдача преимущественно
   англоязычная).

Собственный каталог (ветка `data`, парсер rutor.info) от живого JacRed не зависит
и продолжает работать как раньше.

## Данные и скрипты

Каталог и постеры TMDB генерируются скриптами в `scripts/`
(`webgo_parser.py`, `tmdb_enrich.py`) и публикуются в ветку `data`
(workflows `data.yml` / `tmdb_data.yml`, нужен секрет `TMDB_API_KEY`).

## Структура

- `app/src/main/java/.../ui/` — экраны Compose (home, search, player, download, settings, TV)
- `.../data/` — сеть (OkHttp/JSoup), TMDB-кэш, загрузки, хранилища (закладки, история, настройки)
- `.../domain/` — репозитории (поиск, торренты, AI-ассистент)
- `.../service/` — TorrServer, фоновые загрузки, boot-receiver
- `.../util/` — чистая логика без Android API (magnet, bencode, заголовки) — покрыта unit-тестами в `app/src/test/`

## Лицензия

Репозиторий не содержит файла лицензии; все права принадлежат автору.
