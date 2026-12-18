# Рекомендуемая энергоэффективная архитектура Road Guide 24/7 (`ENERGY_ARCHITECTURE`)

Цель архитектуры — обеспечить **надёжный круглосуточный автоматический трекинг** (Android API 26–36, включая Android 14/15 `FOREGROUND_SERVICE_TYPE_LOCATION`) с сохранением всех поездок, остановок, мультимодальных пересадок и отчётов в 22:00 **без непрерывной 2-секундной работы GNSS и фонового сетевого шторма**.

---

## 1. Общая схема потоков данных и состояний

```text
  +-------------------------------------------------------------------+
  |                   System Signals (Low Power)                      |
  |  ActivityRecognitionClient (Transitions) | GeofencingClient       |
  +-----------------------------------+-------------------------------+
                                      | (Wakeup on EXIT / WALK / VEHICLE)
                                      v
  +-------------------------------------------------------------------+
  |               LocationTrackingService (Foreground)                |
  |  Single Arbitration Provider:                                     |
  |   - GMS available -> FusedLocationProviderClient (single stream)  |
  |   - No GMS / error -> LocationManager fallback (single stream)    |
  |  Background HandlerThread Looper (NO MainThread location work!)   |
  +-----------------------------------+-------------------------------+
                                      |
                                      v
  +-------------------------------------------------------------------+
  |            Adaptive Power State Machine (TrackingCoordinator)     |
  |                                                                   |
  |  [STATIONARY] ----(Geofence EXIT / AR Transition / Move >35m)---> |
  |   - Fused: BALANCED_POWER, 60-120s, minDist=35m                   |
  |   - GPS/GNSS chip OFF most of the time                            |
  |                                                                   |
  |  [UNCERTAIN / WAIT] <--(Pause < 5 min / Low speed)--------------- |
  |   - Fused: HIGH_ACCURACY, 8-10s, minDist=8m                       |
  |   - Event-driven 5-min timer (no polling loop!)                   |
  |                                                                   |
  |  [MOVING] <-------(Confirmed step >=30m / Speed >=1.2 km/h)------ |
  |   - Fused: HIGH_ACCURACY, 3-5s (FG UI) / maxDelay=10-15s (BG)     |
  +-----------------------------------+-------------------------------+
                                      |
          +---------------------------+---------------------------+
          v                                                       v
  [In-Memory Point Buffer]                             [MovementSegmentationEngine]
   - Flush every 15-30s OR 10 pts                       - Classifies WALK/RUN/BIKE/
   - Single SQLite batch transaction                      CAR/TRANSIT/STATIONARY
   - Forced flush on onDestroy /                        - Writes metadata on 180s
     onTaskRemoved / finalize                             checkpoint; full RoutePoint
                                                          JSON ONLY once on finalize!
```

---

## 2. Ключевые архитектурные принципы по подсистемам

### 2.1. Адаптивный сбор геопозиции (вместо тройного 24/7 опроса)
1. **Единый источник координат (`GpsLocationTracker`)**:
   - Приоритет №1: `FusedLocationProviderClient` (Google Play Services объединяет GNSS, Wi-Fi, вышки, барометр и акселерометр на уровне модема/сенсорного хаба).
   - Fallback №2: `LocationManager` (`GPS_PROVIDER` + пассивный `NETWORK_PROVIDER` только для первого старта) подключается **исключительно** если GMS недоступны (`fusedClient == null` или исключение/таймаут первого фикса > 15 с). **Одновременная работа Fused + GPS_PROVIDER + NETWORK_PROVIDER исключается полностью.**
   - Доставка обновлений переносится с `Looper.getMainLooper()` на выделенный `HandlerThread("RoadGuideLocationThread")`.
2. **Аппаратный батчинг при свёрнутом экране (`setMaxUpdateDelayMillis`)**:
   - Когда экран выключен / приложение в фоне и пользователь в `MOVING`, устанавливать `intervalMillis = 4_000L`, `minUpdateIntervalMillis = 2_500L`, `minUpdateDistanceMeters = 5f`, `maxUpdateDelayMillis = 12_000L`. Чип копит 2–3 точки в аппаратном FIFO и пробуждает CPU одним пакетом раз в 12 секунд вместо 3 отдельных пробуждений.
   - Когда пользователь смотрит на карту в реальном времени (`isUiInForeground == true`), `maxUpdateDelayMillis = 0L` для плавного маркера.
