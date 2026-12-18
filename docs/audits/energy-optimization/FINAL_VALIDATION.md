# Финальный независимый аудит Road Guide после оптимизации энергопотребления (`FINAL_VALIDATION`)

**Объект проверки:** Android-приложение **Road Guide** (`com.aistudio.roadguide.ecotrk`, `namespace = "com.example"`, `compileSdk = 36`, `targetSdk = 36`, `minSdk = 26`).  
**Режим аудита:** 100% READ-ONLY инспекция исходного кода, конфигурации сборки, манифеста, ресурсов, автотестов и результатов сборок без изменения кода приложения.  
**Базовая точка сравнения:** Первоначальный пакет документов (`ENERGY_AUDIT.md`, `ENERGY_ISSUES.md`, `ENERGY_ARCHITECTURE.md`, `ENERGY_BENCHMARKS.md`, `ENERGY_OPTIMIZATION_PLAN.md`).

---

## Сводка результатов валидации

| Категория проверки | Итог |
| :--- | :--- |
| **Всего проверено проблем из `ENERGY_ISSUES.md`** | **17 из 17** |
| — Исправлено полностью | **8** (`ISSUE-01`, `ISSUE-04`, `ISSUE-05`, `ISSUE-06`, `ISSUE-09`, `ISSUE-13`, `ISSUE-15`, `ISSUE-17`) |
| — Исправлено частично | **7** (`ISSUE-02`, `ISSUE-03`, `ISSUE-07`, `ISSUE-10`, `ISSUE-11`, `ISSUE-12`, `ISSUE-14`) |
| — Не исправлено | **2** (`ISSUE-08`, `ISSUE-16`) |
| — Появилась новая проблема / регрессия | **6 новых дефектов и регрессий** (`BUG-NEW-01` .. `BUG-NEW-06`) |
| **Юнит- и Robolectric-тесты (`testDebugUnitTest`)** | **73 / 73 PASSED** (12 наборов, 0 падений, 0 пропусков, 38 с) |
| **Debug-сборка (`assembleDebug`)** | **PASSED** (`app-debug.apk`: 67.79 МБ; `res/` снизился с 4.41 МБ до 0.90 МБ) |
| **Release-сборка (`assembleRelease`)** | **BLOCKED на `:app:packageRelease`** (R8/Shrinker/LintVital прошли, 1 `classes.dex` = 5.38 МБ, но отсутствует `my-upload-key.jks`) |
| **Физическое устройство (`adb devices`)** | **Не подключено** (реальные аппаратные замеры батареи, GNSS, Doze и FPS не проводились) |

---

## 1. Проверка всех 17 проблем из `ENERGY_ISSUES.md`

### Сводная таблица статусов

| ID | Исходная критичность | Краткое название | Вердикт |
| :--- | :--- | :--- | :--- |
| `ISSUE-01` | CRITICAL | Тройной стек геолокации (Fused + GPS + Network) | **Исправлено полностью** |
| `ISSUE-02` | CRITICAL | Отсутствие адаптивного профиля стоянки и пробуждений | **Исправлено частично** |
| `ISSUE-03` | CRITICAL | Квадратичная запись SQLite / JSON на чекпоинтах | **Исправлено частично** |
| `ISSUE-04` | HIGH | Неуправляемый 45-сек поллер воздуха в `MainViewModel` | **Исправлено полностью** |
| `ISSUE-05` | HIGH | Пересборка всех 9 GeoJSON-источников MapLibre каждый фикс | **Исправлено полностью** |
| `ISSUE-06` | HIGH | 5-сек поллинг `idleWatchdogJob` и 15-мин `TrackingWatchdogWorker` | **Исправлено полностью** |
| `ISSUE-07` | HIGH | Неактивные зависимости, без R8, 4 ABI в APK | **Исправлено частично** |
| `ISSUE-08` | HIGH | Полная выборка `routes` с JSON `points` при любом обновлении | **Не исправлено** |
| `ISSUE-09` | MEDIUM | `O(N×M)` геометрия Green Zones и полное чтение кэша | **Исправлено полностью** |
| `ISSUE-10` | MEDIUM | Каскадные SQL-проверки `persistStaySync` при стоянке | **Исправлено частично** |
| `ISSUE-11` | MEDIUM | Корневые `collectAsStateWithLifecycle` и `remember` на Main | **Исправлено частично** |
| `ISSUE-12` | MEDIUM | 4 `OkHttpClient`, нет HTTP-кэша, двойной `Sensor.Community` | **Исправлено частично** |
| `ISSUE-13` | MEDIUM | Симуляция навигации пишет в продовый Room | **Исправлено полностью** |
| `ISSUE-14` | MEDIUM | Большие растровые JPEG (~4 МБ) для миниатюр | **Исправлено частично** |
| `ISSUE-15` | LOW | `RouteConverters` без кодогенерации Moshi | **Исправлено полностью** |
| `ISSUE-16` | LOW | Повторный `MapView` в `RouteDetailDialog` | **Не исправлено** |
| `ISSUE-17` | LOW | Коллбэки GPS и сегментация на Main Looper | **Исправлено полностью** |

---

### Детальный разбор каждого пункта

