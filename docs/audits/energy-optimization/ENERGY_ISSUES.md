# Реестр проблем энергопотребления и производительности Road Guide (`ENERGY_ISSUES`)

Все проблемы подтверждены непосредственно по исходному коду проекта и артефакту сборки `app/build/outputs/apk/debug/app-debug.apk`. Потенциальные эффекты на железе (мА·ч, нагрев, Doze-блокировки) помечены отдельно от подтверждённых фактов кода.

---

## CRITICAL (Критические проблемы)

### ISSUE-01: Тройной одновременный стек слушателей геолокации (Fused + GPS_PROVIDER + NETWORK_PROVIDER)
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/domain/GpsLocationTracker.kt:86–155`
- **Детали:**
  ```kotlin
  // Строки 88-90:
  val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2500).setMinUpdateDistanceMeters(2f).build()
  // Строка 107: "// 2. ALWAYS also attach native Android LocationManager as primary or fallback"
  // Строки 121-138: GPS_PROVIDER (2000ms, 2f) и NETWORK_PROVIDER (3000ms, 5f) подключаются ВСЕГДА, даже если gmsStarted == true!
  ```
- **Корневая причина:** Переменная `gmsStarted` выставляется (строка 101), но далее никак не проверяется — нативные `GPS_PROVIDER` и `NETWORK_PROVIDER` регистрируются безусловно поверх GMS Fused.
- **Воздействие:** До **3 независимых доставок координат каждые 2–3 секунды**, одновременная постоянная работа GNSS RF-тракта, Fused-движка и Wi-Fi/Cell-сканера, 3× нагрузка на `LocationPointDao.insertPoint` и `MovementSegmentationEngine.ingest`.

### ISSUE-02: Отсутствие адаптивного режима при стоянке / сне (`PRIORITY_HIGH_ACCURACY` 24/7) и ноль аппаратных сенсоров
- **Статус:** Подтверждено в коде (подтверждено `grep` по всему `app/src/main/java`).
- **Где:** `app/src/main/java/com/example/domain/GpsLocationTracker.kt:88–90, 121–138`; `app/src/main/java/com/example/domain/MovementSegmentationEngine.kt:214–267`
- **Корневая причина:** Профиль локации жёстко зафиксирован на `PRIORITY_HIGH_ACCURACY` / 2500 мс / 2 м и `GPS_PROVIDER` 2000 мс / 2 м без переключения при входе в состояние `STATIONARY` (например, дом/офис/сон 8+ ч) и без `setMaxUpdateDelayMillis` (батчинг = 0). Не используются ни `ActivityRecognitionClient`, ни `GeofencingClient`, ни `SensorManager.TYPE_SIGNIFICANT_MOTION`.
- **Воздействие:** Круглосуточная работа GNSS-приёмника даже когда пользователь 8–10 часов неподвижен. В помещениях с плохим приёмом GPS-чип повышает усиление и ищет спутники непрерывно (высокий риск сильного ночного разряда батареи и дрейфа координат).

### ISSUE-03: Квадратичная амплификация SQLite I/O и JSON-сериализации на чекпоинтах (каждые 150 м или 60 с)
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/data/tracking/TrackingCoordinator.kt:205–208, 221–223, 482–624`; `app/src/main/java/com/example/domain/MovementSegmentationEngine.kt:767–768`; `app/src/main/java/com/example/data/local/RouteConverters.kt:12–33`
- **Детали:**
  1. Каждая входящая точка (до 3 раз в 2.5 с) запускает отдельную транзакцию `locationPointDao.insertPoint(pointEntity)` (строки 205–208).
  2. На чекпоинте (каждые `150 м` или `60 000 мс` — на машине каждые ~8 с!) `persistSegmentSync` вызывает `EnvironmentalEngine.analyzeRoute()` по всем точкам с начала поездки, затем Moshi с `KotlinJsonAdapterFactory()` (reflection!) заново сериализует весь список `List<RoutePoint>` в JSON-текст и перезаписывает всю строку `routes`.
  3. В том же чекпоинте `db.routeDao().getAllRoutesSync().take(6)` (строка 542) загружает и парсит JSON `points`/`segments` шести предыдущих маршрутов просто для проверки их `endTime`/`journeyId`.