3. **Интеграция `GeofencingClient` + `ActivityRecognitionClient` для режима `STATIONARY`**:
   - Как только `MovementSegmentationEngine` фиксирует длительную стоянку (≥ 5 минут, `StayEntity`), система:
     1. Переключает `FusedLocationProviderClient` на `PRIORITY_BALANCED_POWER_ACCURACY` (`interval = 90_000L`, `minUpdateDistanceMeters = 35f`).
     2. Ставит геозону (`GeofencingClient`) радиусом `80–100 м` вокруг координат стоянки (`GEOFENCE_TRANSITION_EXIT`).
     3. При наличии разрешения `ACTIVITY_RECOGNITION` (API 29+) подписывается на `ActivityTransitionRequest` (`ENTER` для `WALKING`, `RUNNING`, `ON_BICYCLE`, `IN_VEHICLE`).
   - Выход из здания или посадка в транспорт мгновенно будит трекер и переводит его обратно в `MOVING` (`PRIORITY_HIGH_ACCURACY`), подставляя координату якоря стоянки как стартовую точку нового маршрута.

### 2.2. Событийные таймеры вместо `while (delay)`
- Удалить `while (isActive) { delay(5000) }` в `TrackingCoordinator`.
- Запускать `idleTimerJob` одноразово на `STATIONARY_STOP_TIMEOUT_MS + 1000L` только при наличии незавершённого активного сегмента (`hasActiveMovement == true`) и перепланировать его при приходе новой движущейся точки. В состоянии стоянки в памяти **0 активных тикающих корутин**.
- `DailyReportScheduler`: планировать один раз на конкретную `targetDateKey` (проверять флаг/метку в SharedPreferences и использовать `ExistingWorkPolicy.KEEP`), а не перезаписывать каждую четверть часа в `TrackingWatchdogWorker`.

### 2.3. Хранение данных в Room без `O(N^2)` перезаписи
1. **Буфер сырых точек (`location_points`)**:
   - Накопление в потокобезопасной очереди и сброс через `locationPointDao.insertPoints(batch)` каждые **20–30 секунд** или при **10 накопленных точках**, плюс гарантированный сброс в `flushPendingMovementSegment()` и `LocationTrackingService.onDestroy()` / `onTaskRemoved()`.
2. **Разделение метаданных маршрута и тяжёлой полилинии**:
   - На промежуточных чекпоинтах (раз в `180 с` или `500 м`) обновлять в `routes` только счётчики (расстояние, длительность, средняя скорость, exposure score, метки времени) — **без повторной сериализации всего списка `List<RoutePoint>`**!
   - Полную сериализацию `points` и `segments` (с `@JsonClass(generateAdapter = true)` вместо reflection!) выполнять **один раз** при завершении/финализации сегмента, либо вообще читать точки маршрута из `location_points` по `segmentUuid` при открытии `RouteDetailDialog`.
   - Для `HistoryScreen`, `ActivityScreen` и проверки склейки `journeyId` создать лёгкий DTO `RouteSummaryRow` (без столбцов `points` и `segments`).
3. **Кэш `StayEntity`**:
   - В `persistStaySync` держать ссылку на текущий `activeStayRecord` и обновлять его в SQLite только при изменении длительности более чем на `60 секунд` или при закрытии стоянки (`isActive = false`).

### 2.4. Жизненный цикл UI, сети и MapLibre
1. **Lifecycle-aware `MainViewModel`**:
   - Отвязать `periodicAirFetchJob` от вечного `viewModelScope` при свёрнутом приложении: запускать автообновление среды только когда `MainActivity` в состоянии `STARTED` и активна вкладка карты (`currentTab == 0`), с интервалом **10–15 минут** и кэшем `TTL = 30 минут` (соответствует почасовому обновлению моделей CAMS/Open-Meteo).
   - В фоне (при длинной активной поездке `> 45 мин` и перемещении `> 3 км`) `TrackingCoordinator` может выполнять максимум 1 ленивый запрос воздуха раз в 45–60 мин при наличии сети — но **0 запросов** при стоянке и ночью.
2. **Единый сетевой стек**:
   - Один общий `OkHttpClient` (с общим пулом соединений и дисковым `Cache` 16–24 МБ) для Open-Meteo, Overpass, OSRM/Nominatim и MapLibre.
   - Передача уже загруженных `stations` и `airGridSamples` в `GreenZoneRepository` без дублирующего вызова `Sensor.Community`.
3. **Гранулярное обновление MapLibre (`EcoMapView`)**:
   - Раздельные `LaunchedEffect`: изменение `currentLat`/`currentLon` перерисовывает только `USER_SOURCE` (`1` точка), не трогая `GREEN_ZONES_SOURCE`, `AQ_GRID_SOURCE` и `ACTIVE_ROUTE_SOURCE`.
   - Прореживание (Douglas–Peucker 2–3 м) и bbox-предфильтрация в `GreenZoneGeometryProcessor`.
4. **Слой сборки (`app/build.gradle.kts`)**:
   - Удаление неиспользуемых `firebase-ai`, `firebase-appcheck-*`, `coil-compose`, `logging-interceptor`, замена `material-icons-extended` и включение R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) + AAB / ABI splits (`arm64-v8a` для Pixel 9).