#### `ISSUE-01` — Тройной одновременный стек слушателей геолокации (Fused + GPS_PROVIDER + NETWORK_PROVIDER)
- **Вердикт:** **Исправлено полностью**
- **Доказательства в коде:**
  - `app/src/main/java/com/example/domain/GpsLocationTracker.kt:135-179, 294-352`: основным источником выступает `FusedLocationProviderClient` (`requestLocationUpdates(request, fusedCallback, looper)`).
  - При успешном приходе фикса от Fused вызывается `detachNativeFallbackOnly()` (`GpsLocationTracker.kt:144, 344-352`), который гарантированно снимает нативный `LocationManager` и отменяет fallback-задачу.
  - Нативный `attachNativeFallback()` запускается только при исключении GMS, отсутствии доступного Fused или таймауте ожидания первого GMS-фикса (`NATIVE_FALLBACK_TIMEOUT_MS = 15_000L`, строка 32), причём выбирает **один** лучший доступный провайдер (`GPS_PROVIDER` или `NETWORK_PROVIDER`, строки 309-329), а не оба сразу.

#### `ISSUE-02` — Отсутствие адаптивного режима при стоянке / сне (`PRIORITY_HIGH_ACCURACY` 24/7) и ноль аппаратных сенсоров
- **Вердикт:** **Исправлено частично**
- **Что исправлено:**
  - Введён `LocationPowerProfile` (`GpsLocationTracker.kt:30-35, 233-264`):
    - `MOVING_FOREGROUND`: `PRIORITY_HIGH_ACCURACY`, `4 000 мс`, `minUpdateDistance = 5 м`
    - `MOVING_BACKGROUND`: `PRIORITY_HIGH_ACCURACY`, `8 000 мс`, `minUpdateDistance = 10 м`, `maxUpdateDelay = 15 000 мс`
    - `UNCERTAIN`: `PRIORITY_BALANCED_POWER_ACCURACY`, `15 000 мс`, `minUpdateDistance = 15 м`
    - `STATIONARY`: `PRIORITY_BALANCED_POWER_ACCURACY`, `90 000 мс` (`minUpdateInterval = 60 000 мс`), `minUpdateDistance = 35 м`
  - `TrackingCoordinator.kt:138-171, 344-355` отслеживает foreground/background состояние и режим `MovementMode`, переключает профиль через `setPowerProfile()` и при стоянке активирует `GeofenceAndActivityWakeupManager` (`100 м` геозона выхода + Activity Transition для `WALKING`, `RUNNING`, `ON_BICYCLE`, `IN_VEHICLE`) с обработкой в `GeofenceAndActivityWakeupReceiver.kt:16-45`.
- **Почему исправлено только частично (подтверждённые пробелы):**
  1. **Разрешение `ACTIVITY_RECOGNITION` не запрашивается в runtime:** оно объявлено в `AndroidManifest.xml:15`, но в `MainActivity.kt:183-190` запрашиваются только `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION` и `POST_NOTIFICATIONS`. На Android 10–16 (`targetSdk = 36`) `hasActivityRecognitionPermission()` (`GeofenceAndActivityWakeupManager.kt:168-172`) возвращает `false`, и аппаратное пробуждение по началу ходьбы/езды остаётся отключённым, пока пользователь вручную не выдаст разрешение в настройках ОС.
  2. **Геозона регистрируется без проверки `ACCESS_BACKGROUND_LOCATION`:** `registerStationaryGeofence()` (`GeofenceAndActivityWakeupManager.kt:66-70`) проверяет лишь `ACCESS_FINE_LOCATION`. На Android 11+ регистрация геозоны из фона или её доставка без `Always Allow` может отклоняться системой (`SecurityException` / молчаливый отказ в `addOnFailureListener`).
  3. **В режиме `STATIONARY` остаётся опрос GPS/Network каждые 60–90 с**, а `Geofence` имеет радиус `100 м`: без активного `ACTIVITY_RECOGNITION` первые до 100 м выхода из дома/офиса зависят от редкого 90-секундного поллинга `BALANCED`. На устройствах без GMS `GeofencingClient`/`ActivityRecognitionClient` также недоступны.

#### `ISSUE-03` — Квадратичная амплификация SQLite I/O и JSON-сериализации на чекпоинтах (каждые 150 м или 60 с)
- **Вердикт:** **Исправлено частично**
- **Что исправлено:**
  - Потоковая запись сырых координат переведена на батчинг (`TrackingCoordinator.kt:270-315, 916-917`): `RAW_POINT_BATCH_SIZE = 10` или `RAW_POINT_FLUSH_INTERVAL_MS = 20_000L`, запись пачкой в одной транзакции `LocationPointDao.insertPoints(batch)`.
  - На чекпоинте больше не загружаются JSON-блобы прошлых маршрутов: `persistSegmentSync` использует `db.routeDao().getRecentRouteSummariesSync(6)` (`RouteDao.kt:37-42`, `TrackingCoordinator.kt:719`).
  - Рефлексия Moshi в конвертерах устранена (см. `ISSUE-15`).
- **Что НЕ исправлено (квадратичный рост остался):**
  - `persistSegmentSync` (`TrackingCoordinator.kt:687-832`) на каждом чекпоинте (`60 с` или `150 м`) продолжает заново вызывать `EnvironmentalEngine.analyzeRoute(...)` по всему накопленному списку точек сегмента и переписывать целиком `RouteEntity` (`points` + `segments` JSON) через `routeRepository.upsertRoute(routeEntity)` (`строка 831`).
  - В коде остались следы отменённой оптимизации: поля/методы `RouteDao.updateRouteMetadata` (`RouteDao.kt:30-35`), `RouteRepository.updateRouteMetadata` (`RouteRepository.kt:55-68`), константа `CHECKPOINT_FULL_JSON_POINT_DELTA = 10` (`TrackingCoordinator.kt:921`) и `latestPersistedFullPoints` (`строка 70`) объявлены, но не используются — частичные чекпоинты были откачены обратно на полную перезапись JSON, чтобы не ломать `MovementTrackingAuditTest`.