- **Корневая причина:** Смешение потоковой таблицы точек и монолитного JSON-блоба `RouteEntity.points` в одной обновляемой строке.
- **Воздействие:** `O(N^2)` объём JSON-сериализации/записи за длинную поездку, износ флеш-памяти, повышенная нагрузка на GC и CPU, каскадная перезагрузка `RouteDao.getAllRoutes()`.

---

## HIGH (Высокая критичность)

### ISSUE-04: Неуправляемый 45-секундный сетевой поллер в `MainViewModel` (работает в фоне и на других вкладках)
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/ui/MainViewModel.kt:310, 487, 920–929`; `app/src/main/java/com/example/data/repository/AirQualityRepository.kt:23–24`; `app/src/main/java/com/example/data/api/OpenMeteoApi.kt:223`
- **Детали:** `periodicAirFetchJob` работает в `viewModelScope` с циклом `delay(45000)`, не проверяя ни видимость UI (`ProcessLifecycleOwner` / `ON_STOP`), ни активную вкладку (`currentTab == 0`), ни нахождение экрана в выключенном состоянии. По истечении короткого TTL (`5 мин`) запускает до 4 HTTP-запросов (Open-Meteo point + Sensor.Community 20km + Open-Meteo batch 5pt + Weather) для почасовых данных, которые обновляются раз в 60 мин.
- **Корневая причина:** Отсутствие lifecycle-aware сбора/таймера и завышенная частота опроса относительно серверного цикла обновлений (1 час).
- **Воздействие:** Пробуждение сотового/Wi-Fi модема и хвосты энергосостояния радиомодуля каждые 5 минут в фоне при свёрнутом приложении (~1 152 HTTP-запроса/сутки в 4-запросном режиме).

### ISSUE-05: Полная пересборка всех 9 GeoJSON-источников MapLibre при каждом обновлении GPS (~2 с)
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/ui/components/EcoMapView.kt:708–752, 1055–1191`
- **Детали:** Единый `LaunchedEffect` зависит одновременно от `currentLat`, `currentLon` и от всех тяжёлых слоёв (`greenZones`, `airGridSamples`, `points`, `alternativeRoutes`). При изменении `currentLat`/`currentLon` каждые 2–2.5 с `updateMapOverlays()` заново аллоцирует и сериализует `FeatureCollection` для всех 9 источников (`GREEN_ZONES_SOURCE`, `AQ_GRID_SOURCE`, `ALT_ROUTES_SOURCE` и др.), включая все полигоны Green Zones, вместо обновления одного `USER_SOURCE`.
- **Корневая причина:** Монолитная функция `updateMapOverlays` без гранулярных `LaunchedEffect` по источникам.
- **Воздействие:** Лишние аллокации десятков тысяч объектов `Point`/`Feature`, передача JSON/GeoJSON через JNI в `libmaplibre.so` каждые 2 секунды, рост CPU/GC и просадки FPS на карте при включённых Green Zones.

