# Полный технический аудит энергопотребления и производительности Road Guide

**Объект аудита:** Android-приложение Road Guide (`com.aistudio.roadguide.ecotrk`, `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36.1`).  
**Характер аудита:** строгий статический и архитектурный анализ исходного кода, манифеста, конфигурации Gradle и собранного APK без внесения изменений в код.  
**Статус проверяемости:**  
- **Подтверждено в коде / APK:** факты, интервалы, запросы, потоки и размеры файлов, непосредственно проверенные по исходникам и `app/build/outputs/apk/debug/app-debug.apk`.  
- **Расчётное / потенциальное на устройстве:** оценка влияния на батарею, тепловыделение и память при работе 24/7 (живой замер на физическом Pixel 9 и через Android Studio Profiler в облачном контейнере невозможен; см. `ENERGY_BENCHMARKS.md`).

---

## 1. Исполнительное резюме

Road Guide реализует круглосуточный автоматический трекинг (`LocationTrackingService` + `TrackingCoordinator` + `TrackingWatchdogWorker` + `DailyReportScheduler`), но в текущей реализации **архитектура работает в режиме максимального энергопотребления независимо от того, движется пользователь или спит 8 часов дома**:

1. **Тройной одновременный стек слушателей геолокации (`GpsLocationTracker.kt:86–155`)**: даже при активном `FusedLocationProviderClient` (`PRIORITY_HIGH_ACCURACY`, 2500 мс, 2 м) приложение **всегда** дополнительно регистрирует `LocationManager.GPS_PROVIDER` (2000 мс, 2 м) и `LocationManager.NETWORK_PROVIDER` (3000 мс, 5 м). Это держит аппаратный GNSS-чип, движок Google Play Services и Wi-Fi/Cell-сканер включёнными одновременно и генерирует до **3 дублирующих колбэков каждые 2–3 секунды**.
2. **Отсутствие адаптивного троттлинга и датчиков движения (`GpsLocationTracker.kt`, `MovementSegmentationEngine.kt`)**: в системе нигде не используются `ActivityRecognitionClient`, `GeofencingClient` или `SensorManager.TYPE_SIGNIFICANT_MOTION` (хотя `play-services-location` уже подключён). Во время многочасовой стоянки дома или в офисе GNSS продолжает опрашиваться каждые 2–2.5 секунды с высокой точностью, а `TrackingCoordinator.idleWatchdogJob` дополнительно крутит цикл `while (isActive) { delay(5000) }`.
3. **Непрерывный 45-секундный сетевой поллер в `MainViewModel` (`MainViewModel.kt:920–929`)**: `periodicAirFetchJob` не привязан к `Lifecycle.State.STARTED` (ON_START/ON_STOP) и не останавливается при сворачивании приложения или уходе с вкладки карты. Пока жива `MainActivity` в памяти, каждые 45 сек пробуждается корутина, а каждые 5 минут (по истечении TTL кэша) отправляется каскад до **4 HTTP-запросов** к почасовым моделям Open-Meteo/CAMS и Sensor.Community.
4. **Квадратичная амплификация записи в Room и тяжёлый рендеринг GeoJSON (`TrackingCoordinator.kt`, `EcoMapView.kt`)**: каждая точка пишется в `location_points` отдельной SQLite-транзакцией; каждые 60 с (или 150 м) вся траектория `List<RoutePoint>` заново сериализуется в JSON через Moshi Reflection (`KotlinJsonAdapterFactory`) и перезаписывается в `routes`, вызывая перечитку всей таблицы в UI; а в `EcoMapView.kt:708–752` каждое обновление GPS-точки (раз в ~2 с) заново пересобирает **все 9 GeoJSON-источников MapLibre**, включая сложные полигоны Green Zones.
5. **Отключённая минификация и неиспользуемые тяжёлые библиотеки (`app/build.gradle.kts`)**: `isMinifyEnabled = false` даже в `release`, подключены неиспользуемые в коде `firebase-ai`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug`, `coil-compose`, `logging-interceptor`, `material-icons-extended`, а в универсальный APK упакованы все 4 ABI `libmaplibre.so` (39.77 МБ из 67.64 МБ APK, 14 DEX-файлов).

---

## 2. Детальный технический анализ по областям A–G

### Область A. Геолокация и фоновая работа

| Компонент | Файл и строки | Подтверждённое поведение в коде |
|---|---|---|
| Провайдеры геопозиции | `domain/GpsLocationTracker.kt:86–155` | Одновременно запускаются `FusedLocationProviderClient` (`PRIORITY_HIGH_ACCURACY`, 2500 мс, `minUpdateDistance=2f`), `LocationManager.GPS_PROVIDER` (2000 мс, `2f`) и `LocationManager.NETWORK_PROVIDER` (3000 мс, `5f`). |
| Батчинг и интервалы | `domain/GpsLocationTracker.kt:88–90` | Не заданы `setMinUpdateIntervalMillis(...)` и `setMaxUpdateDelayMillis(...)`. Аппаратный буфер GNSS/Fused не используется. |
| Поток доставки | `domain/GpsLocationTracker.kt:100,127,137` | Все 3 слушателя привязаны к `Looper.getMainLooper()`, обрабатывая каждую точку на UI-потоке до передачи на `Dispatchers.IO`. |
| Датчики движения / Geofence | Весь `app/src/main/java` (`grep`) | Полное отсутствие `ActivityRecognitionClient`, `GeofencingClient`, `SensorManager`, `TYPE_SIGNIFICANT_MOTION`, `TYPE_STEP_COUNTER`. |
| Watchdog цикла простоя | `data/tracking/TrackingCoordinator.kt:160–183` | Бесконечный `while (isActive) { delay(5000) }` работает 24/7 при включённом трекинге (17 280 итераций/сутки). |
| Фоновый сервис | `service/LocationTrackingService.kt:31–103` | `START_STICKY` + `FOREGROUND_SERVICE_TYPE_LOCATION`. При `onTaskRemoved` / `onDestroy` планирует `TrackingWatchdogWorker.enqueueImmediateRecovery` (3 с). |
| WorkManager / AlarmManager | `data/tracking/TrackingWatchdogWorker.kt:46–58`, `DailyReportScheduler.kt:38–77` | `TrackingWatchdogWorker` срабатывает каждые **15 минут** (`96 раз/сутки`) с полным сканом `recoverUnprocessedPointsSync()` + перепланированием `DailyReportScheduler` (и `WorkManager`, и `AlarmManager.setExactAndAllowWhileIdle` на 22:00). |
| WakeLock | `AndroidManifest.xml:14` | Объявлен `WAKE_LOCK` (используется системно WorkManager/Fused; ручных незакрытых `PowerManager.WakeLock` в Kotlin-коде нет). |

**Ключевой вывод по области A:** текущая реализация гарантирует устойчивость трекинга за счёт грубой силы — тройного постоянного высокочастотного опроса GNSS 24/7. Остановка в здании на 8–10 часов расходует GNSS и CPU почти так же интенсивно, как непрерывная ходьба, усугубляясь дрейфом координат в помещении (indoor GPS drift).

---

### Область B. Сервис, жизненный цикл и фоновые таймеры

1. **Бесконечный поллер воздуха/погоды (`ui/MainViewModel.kt:310, 487, 920–929`)**:
   - `startPeriodicAirUpdates()` запускается при старте `MainViewModel` (и при включении трекинга) с `while (isActive) { delay(45000); fetchEnvironmentalData(obsLat, obsLon, forceRefresh = false) }`.
   - `MainViewModel` живёт, пока не уничтожена `MainActivity`. Если пользователь свернул приложение (Home) или заблокировал экран, `viewModelScope` **не приостанавливается**. Таймер продолжает тикать каждые **45 секунд** (до ~1 920 пробуждений корутин/сутки, если процесс удержан в памяти Foreground-сервисом!).
2. **Неиспользуемое разделение foreground/background в ViewModel (`ui/MainViewModel.kt`)**:
   - При сворачивании `EcoMapView` корректно уходит в `onPause()`/`onStop()` (`MainActivity.kt:206–264`, `EcoMapView.kt:227–261, 526–550`), что освобождает OpenGL-поверхность MapLibre — **это сильная сторона текущей реализации**.
   - Однако `MainViewModel` не получает сигналов жизненного цикла (`DefaultLifecycleObserver` / `repeatOnLifecycle`), поэтому сетевые обновления и вычисления `TrackingUiState` продолжают гоняться в фоне.
3. **Симуляция навигации загрязняет реальный трекер (`ui/MainViewModel.kt:860–895`)**:
   - При запуске ведения по маршруту (`startNavigation`) корутина с `delay(1400)` вызывает `onNewLocation(userLoc)` с `isMock = false`, смешивая симулированные точки навигации с реальным `TrackingCoordinator` и Room `location_points`.
4. **Непривязанный `CoroutineScope` в `GpsLocationTracker` (`domain/GpsLocationTracker.kt:64`)**:
   - `private val scope = CoroutineScope(Dispatchers.Default)` без `SupervisorJob` и без `cancel()` (потенциальная утечка только при активной симуляции).

---

### Область C. Карта MapLibre, геометрия, Overpass, OSRM, Nominatim

1. **Полная пересборка 9 GeoJSON-слоёв при каждом GPS-фиксе (`ui/components/EcoMapView.kt:708–752, 1055–1191`)**:
   - `LaunchedEffect` подписан одновременно на `loadedStyle`, `points`, `alternativeRoutes`, `currentLat`, `currentLon`, `airGridSamples`, `greenZones` и др.
   - Каждое изменение `currentLat`/`currentLon` (раз в 2–2.5 с при активном GPS) вызывает `updateMapOverlays(...)`, которая **заново строит `FeatureCollection` для всех 9 источников MapLibre**, включая все многоугольники Green Zones (`Polygon.fromLngLats`), CAMS-круги, станции, маршруты и пины, а не только `USER_SOURCE`.
2. **Неиндексированные пространственные алгоритмы O(N×M) в `GreenZoneGeometryProcessor.kt:525–905`**:
   - В `processOsmEnvironment()` каждый полигон-кандидат прогоняется через все магистральные дороги (`splitPolygonByRoad`), затем попарно группируется через `groupConnectedFragments` (`O(N^2)` + проверка пересечений со всеми дорогами), а затем для каждой территории вычисляются расстояния до всех дорог, воды, промзон и всех зданий/лендьюза без R-tree или даже предварительного bounding-box фильтра во многих циклах (например, `minDistanceToWaterMeters`, `hasNearbyFootway`).
3. **Загрузка всех кэшированных вьюпортов из Room в RAM (`data/repository/GreenZoneRepository.kt:338–348`)**:
   - `findNearestCachedEntry()` вызывает `dao.getAllSnapshots()`, считывая все JSON-блобы геометрии всех сохранённых районов в память, только чтобы сравнить `centerLat`/`centerLon`.
4. **Четыре независимых `OkHttpClient` без общего пула и без HTTP-кэша на API (`OverpassApi.kt:98`, `OpenMeteoApi.kt:202`, `RoutingAndGeocodingApi.kt:233`, `EcoMapView.kt:204`)**:
   - Лишь клиент MapLibre (`EcoMapView.kt:205`) имеет дисковый `Cache(cacheDir, 24 MB)`. Клиенты Overpass, Open-Meteo и OSRM/Nominatim не имеют кэша и держат собственные пулы соединений и потоки.
5. **Отдельный `MapView` в `RouteDetailDialog.kt:146`**:
   - Открытие карточки маршрута поднимает второй экземпляр `MapView` (инициализация стиля, OkHttp, OpenGL ES контекст) при живом основном `MapView` в памяти (`onStop()`).
6. **Отсутствие упрощения геометрии (Douglas–Peucker)**:
   - Все сырые узлы OSM из `out geom($b)` сохраняются в Room JSON и передаются в MapLibre без прореживания под масштаб карты.

---

### Область D. Сетевые запросы и API (Open-Meteo, Sensor.Community, Overpass, OSRM)

1. **Веерный шторм запросов на одно обновление среды (`MainViewModel.kt:948–1009`)**:
   - Один вызов `fetchEnvironmentalData(lat, lon)` запускает **4 сетевых запроса**:
     1. `air-quality-api.open-meteo.com/v1/air-quality` (точка + 24ч прогноз)
     2. `data.sensor.community/airrohr/v1/filter/area=lat,lon,20` (все уличные датчики в радиусе 20 км — объёмный JSON-массив)
     3. `air-quality-api.open-meteo.com/v1/air-quality` (батч из 5 координат)
     4. `api.open-meteo.com/v1/forecast` (погода + 12ч почасовой прогноз + daily)
2. **Несогласованность TTL с частотой обновления источников (`AirQualityRepository.kt:23–26`, `OpenMeteoApi.kt:223`)**:
   - CAMS Ensemble и почасовые модели Open-Meteo обновляются раз в **1 час (60 минут)**, а в приложении установлен `TTL = 5 минут`. В связке с 45-секундным таймером `periodicAirFetchJob` это порождает обновление одинаковых почасовых данных до **12 раз в час (до 288 циклов × 4 запроса = ~1 152 HTTP-запроса/сутки)** при удержании приложения в фоне.
3. **Рефлексия Moshi на больших ответах (`OpenMeteoApi.kt:180`, `OverpassApi.kt:84`, `RouteConverters.kt:13`)**:
   - Во всех 5 местах создания `Moshi` подключён `.add(KotlinJsonAdapterFactory())`, причём модели в `Models.kt` (`RoutePoint`, `RouteSegment` и др.) вообще не имеют `@JsonClass(generateAdapter = true)`, поэтому парсинг и сериализация идут через `kotlin-reflect`.
4. **Плюс (хорошая практика)**:
   - В `OverpassClient` реализованы корректный `bbox`-лимит (`~2 км`), `out center qt 80` для зданий, per-host cooldown 1.8 с, ограниченный backoff и 3 зеркала (`maps.mail.ru`, `overpass-api.de`, `lz4.overpass-api.de`).
   - В `searchPlacesDebounced` есть debounce `420 мс`.

---

### Область E. База данных Room и хранение данных

1. **Поштучная запись GPS-точек в SQLite (`TrackingCoordinator.kt:205–208`)**:
   - На каждый колбэк от Fused/GPS/Network создаётся отдельная корутина `scope.launch(Dispatchers.IO)` и выполняется одиночный `locationPointDao.insertPoint(pointEntity)`. При тройном слушателе в движении это до ~72 вставок/минуту (~4 320 отдельных SQLite-транзакций/час с WAL fsync).
2. **Квадратичная перезапись растущего JSON-блоба на чекпоинтах (`TrackingCoordinator.kt:221–223, 482–624`, `MovementSegmentationEngine.kt:767–768`)**:
   - Чекпоинт срабатывает каждые **150 м или 60 секунд**.
   - На каждом чекпоинте `persistSegmentSync` берёт **весь список `pointsToPersist` с начала поездки**, сериализует его в JSON-строку через `RouteConverters.fromPointList` и делает `UPDATE routes`. Для 2-часовой прогулки это ~120 полных перезаписей растущего массива (`O(N^2)` трафика сериализации и I/O).
   - Одновременно внутри `persistSegmentSync` вызывается `db.routeDao().getAllRoutesSync().take(6)` — Room загружает и **десериализует JSON-столбцы `points` и `segments` для 6 прошлых маршрутов** только ради проверки `endTime`/`journeyId`!
3. **Каскадная инвалидация `Flow<List<RouteEntity>>` (`RouteDao.kt:14–15`, `MainViewModel.kt:238–242`)**:
   - Каждое 60-секундное обновление `routes` триггерит `RouteDao.getAllRoutes()`, заставляя Room целиком перечитывать таблицу `routes` и парсить JSON `points` всех маршрутов за всю историю (до 30 дней по retention), даже если пользователь находится на экране карты.
4. **Избыточная запись активной стоянки (`TrackingCoordinator.kt:228–230, 405–469`)**:
   - Пока пользователь стоит на месте (≥5 мин), каждый GPS-фикс (~2–3 с) возвращает `activeStationaryStay`, что запускает `persistStaySync`, чтение `stayDao.getRecentStaysSync()` (до 200 строк) и `insertStay` / `update` (или ранний выход после `getRecentStaysSync()` + `getActiveStay()` — 2 SQL-запроса на каждый GPS-тик).

---

### Область F. UI, Compose, графика и память

1. **Корневая подписка `collectAsStateWithLifecycle()` в `MainActivity.kt:93–125`**:
   - Более 25 `StateFlow` собираются в корневом composable `MyApplicationTheme`. Быстро меняющиеся `currentLocation` и `trackingState` (каждые 2–2.5 с) вызывают рекомпозицию верхнего уровня дерева `MainActivity`, передавая новые ссылки на объекты/списки в `TrackerScreen`, `HistoryScreen` и `ActivityScreen`.
2. **Тяжёлые вычисления на UI-потоке в `HistoryScreen` и `ActivityScreen` (`HistoryScreen.kt:139–200`, `ActivityScreen.kt:126–195`)**:
   - `PlaceAndJourneyResolver.groupRoutesIntoJourneys` и подсчёт статистики срабатывают внутри `remember(...)` на UI-потоке при каждом обновлении `filteredRoutes` (каждые 60 с на чекпоинте) или `trackingState.points` (каждые 2 с при активной вкладке).
3. **Крупные некомпрессированные/крупноформатные JPEG-ресурсы (`app/src/main/res/drawable/`)**:
   - Подтверждённый объём: `img_place_park.jpg` (1.1 МБ), `img_place_office.jpg` (1.1 МБ), `img_place_home.jpg` (967 КБ), `img_settings_skyline.jpg` (432 КБ), `road_guide_icon_1794206340050.jpg` (391 КБ) — итого **~4.0 МБ** тяжеловесных растров, декодируемых через `painterResource` без даунсемплинга/WebP-сжатия.
4. **Плюс**:
   - `EcoMapView` корректно переключается в `View.GONE` + `onPause()`/`onStop()` при переходе на другие вкладки и сворачивании (`MainActivity.kt:206–264`).
   - В интерфейсе нет постоянно тикающих фоновых `rememberInfiniteTransition` (кроме штатного `CircularProgressIndicator` только на время реальной загрузки).

---

### Область G. Сборка, зависимости, ProGuard/R8 и инициализация

1. **`isMinifyEnabled = false` в `release` и `debug` (`app/build.gradle.kts:44–47`)**:
   - R8 tree-shaking полностью выключен. В результате в `app-debug.apk` зафиксировано **14 DEX-файлов (72.0 МБ несжатого байткода)**.
2. **Мёртвый груз в зависимостях (`app/build.gradle.kts:95, 108, 110, 120–121`)**:
   - `grep` по всему `app/src/main/java` подтвердил **0 импортов и 0 использований**:
     - `libs.firebase.ai`
     - `libs.firebase.appcheck.recaptcha` (тянет Play Services Recaptcha / WebView-проверки)
     - `libs.firebase.appcheck.debug`
     - `libs.coil.compose`
     - `libs.logging.interceptor`
   - При этом `google-services` и Firebase AAR-манифесты добавляют `ContentProvider`-инициализацию при холодном старте приложения.
   - `libs.androidx.compose.material.icons.extended` добавляет десятки тысяч классов иконок ради ~35 используемых иконок.
3. **Монолитный универсальный APK со всеми 4 ABI (`app-debug.apk`)**:
   - `lib/arm64-v8a/libmaplibre.so` (10.53 МБ), `armeabi-v7a` (7.68 МБ), `x86` (10.67 МБ), `x86_64` (10.89 МБ) — итого **39.77 МБ** нативных библиотек в одном APK (`67.64 МБ`). На реальном Pixel 9 (arm64-v8a) 29.2 МБ из них никогда не используются, но увеличивают время установки/распаковки.

---

## 3. Сценарный анализ работы системы (Сценарии 1–10)

### Сценарий 1. Пешая прогулка (30–60 минут)
- **Что работает:** `LocationTrackingService` (FG) -> `GpsLocationTracker` (Fused + GPS + Network) -> `TrackingCoordinator` -> `MovementSegmentationEngine` -> `location_points` + `routes` (чекпоинты каждые 60 с / 150 м). При открытом экране — `EcoMapView` + `periodicAirFetchJob` (45 с).
- **Узкие места:** до ~1 440–2 160 дублированных GPS-колбэков за час, столько же единичных `INSERT` в Room, ~30–60 полных перезаписей растущего JSON `points` в `routes`, 1 440–2 160 полных перерисовок всех 9 GeoJSON-слоёв MapLibre при открытой карте.
- **Главный риск:** в 2.5–3 раза лишний расход CPU/I/O/GL по сравнению с одним батчевым провайдером и дельта-сохранением.

### Сценарий 2. Длительное нахождение на месте (дом / офис / ночь, 8+ часов)
- **Что работает:** `LocationTrackingService` остаётся в foreground; `GpsLocationTracker` **не снижает** частоту/приоритет (`PRIORITY_HIGH_ACCURACY` 2.5 с + `GPS_PROVIDER` 2 с + `NETWORK_PROVIDER` 3 с); `TrackingCoordinator.idleWatchdogJob` тикает каждые 5 с (`5 760` тиков за 8 ч); `TrackingWatchdogWorker` срабатывает каждые 15 мин (`32` пробуждения); если процесс UI в памяти — `periodicAirFetchJob` тикает каждые 45 с (`640` тиков).
- **Узкие места:** **КРИТИЧЕСКАЯ УТЕЧКА ЭНЕРГИИ**. Телефон 8 часов держит активными GNSS/Network-провайдеры, а на каждом фиксе при стоянке вызывается `persistStaySync` (2 SQL-запроса). В помещении GPS-дрейф (>35 м) периодически ломает стояночный фильтр, вызывая ложные `ToRoutePoint` и попытки сегментации.

### Сценарий 3. Поездка на транспорте / автобусе (stop-and-go)
- **Что работает:** тройной GPS-поток на высокой частоте, `MovementSegmentationEngine` (логика `midTripStopCount` и `transitionBuffer` на остановках), чекпоинты каждые 150 м.
- **Узкие места:** на скорости 30–50 км/ч чекпоинт `CHECKPOINT_DISTANCE_STEP_METERS = 150` срабатывает каждые **10–18 секунд** (чаще минутного интервала!), постоянно перезаписывая весь JSON маршрута и пересчитывая `EnvironmentalEngine.analyzeRoute` по всем точкам с начала поездки.

### Сценарий 4. Поездка на автомобиле
- **Что работает:** аналогично сценарию 3, только быстрее срабатывает порог `150 м`: при скорости 60–80 км/ч (17–22 м/с) чекпоинт и полная перезапись `RouteEntity` JSON происходят каждые **~7–9 секунд**!
- **Узкие места:** лавинообразная `O(N^2)` запись JSON в SQLite + постоянные срабатывания `RouteDao.getAllRoutes()` Flow + частая перерисовка MapLibre (если карта на экране).

### Сценарий 5. Мультимодальная поездка (пешком → ожидание → автобус → пешком)
- **Что работает:** `transitionBuffer`, переключение `ModeFamily`, создание сегментов `WALK`, `STATIONARY` (ожидание), `TRANSIT`, склейка `journeyId`.
- **Узкие места:** при каждом завершении сегмента вызывается `persistSegmentSync` (читает 200 стоянок и 6 полных маршрутов с JSON-точками для резолвинга `originLabel`/`destinationLabel`/`journeyId`, затем обновляет `peer`-маршруты). Сама логика склейки функционально верна, но I/O тяжёлый из-за отсутствия облегчённой проекции без JSON.

### Сценарий 6. Свёрнутое приложение (фон)
- **Что работает:** `EcoMapView` переходит в `onPause()` / `onStop()` (OpenGL остановлен — хорошо). Но `LocationTrackingService` держит процесс живым, поэтому **живёт и `MainViewModel.viewModelScope`**: `periodicAirFetchJob` (45 с) продолжает будить радиомодуль каждые 5 минут (по TTL кэша) для Open-Meteo + Sensor.Community, даже когда экран карты невидим пользователю! Также 3 GPS-слушателя и `idleWatchdogJob` (5 с) работают без снижения частоты.

### Сценарий 7. Закрытое приложение (swipe out из recents)
- **Что работает:** при `onTaskRemoved` (`LocationTrackingService.kt:58–64`) `TrackingWatchdogWorker.enqueueImmediateRecovery` через 3 секунды перезапускает сервис, а `PeriodicWorkRequest` страхует каждые 15 минут. `MainViewModel` уничтожается (`onCleared` останавливает `periodicAirFetchJob`), процесс поднимается только со слоем `RoadGuideApplication` + `LocationTrackingService` + `TrackingCoordinator`.
- **Узкие места:** после swipe-out уходит сетевой поллер ViewModel, но остаётся тройной GPS 24/7, `idleWatchdogJob` (5 с), поштучная запись `location_points`, чекпоинты каждые 150 м / 60 с и 15-минутный периодический WorkManager.

### Сценарий 8. Выключенный экран (Doze / Standby)
- **Что работает:** Foreground Service с `FOREGROUND_SERVICE_TYPE_LOCATION` частично защищён от полного Doze-замораживания GPS, но Doze ограничивает сетевые запросы (если экран выключен, фоновый `periodicAirFetchJob` начинает ловить таймауты 10 с и ошибки сети при попытке стучаться в Open-Meteo, если устройство в Doze, не имея whitelist Doze).
- **Узкие места:** если пользователь выдал разрешение «Без ограничений батареи» (`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`, кнопка есть в `SettingsScreen`), сочетание 2-секундного тройного GPS + 5-секундного watchdog + 45-секундного сетевого цикла полностью **блокирует переход устройства в глубокий сон (Deep Doze)** на всю ночь.

### Сценарий 9. Активный экран карты с включёнными Green Zones
- **Что работает:** `EcoMapView` (векторный OpenFreeMap Liberty/Bright или растровый OSM), загрузка Overpass при панорамировании (>1.2 км, zoom ≥ 11.5), геометрическая обработка `GreenZoneGeometryProcessor`, расчёт `cityBaseline` + 5–10-точечный CAMS batch + Sensor.Community, рендеринг полигонов в `GeoJsonSource`.
- **Узкие места:** при каждом GPS-тике раз в 2 с `updateMapOverlays` пересобирает **все GeoJSON-полигоны** Green Zones и переотправляет их в нативный `libmaplibre.so`! При панорамировании на новой клетке `GreenZoneGeometryProcessor` выполняет неиндексированную `O(N×M)` геометрию на `Dispatchers.IO`.

### Сценарий 10. Повторное открытие приложения, история маршрутов и отчёт в 22:00
- **Что работает:**
  - `RoadGuideApplication.onCreate()` + `MainViewModel.init`: одновременно запускают `recoverUnprocessedPointsSync()`, `checkAndGenerateMissedReportsIfNeeded()`, `scheduleNextDailyReport()`, `schedulePeriodicWatchdog()`, генерацию альтернативных маршрутов и 4 сетевых запроса погоды/воздуха.
  - Отчёт в 22:00 дублируется двумя планировщиками: `WorkManager` + `AlarmManager.setExactAndAllowWhileIdle` (`DailyReportScheduler.kt`), а `TrackingWatchdogWorker` каждые 15 мин заново перевызывает `scheduleNextDailyReport`, перезаписывая `ExistingWorkPolicy.REPLACE` и `AlarmManager`.
  - Открытие истории (`HistoryScreen`) заставляет UI десериализовать JSON `points` всех маршрутов (т.к. `SELECT * FROM routes` тянет все поля) + загружает 1 МБ JPG-обложки для карточек.

---

## 4. Что подтверждено, а что требует замера на реальном устройстве

- **Подтверждено статически:** архитектура тройного слушателя, точные таймеры (`2000 мс`, `2500 мс`, `3000 мс`, `5000 мс`, `45000 мс`, `15 мин`), квадратичная перезапись JSON на чекпоинтах (`150 м / 60 с`), перестройка 9 источников GeoJSON в `EcoMapView`, отсутствие `ActivityRecognition`/`Geofencing`, 14 DEX и 39.77 МБ `.so` в APK 67.64 МБ, неиспользуемые Firebase/Coil/Recaptcha зависимости, отсутствие физического Pixel 9 по `adb devices`.
- **Нельзя точно измерить без Pixel 9:** реальное потребление в мА·ч за 8 ч ночи (зависит от модема Exynos 5400, GNSS-чипа BCM47765, алгоритма слияния Google Play Services Fused на Android 15/16 и условий сигнала в помещении), точное время кадра GPU в MapLibre и число wakeups в `batterystats`. План реальной верификации см. в `ENERGY_BENCHMARKS.md`.