#### `ISSUE-04` — Неуправляемый 45-секундный сетевой поллер в `MainViewModel` (работает в фоне и на других вкладках)
- **Вердикт:** **Исправлено полностью**
- **Доказательства в коде:**
  - `MainViewModel.kt:338-358, 967-978, 1171` и `MainActivity.kt:140-160`: фоновый цикл больше не крутится каждые 45 с независимо от UI. Введён `reconcilePeriodicAirFetchLoop()`, который работает **только** при `isAppInForeground && isMapTabActive` и с интервалом **15 минут** (`PERIODIC_AIR_FETCH_INTERVAL_MS = 15 * 60 * 1000L`, `MainViewModel.kt:1171`).
  - Для обновления воздуха при реальном длительном перемещении в фоне используется отдельный редкий триггер `TrackingCoordinator.maybeTriggerBackgroundAirRefresh` с жёсткими порогами **45 минут** и **2 км** (`TrackingCoordinator.kt:359-361, 394-416`). *(Примечание: `TrackingCoordinator.backgroundAirRefreshHandler` обнуляется в `MainViewModel.onCleared()`, поэтому фоновый запрос срабатывает только пока жива VM-привязка, что не нарушает основной сценарий 24/7 трекинга.)*

#### `ISSUE-05` — Полная пересборка всех 9 GeoJSON-источников MapLibre при каждом обновлении GPS (~2 с)
- **Вердикт:** **Исправлено полностью**
- **Доказательства в коде:**
  - `EcoMapView.kt:712-752, 1055-1203`: монолитный `updateMapOverlays` разделён на **5 независимых `LaunchedEffect`**:
    1. `LaunchedEffect(style, currentLat, currentLon, mapContentVersion)` — обновляет **только** `USER_SOURCE` (`updateUserLocationSource`, строки 713-715).
    2. `LaunchedEffect(style, showGreenZones, greenZones, mapContentVersion)` — обновляет полигоны зелёных зон и тропы парков (`updateGreenZonesSources`, строки 717-722).
    3. `LaunchedEffect(style, showAirGrid, airGridSamples, mapContentVersion)` — обновляет сетку воздуха (`updateAirGridSource`, строки 724-729).
    4. `LaunchedEffect(style, points, greenZones, showGreenZones, mapContentVersion)` — обновляет маршрут (`updatePrimaryRouteSource`, строки 731-737).
    5. `LaunchedEffect(style, alternativeRoutes, selectedRouteIndex, mapContentVersion)` — обновляет альтернативные маршруты (`updateAlternativeRoutesSources`, строки 739-752).

#### `ISSUE-06` — Постоянный 5-секундный цикл поллинга `idleWatchdogJob` и 15-минутный `TrackingWatchdogWorker` с перепланированием будильников
- **Вердикт:** **Исправлено полностью**
- **Доказательства в коде:**
  - `TrackingCoordinator.kt:231-268`: 5-секундный цикл `while` заменён на одноразовый отложенный таймер `scheduleIdleCheckAfterPoint()`, который запускается **только** пока есть незакрытый активный сегмент движения (`isActiveMovement = true`), пересчитывает задержку до порога `STATIONARY_HOLD_MS` и при стоянке отменяется (`idleWatchdogJob?.cancel()`).
  - `TrackingWatchdogWorker.kt:48-55`: период сторожевого воркера увеличен с 15 до **45 минут** (`ExistingPeriodicWorkPolicy.KEEP` вместо `REPLACE`).
  - `DailyReportScheduler.kt:41-46, 89`: перед перерегистрацией в `WorkManager` и `AlarmManager` проверяется сохранённая сигнатура (`SharedPreferences`: `scheduled_report_signature`), что полностью устраняет повторные перезаписи расписания каждые 45 минут.