### ISSUE-06: Постоянный 5-секундный цикл поллинга `idleWatchdogJob` и 15-минутный `TrackingWatchdogWorker` с перепланированием будильников
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/data/tracking/TrackingCoordinator.kt:160–183`; `app/src/main/java/com/example/data/tracking/TrackingWatchdogWorker.kt:20–58`; `app/src/main/java/com/example/data/tracking/DailyReportScheduler.kt:38–77`
- **Детали:**
  1. `idleWatchdogJob` просыпается каждые `5000 мс` (`17 280 раз/сутки`) даже когда пользователь неподвижно спит или точки идут непрерывно.
  2. `TrackingWatchdogWorker` запускается каждые 15 мин (`96 раз/сутки`), открывает Room БД, вызывает `recoverUnprocessedPointsSync()`, `checkAndGenerateMissedReportsIfNeeded()`, и **каждый раз** перезаписывает задачу `WorkManager` (`ExistingWorkPolicy.REPLACE`) и будильник `AlarmManager.setExactAndAllowWhileIdle` на 22:00.
- **Корневая причина:** Polling-подход вместо одноразового отложенного таймера (schedule-on-movement) и избыточная частота перерегистрации ежедневного расписания.
- **Воздействие:** Лишние периодические пробуждения CPU и транзакции системного `JobScheduler`/`WorkManager` 24/7.

### ISSUE-07: Неактивные тяжёлые зависимости, отсутствие R8-минификации и 4 ABI в универсальном APK (67.64 МБ)
- **Статус:** Подтверждено в APK (`app-debug.apk`) и по коду (`grep` = 0 использований).
- **Где:** `app/build.gradle.kts:44–47, 95, 108, 110, 120–121`; `app/proguard-rules.pro`
- **Детали:**
  - `isMinifyEnabled = false` и `isCrunchPngs = false` в `release`.
  - В `app/src/main/java` **ни разу не используются**: `firebase-ai`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug`, `coil-compose`, `logging-interceptor`.
  - `material-icons-extended` и выключенный R8 раздули APK до **14 DEX-файлов (72.0 МБ несжатого DEX)**.
  - 4 архитектуры `libmaplibre.so` занимают **39.77 МБ** (из 67.64 МБ APK).
- **Воздействие:** Замедленный холодный старт (загрузка лишних DEX + автоинициализация Firebase/AppCheck/Recaptcha ContentProviders), избыточный объём памяти под классы и ресурсы на устройстве.

### ISSUE-08: Загрузка и редекодирование всей таблицы `routes` с JSON `points` при любом обновлении
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/data/local/RouteDao.kt:14–15, 38–39`; `app/src/main/java/com/example/ui/MainViewModel.kt:238–242`
- **Детали:** `RouteDao.getAllRoutes()` возвращает `Flow<List<RouteEntity>>` через `SELECT * FROM routes`, а `RouteEntity` содержит тяжёлые списки `points` и `segments`. Подписчик `savedRoutes` в `MainViewModel` работает через `WhileSubscribed(5000)`, пересоздаваясь и парся все маршруты при открытии истории/активности/настроек (а также на каждом 60-секундном чекпоинте, если экран истории открыт).
- **Воздействие:** Лаги UI при большой истории маршрутов (неделя–месяц), всплески памяти под десериализацию JSON.

---

## MEDIUM (Средняя критичность)

### ISSUE-09: Неиндексированные вычисления геометрии `O(N×M)` в `GreenZoneGeometryProcessor` и полное чтение кэша из Room
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/domain/GreenZoneGeometryProcessor.kt:525–905`; `app/src/main/java/com/example/data/repository/GreenZoneRepository.kt:338–348`
- **Детали:**
  - Перебор всех полигонов × всех дорог × всех водных объектов и зданий без bbox-проверки перед дорогой тригонометрией `haversineMeters` / `pointInPolygon`.
  - `findNearestCachedEntry()` выгружает все строки `green_zone_cache` (с полными JSON полигонов и обработанных зон) в память через `dao.getAllSnapshots()`.
  - Полигоны OSM не упрощаются (нет Douglas–Peucker), хранятся и рендерятся с избыточным числом вершин.
- **Воздействие:** Кратковременные скачки загрузки CPU и RAM при панорамировании карты в городе со включёнными Green Zones.

### ISSUE-10: Каскадные SQL-проверки `persistStaySync` каждые 2–3 с во время стоянки
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/data/tracking/TrackingCoordinator.kt:228–230, 405–469`
- **Детали:** Во время активной стоянки каждый новый GPS-фикс возвращает `activeStationaryStay`, что запускает корутину `persistStaySync`, блокировку `stayMutex`, выборку 200 последних стоянок (`stayDao.getRecentStaysSync()`) + `stayDao.getActiveStay()` до проверки, нужно ли вообще обновлять запись.
- **Воздействие:** Тысячи лишних чтений из SQLite за ночную/рабочую стоянку.

### ISSUE-11: Корневые `collectAsStateWithLifecycle()` в `MainActivity` и синхронная группировка в Compose `remember`
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/MainActivity.kt:93–125`; `app/src/main/java/com/example/ui/screens/HistoryScreen.kt:139–200`; `app/src/main/java/com/example/ui/screens/ActivityScreen.kt:126–195`
- **Детали:** `currentLocation` и `trackingState` (обновляются каждые 2–2.5 с) собраны в корневом composable `MainActivity`. Также `PlaceAndJourneyResolver.groupRoutesIntoJourneys` и подсчёт агрегатов выполняются в `remember` на главном потоке в `HistoryScreen`/`ActivityScreen`.
- **Воздействие:** Лишние проходы рекомпозиции корневого дерева UI каждые ~2 секунды при активной GPS-сессии.

