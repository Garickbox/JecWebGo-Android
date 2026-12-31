# JecWebGo-Android

- Стек: Kotlin, Jetpack Compose, Material 3, LibVLC, OkHttp, kotlinx.serialization, поддержка Android Phone и Android TV (D-pad).
- Сборка и тесты: GitHub Actions (`.github/workflows/build.yml`) — `./gradlew :app:testDebugUnitTest` и `./gradlew :app:assembleDebug` (Java 17).
- Локальная проверка CI: `gh run list`, `gh run watch`, `gh run view --log-failed`.
- В данных торрентов: `pir` = сидеры, `sid` = id топика (не путать с количеством сидов).
- Корутины: не оборачивать `suspend`-вызовы в `synchronized` — использовать `kotlinx.coroutines.sync.Mutex`.
- Контекст: в фоновые корутины и синглтоны передавать только `ctx.applicationContext`, чтобы не удерживать `Activity`.
- Запись состояния: не использовать `runBlocking` на главном потоке; писать атомарно через `.tmp` на `Dispatchers.IO`.
- Безопасность: не трогать и не коммитить реальные ключи, токены и секреты.
- Поведение UI и нативные бинарники (`libtorrserver.so`) не менять без явного запроса.