#### `ISSUE-07` — Неактивные тяжёлые зависимости, отсутствие R8-минификации и 4 ABI в универсальном APK (67.64 МБ)
- **Вердикт:** **Исправлено частично**
- **Что исправлено:**
  - В `app/build.gradle.kts` закомментированы неиспользуемые зависимости: `firebase-ai`, `firebase-bom`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug`, `coil-compose`, `logging-interceptor` (`строки 110-128`).
  - Для `release` включены `isMinifyEnabled = true` и `isShrinkResources = true` (`app/build.gradle.kts:45-47`), добавлены правила в `app/proguard-rules.pro` (`строки 1-60`). На этапе `:app:minifyReleaseWithR8` релизный DEX сжался до **1 файла (`classes.dex` = 5.38 МБ)** против **13 DEX (64.12 МБ)** в debug.
- **Что осталось без изменений:**
  - `androidx-material-icons-extended` по-прежнему включена (`app/build.gradle.kts:96`).
  - Разделение ABI (`splits.abi` / `abiFilters`) не настроено — все 4 ABI (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) остаются в APK (`39.81 МБ` нативных `.so`, из них `libmaplibre.so` = `39.77 МБ`).
  - Плагины `google.services` и `secrets` всё ещё активны в Gradle; `isCrunchPngs = false` оставлен в `release`.
  - Финальная упаковка `assembleRelease` не собирается без keystore (`my-upload-key.jks`).

#### `ISSUE-08` — Загрузка и редекодирование всей таблицы `routes` с JSON `points` при любом обновлении
- **Вердикт:** **Не исправлено**
- **Доказательства в коде:**
  - `RouteDao.kt:14-15`: основной реактивный поток `getAllRoutes()` по-прежнему делает `SELECT * FROM routes ORDER BY startTime DESC` и возвращает полные `RouteEntity` вместе с сериализованными JSON-списками `points` и `segments`.
  - `MainViewModel.kt:238-242`: `savedRoutes` по-прежнему подписан на `routeRepository.allRoutes` (полные сущности), а в `HistoryScreen` и `ActivityScreen` при любом обновлении БД (в том числе каждом 60-секундном чекпоинте, если пользователь смотрит экран истории/активности) заново декодируются все маршруты.

#### `ISSUE-09` — Неиндексированные вычисления геометрии `O(N×M)` в `GreenZoneGeometryProcessor` и полное чтение кэша из Room
- **Вердикт:** **Исправлено полностью**
- **Доказательства в коде:**
  - `GreenZoneGeometryProcessor.kt:94-213, 676-695, 824, 933, 962, 991`: введены структуры `BBox` и функции быстрой отсечки (`expandedByMeters`, `overlaps`, `contains`, `minLowerBoundMetersTo`) до вызова дорогой геометрии (`haversineMeters`, `distanceToPolylineMeters`, `pointInPolygon`), а также алгоритм упрощения полигонов Дугласа–Пекера `simplifyRingMeters`.
  - `GreenZoneDao.kt:9-32` и `GreenZoneRepository.kt:374-385`: добавлена легковесная проекция `GreenZoneCacheMeta` (`getAllCacheMeta()` без JSON-блобов); поиск ближайшего кэша `findNearestCachedEntry()` сначала проверяет только метаданные и загружает полный `getEntryById(bestMeta.key)` для одной выбранной записи.

#### `ISSUE-10` — Каскадные SQL-проверки `persistStaySync` каждые 2–3 с во время стоянки
- **Вердикт:** **Исправлено частично**
- **Что исправлено:**
  - Введён троттлинг записи в БД: `STAY_UPDATE_THROTTLE_MS = 60_000L` (`TrackingCoordinator.kt:634-642, 918`) и кэш `activeStayRecord` в памяти — повторные `stayDao.insertStay(...)` в течение 60 с при неизменных координатах/метке пропускаются.
- **Что осталось неоптимальным:**
  - До проверки `shouldThrottle` (`строки 634-642`) функция `persistStaySync` (`TrackingCoordinator.kt:600-632`) на каждом стационарном фиксе всё ещё захватывает `stayMutex`, читает из SQLite последние 200 стоянок (`stayDao.getRecentStaysSync()`) и заново выполняет `PlaceAndJourneyResolver.inferStayCategoryAndLabel(...)`. Хотя частота фиксов в `STATIONARY` снижена до 60–90 с, при активном движении/сомнительной стоянке эти чтения выполняются на каждом фиксе до проверки кэша.

#### `ISSUE-11` — Корневые `collectAsStateWithLifecycle()` в `MainActivity` и синхронная группировка в Compose `remember`
- **Вердикт:** **Исправлено частично**
- **Что исправлено:**
  - В `HistoryScreen.kt:207-230` и `ActivityScreen.kt:210-230` при `routes.size > 30` группировка поездок и подсчёт аналитики вынесены в `produceState` на `Dispatchers.Default` (до 30 маршрутов — быстрый синхронный расчёт).
- **Что не доделано:**
  - В `MainActivity.kt:101-102, 129` `trackingState`, `currentLocation` и `navigationSimulatedLocation` по-прежнему собираются в корневом composable `MainActivity` и передаются сверху вниз, вызывая лишние рекомпозиции при каждом GPS-фиксе.
  - В `ActivityScreen.kt:522-533` вычисление `dayGroups` через `PlaceAndJourneyResolver.groupRoutesIntoJourneys(dayRoutes)` внутри `remember(filteredRoutes, ...)` по-прежнему выполняется синхронно на Main-потоке.

#### `ISSUE-12` — Четыре отдельных `OkHttpClient`, отсутствие HTTP-кэша на API и двойной запрос `Sensor.Community` в `GreenZoneRepository`
- **Вердикт:** **Исправлено частично**
- **Что исправлено:**
  - Создан `SharedNetworkClient.kt:20-58` (инициализируется в `RoadGuideApplication.onCreate()` на строке 22): единый `ConnectionPool(8, 2, MINUTES)` для всех API и MapLibre, дисковый HTTP-кэш **16 МБ** для API и **24 МБ** для MapLibre.
  - `AirQualityRepository.kt:23-24`: TTL увеличен с 5 до **15 минут**.
  - `GreenZoneRepository.kt:337-354`: точки CAMS-сетки дедуплицируются по расстоянию `2.5 км` перед батч-запросом.
- **Что осталось:**
  - `OpenMeteoApi.WEATHER_CACHE_TTL_MS` (`OpenMeteoApi.kt:207`) по-прежнему **5 минут** (`5 * 60 * 1000L`), несмотря на почасовую гранулярность прогноза.
  - В `GreenZoneRepository.kt:217-218` при 0 станциях в ответе `fetchNearbyPhysicalStations` выражение `takeIf { it.isNotEmpty() }` возвращает `null`, что заставляет оператор `?:` сделать **повторный** запрос `fetchNearbyPhysicalStations` в том же радиусе.

#### `ISSUE-13` — Смешение симуляции навигации с продовым трекингом Room + `location_points`
- **Вердикт:** **Исправлено полностью**
- **Доказательства в коде:**
  - `MainViewModel.kt:220, 915-921, 947` и `MainActivity.kt:237`: симуляция маршрута теперь пишет координаты в изолированный поток `_navigationSimulatedLocation` (с флагом `isMock = true`) и отображается на карте поверх пользовательской позиции, не вызывая `onNewLocation()` и не попадая в `TrackingCoordinator` / `location_points` / `RouteEntity`.

#### `ISSUE-14` — Большие растровые JPEG-файлы (~4.0 МБ) для мелких карточек списка
- **Вердикт:** **Исправлено частично**
- **Что исправлено:**
  - Четыре тяжёлых JPEG (`img_place_home`, `img_place_office`, `img_place_park`, `img_settings_skyline`) конвертированы в компактный формат `.webp` суммарным размером **153 КБ**:
    - `img_place_home.webp` — 40 КБ
    - `img_place_office.webp` — 49 КБ
    - `img_place_park.webp` — 52 КБ
    - `img_settings_skyline.webp` — 12 КБ
  - Общий размер папки `res/` в `app-debug.apk` снизился с **4.41 МБ** до **0.90 МБ**.
- **Что осталось:**
  - В `app/src/main/res/drawable/` остался несжатый JPEG-файл `road_guide_icon_1794206340050.jpg` размером **391 КБ** (подключён через `ic_launcher_foreground.xml:6`).

#### `ISSUE-15` — `RouteConverters` без `@JsonClass(generateAdapter = true)` на моделях `RoutePoint` / `RouteSegment`
- **Вердикт:** **Исправлено полностью**
- **Доказательства в коде:**
  - `RouteConverters.kt:12`: `SharedMoshi` больше не использует `KotlinJsonAdapterFactory()` (рефлексия полностью удалена).
  - Аннотация `@JsonClass(generateAdapter = true)` (KSP `moshi-kotlin-codegen`) добавлена на все сериализуемые модели: `RouteModels.kt`, `GreenZoneModels.kt`, `GreenZoneGeometryProcessor.kt`, `DailyReportModels.kt`.

#### `ISSUE-16` — Повторный экземпляр `MapView` при открытии `RouteDetailDialog`
- **Вердикт:** **Не исправлено**
- **Доказательства в коде:**
  - `RouteDetailDialog.kt:146-159`: внутри `ModalBottomSheet` при каждом открытии деталей поездки по-прежнему монтируется второй экземпляр `EcoMapView(...)` со своим native MapLibre/OpenGL-контекстом вместо лёгкого статичного превью / `Canvas`-рендера трека.

#### `ISSUE-17` — Откат `LocationTrackingService` на главный поток (`Looper.getMainLooper()`) при получении GPS
- **Вердикт:** **Исправлено полностью**
- **Доказательства в коде:**
  - `GpsLocationTracker.kt:86-94, 132, 153, 328`: создан выделенный фоновый поток `HandlerThread("RoadGuideLocationThread")`, его `Looper` передаётся и в `FusedLocationProviderClient`, и в нативный `LocationManager`.
  - Дальнейший пайплайн `TrackingCoordinator.processIncomingLocation()` выполняется в `CoroutineScope` на `Dispatchers.IO`.

---

## 2. Новые проблемы и регрессии, выявленные при аудите

1. **`BUG-NEW-01` [HIGH] — Потеря промежуточных точек при пакетной доставке GPS в фоне (`GpsLocationTracker.kt:140-141, 246`)**
   - Для профиля `MOVING_BACKGROUND` включён батчинг драйвера `.setMaxUpdateDelayMillis(15_000L)`, при котором Fused Location доставляет массив точек за последние 15 с в `result.locations`.
   - Однако коллбэк `onLocationResult(result)` обрабатывает **только последнюю точку** `result.lastLocation ?: return`, отбрасывая весь список `result.locations`. На поворотах, развязках и быстрой езде в фоне это срезает траекторию на картах и занижает пройденную дистанцию.

2. **`BUG-NEW-02` [HIGH] — Разрешение `ACTIVITY_RECOGNITION` не запрашивается у пользователя (`MainActivity.kt:183-190`)**
   - Разрешение объявлено в `AndroidManifest.xml:15`, но отсутствует в массиве запроса разрешений при запуске приложения в `MainActivity.kt`.
   - На Android 10–16 (`targetSdk = 36`) метод `GeofenceAndActivityWakeupManager.hasActivityRecognitionPermission()` (`строка 168`) по умолчанию вернёт `false`, поэтому система переходов активностей (`ActivityRecognitionClient`) на реальных устройствах фактически не активируется без ручного похода в настройки телефона.

3. **`BUG-NEW-03` [MEDIUM] — Неполная проверка `ACCESS_BACKGROUND_LOCATION` для геозон и фонового старта сервиса (`GeofenceAndActivityWakeupManager.kt:66`, `LocationTrackingService.kt:154`)**
   - `ACCESS_BACKGROUND_LOCATION` объявлен в манифесте (`строка 9`), но запрашивается только опционально через кнопку в `SettingsScreen`.
   - `registerStationaryGeofence()` проверяет только `ACCESS_FINE_LOCATION`. Без фоновой геолокации на Android 11+ регистрация/пробуждение геозоны из фона не срабатывает, а в сочетании с 90-секундным интервалом `STATIONARY` и отключённым `ACTIVITY_RECOGNITION` выход со стоянки может детектироваться с задержкой до ~90 с / ~100 м.
   - `LocationTrackingService.startIfPermitted()` также не проверяет наличие права на фоновый запуск FGS при вызове из `TrackingWatchdogWorker` или `BootAndTimeChangeReceiver`, если у пользователя выбрано «Только во время использования приложения» (риск `ForegroundServiceStartNotAllowedException` / `SecurityException` на Android 11–14+).

4. **`BUG-NEW-04` [MEDIUM] — Потеря до 9 точек / 20 с из RAM-буфера при жёстком завершении процесса (`TrackingCoordinator.kt:67, 270-315`, `LocationTrackingService.kt:64, 73`)**
   - Буфер `pendingPointBuffer` хранит до 9 несохранённых точек в памяти до 20 секунд. При внезапном `SIGKILL` / OOM эти точки пропадают безвозвратно.
   - В `LocationTrackingService.onTaskRemoved()` и `onDestroy()` вызывается `flushBufferedPointsNow()`, который делает асинхронный `scope.launch` без ожидания завершения транзакции (`runBlocking` / блокирующий flush перед `stopSelf`), поэтому при быстром уничтожении процесса ОС часть буфера может не успеть дойти до SQLite.

5. **`BUG-NEW-05` [MEDIUM] — Отсутствие `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM` для будильника отчёта в 22:00 (`AndroidManifest.xml`, `DailyReportScheduler.kt:79-83`)**
   - В `AndroidManifest.xml` не объявлено разрешение на точные будильники. На Android 12+ (`targetSdk = 36`) `alarmManager.canScheduleExactAlarms()` возвращает `false`, и планировщик отчёта 22:00 автоматически падает в неточный режим `setAndAllowWhileIdle(...)`, где система может задерживать срабатывание в Doze.

6. **`BUG-NEW-06` [LOW] — Мёртвый код, предупреждения компилятора, устаревшие архивы и лишний запрос `Sensor.Community`**
   - Неиспользуемый код после отката частичных чекпоинтов: `RouteDao.updateRouteMetadata`, `RouteRepository.updateRouteMetadata`, `TrackingCoordinator.CHECKPOINT_FULL_JSON_POINT_DELTA`, `latestPersistedFullPoints`.
   - Предупреждения Kotlin-компилятора `Condition is always 'true'` (`TrackingCoordinator.kt:757, 762, 809`, `HistoryScreen.kt:494`).
   - В корне проекта лежат устаревшие архивы от 2026-12-16 (`RoadGuide_2026-12-16_10-35.zip`, `.z01`).
   - Двойной запрос `Sensor.Community` при пустом списке станций в `GreenZoneRepository.kt:217-218`.

---

## 3. Результаты прогона всех тестов и сборок

Все проверки выполнены на неизменённом коде в текущем состоянии:

### 3.1. Юнит- и Robolectric-тесты
- **Команда:** `./gradlew :app:testDebugUnitTest --rerun --console=plain`
- **Результат:** **BUILD SUCCESSFUL** за **38 с**.
- **Всего тестов:** **73 из 73 PASSED** (0 failures, 0 errors, 0 skipped) в **12 тестовых наборах**:
  1. `ActivityClassificationAndHistoryTest` — **5 / 5**
  2. `AuditRegressionTest` — **10 / 10**
  3. `BackgroundTrackingAndDailyReportTest` — **8 / 8**
  4. `ExampleRobolectricTest` — **4 / 4**
  5. `ExampleUnitTest` — **1 / 1**
  6. `GreenZonesKazanTest` — **16 / 16**
  7. `KazanAirQualityTest` — **5 / 5**
  8. `KazanRoutingAndMapTest` — **3 / 3**
  9. `LogAuditRegressionTest` — **6 / 6**
  10. `MapCardsInteractiveTest` — **2 / 2**
  11. `MapControlsAndCompassTest` — **6 / 6**
  12. `MovementTrackingAuditTest` — **7 / 7**

### 3.2. Debug-сборка APK
- **Команда:** `./gradlew :app:assembleDebug --console=plain`
- **Результат:** **BUILD SUCCESSFUL**.
- **Артефакт:** `app/build/outputs/apk/debug/app-debug.apk` — **67.79 МБ** (`71 086 773` байт).

### 3.3. Release-сборка (R8 + Resource Shrinking)
- **Команда:** `./gradlew :app:assembleRelease --console=plain`
- **Результат:** **FAILED на шаге `:app:packageRelease` (exit code 1)**.
- **Пройденные критические этапы release-конвейера:**
  - `:app:minifyReleaseWithR8` — **PASSED** (все 13 debug DEX сжаты до **1 файла `classes.dex` = 5.38 МБ**)
  - `:app:lintVitalRelease` — **PASSED**
  - `:app:convertShrunkResourcesToBinaryRelease` — **PASSED**
  - `:app:optimizeReleaseResources` — **PASSED**
  - `:app:compileReleaseArtProfile` — **PASSED**
- **Причина остановки `:app:packageRelease`:** в рабочей среде не задан keystore `/app/applet/my-upload-key.jks` (переменные окружения `KEYSTORE_PATH` / `STORE_PASSWORD` / `KEY_PASSWORD` отсутствуют). Проблема инфраструктурная (подпись), а не ошибка кода/R8.

---

## 4. Подтверждённые оптимизации (До vs После)

Приведены только факты из кода и реальные замеры сборок без вымышленных аппаратных процентов и мА·ч:

| Метрика / Механизм | До оптимизации (по `ENERGY_BENCHMARKS.md`) | После оптимизации (факт аудита) | Статус подтверждения |
| :--- | :--- | :--- | :--- |
| **Активные слушатели GPS** | 3 одновременно (Fused + GPS + Network) | 1 активный (`Fused`; нативный `LocationManager` отключается при первом GMS-фиксе) | Подтверждено кодом |
| **Интервал GPS при стоянке** | `HIGH_ACCURACY`, 2–2.5 с, 2 м, 24/7 | `BALANCED_POWER_ACCURACY`, 90 с / min 60 с, 35 м + Geofence 100 м | Подтверждено кодом |
| **Поток обработки GPS** | `Looper.getMainLooper()` | Выделенный `HandlerThread("RoadGuideLocationThread")` + `Dispatchers.IO` | Подтверждено кодом |
| **Запись сырых точек в Room** | 1 транзакция на каждую точку | Батчинг: 10 точек или 20 с в одной транзакции (`insertPoints`) | Подтверждено кодом и тестами |
| **Чтение прошлых маршрутов на чекпоинте** | Полное чтение 6 маршрутов с JSON | Проекция метаданных `getRecentRouteSummariesSync(6)` | Подтверждено кодом |
| **Сериализация `RouteConverters`** | Рефлексия `KotlinJsonAdapterFactory()` | KSP `@JsonClass(generateAdapter = true)` без рефлексии | Подтверждено кодом и сборкой |
| **Поллинг качества воздуха (UI)** | Каждые 45 с, 24/7 на всех вкладках | Каждые 15 мин, только на переднем плане и на вкладке Карты | Подтверждено кодом |
| **Обновление воздуха в фоне** | Не отделено от UI-таймера | Триггер по движению: ≥ 45 мин и ≥ 2 км | Подтверждено кодом |
| **Side-таймеры и сторож** | Цикл `idleWatchdog` 5 с + `Worker` 15 мин + перезапись будильника | Одноразовый таймер при движении + `Worker` 45 мин (`KEEP`) + кэш сигнатуры будильника | Подтверждено кодом и тестами |
| **Перерисовка GeoJSON MapLibre** | Все 9 источников каждый GPS-фикс | 5 раздельных `LaunchedEffect`; при движении обновляется только `USER_SOURCE` | Подтверждено кодом |
| **Поиск кэша Green Zones в Room** | Полная выгрузка всех JSON из БД | Проекция `getAllCacheMeta()`, чтение полного JSON только для 1 ключа | Подтверждено кодом |
| **Геометрия Green Zones** | Полный перебор `O(N×M)` без bbox | `BBox` bounds-отсечка + упрощение колец Дугласа–Пекера | Подтверждено кодом и 16 тестами |
| **HTTP-клиент и кэш** | 4 отдельных `OkHttpClient`, 0 дискового кэша для API | Единый `SharedNetworkClient` (`ConnectionPool(8, 2m)` + 16 МБ API + 24 МБ MapLibre) | Подтверждено кодом |
| **Растровые ресурсы `res/` в APK** | `4.41 МБ` (JPEG до ~1.1 МБ) | `0.90 МБ` (4 `.webp` = 153 КБ; остался 1 `.jpg` иконки 391 КБ) | Замерено в `app-debug.apk` |
| **DEX в Debug APK** | 14 файлов, `72.00 МБ` | 13 файлов, `64.12 МБ` (`19.69 МБ` сжатый) | Замерено в `app-debug.apk` |
| **DEX в Release после R8** | R8 выключен (`isMinifyEnabled = false`) | **1 файл `classes.dex` = `5.38 МБ`** (при 43 секциях нативных `.so` = `39.81 МБ`) | Замерено в intermediate `release` |

---

## 5. Пограничные сценарии и непроверенные аппаратные сценарии

В среде аудита физическое устройство и эмулятор с ADB отсутствуют (`adb devices` — пустой список). Ниже проведено чёткое разграничение между тем, что **доказано JVM/Robolectric-тестами**, что **подтверждено статическим анализом кода**, и что **остаётся непроверенным без реального смартфона**.

| Сценарий | Что доказано тестами (JVM / Robolectric) | Что видно по коду (статический аудит) | Что НЕ проверено (нужно реальное устройство) |
| :--- | :--- | :--- | :--- |
| **1. 8-часовая ночная стоянка (сон)** | `MovementTrackingAuditTest` и `BackgroundTrackingAndDailyReportTest` подтверждают: 0 ложных поездок и корректное создание/удержание `StayEntity`. | Переключение в `STATIONARY` (90 с, `BALANCED`), троттлинг записи стоянки (60 с), 100 м геозона. | Реальный duty-cycle GNSS-чипа за 8 часов, вход/выход из Deep Doze и фактический ночной расход (мА·ч/ч). |
| **2. Утренняя ходьба → ожидание → автобус → ходьба** | `ActivityClassificationAndHistoryTest` и `BackgroundTrackingAndDailyReportTest` доказывают корректное переключение сегментов `WALKING → PUBLIC_TRANSPORT → WALKING` и разделение остановок. | **Риск:** без запроса `ACTIVITY_RECOGNITION` и при батчинге `MOVING_BACKGROUND` (`lastLocation` вместо `locations`) начало выхода из сна (до 90 с / 100 м) и повороты маршрута в фоне могут терять точки. | Реальные задержки пробуждения GPS при выходе из здания и точность распознавания пересадок на живом радиосигнале. |
| **3. 3-часовая прогулка в парке** | `MovementTrackingAuditTest` подтверждает отсутствие ложного дробления прогулки и устойчивость при кратковременных паузах. | **Узкое место:** на всём протяжении прогулки чекпоинты каждые 60 с / 150 м продолжают целиком пересчитывать `analyzeRoute()` и перезаписывать весь JSON-блоб (`O(N^2)`). | Нагрев, поведение GC и время записи при 1 500–2 500 накопленных точках на реальной флеш-памяти. |
| **4. 1-часовая поездка на автомобиле** | `ActivityClassificationAndHistoryTest` подтверждает классификацию `CAR` по скорости и устойчивость сегмента. | **Риск (`BUG-NEW-01`):** в фоне при 15-сек батчинге сохраняется лишь `result.lastLocation`; плюс ~60 полных перезаписей JSON маршрута за час. | Плотность трека на серпантинах/развязках и нагрузка на батарею при совместном трекинге + навигации. |
| **5. Активный экран карты с Green Zones** | `GreenZonesKazanTest`, `MapCardsInteractiveTest`, `MapControlsAndCompassTest` проверяют логику фильтров, зон и интерактивных карточек. | `EcoMapView` изолирует `USER_SOURCE`, но `MainActivity` всё ещё перекомпозируется на каждом GPS-фиксе, а `RouteDetailDialog` открывает второй `MapView`. | Реальный FPS, frame-drop/jank, загрузка GPU и нагрев при рендеринге полигонов в MapLibre. |
| **6. Сворачивание, смахивание из Recents, перезагрузка** | `BackgroundTrackingAndDailyReportTest` подтверждает `START_STICKY`, `onTaskRemoved` → `TrackingWatchdogWorker`, `BootAndTimeChangeReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`) и `recoverUnprocessedPointsSync`. | До 9 точек в RAM-буфере могут пропасть при `SIGKILL` (`BUG-NEW-04`), а перезапуск сервиса из фона без `ACCESS_BACKGROUND_LOCATION` на Android 12+ рискует сбоем (`BUG-NEW-03`). | Поведение агрессивных OEM-оболочек (MIUI/HyperOS, OneUI, ColorOS) при «смахивании» и после реальной перезагрузки. |
| **7. Ежедневный отчёт в 22:00 и оффлайн-догон** | `BackgroundTrackingAndDailyReportTest` доказывает генерацию отчёта в 22:00, идемпотентность и догоняющую генерацию после полуночи без удаления сырых точек. | Без `SCHEDULE_EXACT_ALARM` (`BUG-NEW-05`) в Android 12+ используется неточный `setAndAllowWhileIdle`, который Doze может сдвигать за пределы 22:00. | Точное время срабатывания уведомления в глубоком сне (Deep Doze) на реальном Android 13–16. |
| **8. Режим энергосбережения (Battery Saver) и Doze** | В JVM-среде не моделируются системные ограничения питания ОС. | В коде использованы `setAndAllowWhileIdle`, `WorkManager` (45 мин), `START_STICKY` и кнопка перехода в настройки исключений батареи. | Фактическое отключение GPS системой при выключенном экране в Battery Saver, задержка будильников и сетевых запросов. |

---

## 6. Риски для 24/7 фонового трекинга

1. **Ухудшение геометрии фонового трека (`BUG-NEW-01`):** пропуск промежуточных координат `result.locations` в пакетном режиме `MOVING_BACKGROUND` напрямую ухудшает качество маршрутов и расчёт дистанции при свёрнутом приложении.
2. **Слепое пробуждение после стоянки (`BUG-NEW-02` + `BUG-NEW-03`):** из-за отсутствующего runtime-запроса `ACTIVITY_RECOGNITION` и необязательного `ACCESS_BACKGROUND_LOCATION` пользователь на Android 10–16 рискует регулярно терять первые десятки секунд / до ~100 м начала поездки, либо сталкиваться с блокировкой перезапуска `ForegroundService` из `TrackingWatchdogWorker` после убийства процесса.
3. **Уязвимость буфера RAM при `SIGKILL` (`BUG-NEW-04`):** до 20 с или 9 последних точек перед падением/убийством приложения не гарантированно попадут в Room, а `onDestroy()` не ждёт завершения корутины сброса буфера.
4. **Задержка отчёта 22:00 в Doze (`BUG-NEW-05`):** без `SCHEDULE_EXACT_ALARM` ежедневный отчёт может приходить с задержкой до следующего окна обслуживания Doze (особенно ночью/вечером при неактивном телефоне).
5. **Деградация при длинной истории и длинных поездках (`ISSUE-03`, `ISSUE-08`):** сохранившаяся полная перезапись JSON на чекпоинтах и полная загрузка таблицы `routes` в `MainViewModel.savedRoutes` со временем (за недели/месяцы 24/7 записи) приведут к росту времени чекпоинтов и фризам экранов истории/активности.

---

## 7. Итоговый вердикт готовности

**Вердикт: Условно готов (требуются точечные доработки перед релизом в продакшен).**

Выполненный этап оптимизации принёс существенный, подтверждённый кодом и тестами прогресс: устранены главные источники холостого расхода — тройной стек слушателей GPS (`ISSUE-01`), 45-секундный круглосуточный сетевой поллер (`ISSUE-04`), пересборка всех GeoJSON-слоёв на каждом GPS-фиксе (`ISSUE-05`), 5-секундный поллинг-цикл watchdog (`ISSUE-06`), блокировка главного потока GPS-коллбэками (`ISSUE-17`), рефлексия Moshi (`ISSUE-15`), полная выгрузка геометрии кэша (`ISSUE-09`), а R8 сжал релизный DEX в 13 раз (`64.12 МБ` → `5.38 МБ`). Все 73 автотеста проходят без ошибок.

Однако до публичного продакшен-релиза **нельзя закрывать глаза на 3 критически важные вещи**:
1. **Починить разбор `result.locations`** в `GpsLocationTracker` (`BUG-NEW-01`), иначе пакетный фоновый трекинг теряет детализацию маршрутов.
2. **Наладить UX-запрос разрешений** (`ACTIVITY_RECOGNITION` + явная проверка/пояснение `ACCESS_BACKGROUND_LOCATION` и `SCHEDULE_EXACT_ALARM` для `BUG-NEW-02`, `BUG-NEW-03`, `BUG-NEW-05`), а также сделать синхронный flush буфера точек в `onTaskRemoved`/`onDestroy` (`BUG-NEW-04`).
3. **Убрать остатки `O(N^2)` записи маршрутов (`ISSUE-03`) и полной выборки `routes` для UI (`ISSUE-08`)**, настроить подписанную release-сборку с APK splits по ABI и провести **живое суточное тестирование** на физическом Android-смартфоне (Android 13–16) в сценариях 8-часового сна, поездок и Battery Saver.