### ISSUE-12: Четыре отдельных `OkHttpClient`, отсутствие HTTP-кэша на API и двойной запрос `Sensor.Community` в `GreenZoneRepository`
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/data/api/OpenMeteoApi.kt:202`; `OverpassApi.kt:98`; `RoutingAndGeocodingApi.kt:233`; `data/repository/GreenZoneRepository.kt:215–224`
- **Детали:** Лишь MapLibre-клиент использует дисковый `OkHttp Cache` (24 МБ). У Open-Meteo/Overpass/OSRM дискового кэша нет, пулы соединений раздельные, а `GreenZoneRepository` может повторно запрашивать `fetchNearbyPhysicalStations` и 5..10-точечный `fetchAirQualityBatch` следом за `fetchEnvironmentalData`.
- **Воздействие:** Дополнительные TLS-рукопожатия, лишние потоки OkHttp ConnectionPool и повторный сетевой трафик.

### ISSUE-13: Смешение симуляции навигации с продовым трекингом Room + `location_points`
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/ui/MainViewModel.kt:860–895`
- **Детали:** `startNavigation()` каждые `1400 мс` вызывает `onNewLocation(userLoc.copy(isMock = false))`, что записывает симулированные координаты маршрута в `location_points` и `TrackingCoordinator` как реальное перемещение пользователя.
- **Воздействие:** Засорение БД, ложные срабатывания сегментации и I/O-нагрузка при просмотре симуляции навигации.

### ISSUE-14: Большие растровые JPEG-файлы (~4.0 МБ) для мелких карточек списка
- **Статус:** Подтверждено по файлам ресурсов.
- **Где:** `app/src/main/res/drawable/img_place_*.jpg`, `img_settings_skyline.jpg`; `HistoryScreen.kt:456–503`
- **Детали:** Файлы до `1.1 МБ` каждый декодируются для миниатюр карточек в `LazyColumn` истории.
- **Воздействие:** Занимают место в APK и RAM (в `Bitmap` при декодировании без downsampling).

---

## LOW (Низкая критичность)

### ISSUE-15: `RouteConverters` без `@JsonClass(generateAdapter = true)` на моделях `RoutePoint` / `RouteSegment`
- **Статус:** Подтверждено в коде (`grep @JsonClass`).
- **Где:** `app/src/main/java/com/example/data/local/RouteConverters.kt:13`; `app/src/main/java/com/example/data/model/`
- **Детали:** Несмотря на подключённый `ksp(moshi-kotlin-codegen)`, часть моделей сериализуется через `KotlinJsonAdapterFactory()` (рефлексия) вместо кодогенерации.

### ISSUE-16: Повторный экземпляр `MapView` при открытии `RouteDetailDialog`
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/ui/screens/RouteDetailDialog.kt:146`
- **Детали:** Второе окно карты внутри `ModalBottomSheet` каждый раз создаёт/уничтожает новый нативный `MapView` + GL-поверхность (при этом основной `MapView` уже переведён в `onStop()`, но остаётся в памяти).

### ISSUE-17: Откат `LocationTrackingService` на главный поток (`Looper.getMainLooper()`) при получении GPS
- **Статус:** Подтверждено в коде.
- **Где:** `app/src/main/java/com/example/domain/GpsLocationTracker.kt:100, 127, 137`; `TrackingCoordinator.kt:191–243`
- **Детали:** `toRoutePoint()`, `EnvironmentalEngine.calculatePointExposure()` и `synchronized(engineLock) { segmentationEngine.ingest(...) }` исполняются синхронно на Main-потоке вместо фонового рабочего потока/очереди.
