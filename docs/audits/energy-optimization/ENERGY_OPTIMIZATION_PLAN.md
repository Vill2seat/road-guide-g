# Поэтапный план оптимизации энергопотребления Road Guide (`ENERGY_OPTIMIZATION_PLAN`)

Все рекомендации ниже строго сохраняют ключевую функциональность Road Guide: автоматический фоновый трекинг 24/7 при свёрнутом/закрытом приложении, определение остановок и стоянок, классификацию видов транспорта и мультимодальных поездок, отчёт в 22:00, Green Zones и экологические данные.

---

## Приоритизация фаз

- **Фаза 1 (P0 — Critical Quick Wins):** устранение тройного GPS-стека, остановка фонового 45с сетевого поллера, отказ от `while(delay(5000))` watchdog, перенос 9-слойного обновления карты на гранулярное.
- **Фаза 2 (P1 — Адаптивный трекинг и оптимизация БД):** введение State Machine + `ActivityRecognition` / `Geofencing`, батчевая вставка `location_points`, дельта-чекпоинты и лёгкая проекция `routes` для списков.
- **Фаза 3 (P2 — Сеть, геометрия и сборка/R8):** согласование TTL с почасовыми моделями, общий `OkHttpClient` с `Cache`, bbox-индексация в `GreenZoneGeometryProcessor`, очистка мёртвых зависимостей, включение R8 и ABI splits/AAB.
- **Фаза 4 (P3 — UI и память):** локализация `collectAsStateWithLifecycle`, вынос расчётов `HistoryScreen`/`ActivityScreen` из UI-потока, оптимизация `drawable/*.jpg` в WebP, изоляция симуляции навигации.

---

## Детальные карточки рекомендаций

### OPT-01: Арбитраж провайдеров геолокации (Fused как основной, LocationManager строго как fallback)
1. **Текущая реализация:** `startRealGps()` одновременно запускает `FusedLocationProviderClient` и безусловно добавляет `LocationManager.GPS_PROVIDER` и `LocationManager.NETWORK_PROVIDER`.
2. **Проблема:** Постоянная тройная подписка и до 3 дублирующих колбэков каждые 2–3 секунды; одновременно работают GMS Fused, raw GNSS и Wi-Fi/Cell.
3. **Где находится:** `app/src/main/java/com/example/domain/GpsLocationTracker.kt:83–155`.
4. **Почему тратит батарею / ресурсы:** Держит одновременно активными несколько аппаратных подсистем (GNSS baseband + Wi-Fi/Cell сканеры) и утраивает пробуждения CPU и записи в Room.
5. **Что изменить:** Если `gmsStarted == true` (GMS доступны и успешно приняли `requestLocationUpdates`), НЕ подключать `LocationManager.GPS_PROVIDER` и `NETWORK_PROVIDER`. Использовать `LocationManager` только как fallback при отсутствии GMS (Huawei/AOSP) или ошибке `gmsStarted == false`, а также забирать лишь `getLastKnownLocation()` при старте. Подключить `HandlerThread` / фоновый `Looper` вместо `Looper.getMainLooper()`.
6. **Ожидаемый эффект:** Снижение частоты GPS-колбэков, CPU-пробуждений и Room-транзакций на стартовом участке в ~2–3 раза (до 1 потока вместо 3), снижение одновременной нагрузки на радиомодуль/GNSS. *(Точные мА·ч замеряются на Pixel 9).*
7. **Побочные риски:** На прошивках с нестабильными GMS возможна временная задержка первого фикса — решается фолбэком: если через 15 с от Fused нет фикса, разово подключить `LocationManager`.
8. **Влияние на точность трекинга:** Положительное — исчезает перемешивание разнородных координат от Network (точность 30–100 м) и raw GPS поверх сглаженного Fused-потока; меньше ложных скачков скорости и дрейфа.
9. **Приоритет:** `P0 (Critical)`.

---

### OPT-02: Адаптивная машина состояний (Moving / Uncertain / Stationary) + ActivityRecognition + Geofence
1. **Текущая реализация:** `LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2500).setMinUpdateDistanceMeters(2f)` и `GPS_PROVIDER` работают с неизменной частотой 24/7.
2. **Проблема:** Во время многочасового пребывания дома, в офисе или ночью GNSS продолжает запрашиваться каждые 2.5 секунды.
3. **Где находится:** `app/src/main/java/com/example/domain/GpsLocationTracker.kt:88–90`, `app/src/main/java/com/example/domain/MovementSegmentationEngine.kt:214–267`, `app/src/main/java/com/example/data/tracking/TrackingCoordinator.kt:135–145`.
4. **Почему тратит батарею / ресурсы:** Постоянный активный приём спутников L1/L5 — главный потребитель энергии трекера; внутри зданий чип тратит максимум мощности на поиск слабых сигналов.
5. **Что изменить:** Ввести 3 профиля запросов геопозиции через `GpsLocationTracker.updatePowerProfile(...)`:
   - `MOVING`: `PRIORITY_HIGH_ACCURACY`, интервал `3000–5000 мс`, `minUpdateInterval = 2000 мс`, `minUpdateDistanceMeters = 5f`, `maxUpdateDelayMillis = 10_000L` (батчинг при свёрнутом приложении).
   - `UNCERTAIN` (пауза < 5 мин, светофор, ожидание транспорта): `PRIORITY_HIGH_ACCURACY`, интервал `8000–10000 мс`, `minUpdateDistanceMeters = 8f`.
   - `STATIONARY` (подтверждённая стоянка ≥ 5 мин, `StayEntity`): переключение Fused на `PRIORITY_BALANCED_POWER_ACCURACY` с интервалом `60_000–120_000 мс` и `minUpdateDistanceMeters = 35f` + регистрация выходного **Geofence** радиусом `80–100 м` вокруг якоря стоянки + подписка на **Activity Recognition Transition API** (`WALKING/RUNNING/ON_BICYCLE/IN_VEHICLE ENTER`). При срабатывании Geofence EXIT или Activity Transition — мгновенный возврат в `MOVING`.
6. **Ожидаемый эффект:** Радикальное сокращение времени активного GNSS-радио в ночные и рабочие часы (с 24 ч/сут до реального времени поездок/прогулок — при типичном дне с 1–2 ч дороги это ~90% сокращение активного времени GNSS).
7. **Побочные риски:** Первые 50–100 м выхода из дома до срабатывания Geofence/Transition могут записаться с задержкой 5–15 с; требуется обработка разрешения `ACTIVITY_RECOGNITION` (API 29+) с мягким fallback на `PRIORITY_BALANCED_POWER_ACCURACY` 60 с при отказе пользователя.
8. **Влияние на точность трекинга:** Минимальное в начале поездки (первую точку якоря стоянки можно подставлять как старт поездки), нулевое — на маршруте, положительное — исчезает ночной GPS-дрейф и фантомные маршруты по квартире.
9. **Приоритет:** `P0 (Critical)`.

---

### OPT-03: Lifecycle-aware остановка `periodicAirFetchJob` и разделение карты/фона
1. **Текущая реализация:** `startPeriodicAirUpdates()` бесконечно крутит `while (isActive) { delay(45000); fetchEnvironmentalData(...) }` в `viewModelScope`.
2. **Проблема:** Продолжает работать, когда приложение свёрнуто или пользователь на других вкладках, раз в 5 мин (по TTL) будит модем для 4 HTTP-запросов.
3. **Где находится:** `app/src/main/java/com/example/ui/MainViewModel.kt:310, 487, 920–929`; `app/src/main/java/com/example/MainActivity.kt`.
4. **Почему тратит батарею / ресурсы:** Каждый сетевой цикл переводит сотовый/Wi-Fi радиомодуль в активное состояние с последующим "хвостом" энергопотребления (radio tail energy) на 5–15 секунд.
5. **Что изменить:** Останавливать `periodicAirFetchJob` при переходе приложения в `ON_STOP` (`ProcessLifecycleOwner` или `LifecycleEventObserver` в UI/Activity) и на неактивных вкладках (`currentTab != 0`), когда нет активной сессии экрана карты. Обновлять фоновые данные о воздухе для записи маршрута только **раз в 30–60 минут** при реальном перемещении > 2 км (через ленивый check внутри `TrackingCoordinator` или при открытии приложения).
6. **Ожидаемый эффект:** Полное устранение фонового сетевого поллинга (~1 920 пробуждений таймера и до ~1 152 HTTP-запросов в сутки при свёрнутом приложении).
7. **Побочные риски:** При долгом (2+ часа) непрерывном пешем трекинге без открытия экрана качество воздуха может устареть на 30–60 мин — легко закрывается единичным обновлением раз в 45–60 мин только в состоянии `MOVING`.
8. **Влияние на точность трекинга:** Не влияет на GPS и сегментацию; точность экспозиции сохраняется, т.к. CAMS-модель Open-Meteo всё равно обновляется раз в час.
9. **Приоритет:** `P0 (Critical)`.

---

### OPT-04: Разделение GeoJSON-слоёв в `EcoMapView` (обновление `USER_SOURCE` отдельно от Green Zones и маршрутов)
1. **Текущая реализация:** Единый `LaunchedEffect` на все 14 параметров вызывает `updateMapOverlays()`, заново генерируя `FeatureCollection` для всех 9 источников MapLibre при изменении `currentLat`/`currentLon`.
2. **Проблема:** Каждые 2–2.5 с при движении или дрейфе пересобираются сотни/тысячи координат полигонов Green Zones, CAMS-сеток и альтернативных маршрутов.
3. **Где находится:** `app/src/main/java/com/example/ui/components/EcoMapView.kt:708–752, 1055–1191`.
4. **Почему тратит батарею / ресурсы:** Постоянные аллокации на JVM, JSON/GeoJSON сериализация внутри `FeatureCollection.fromFeatures` и передача через JNI в C++ ядро MapLibre каждые 2 секунды.
5. **Что изменить:** Разбить `LaunchedEffect` и `updateMapOverlays` на независимые эффекты:
   - Эффект 1 (`loadedStyle, currentLat, currentLon`): обновляет **только** `MapLibreLayerIds.USER_SOURCE` (1 `Point`).
   - Эффект 2 (`loadedStyle, greenZones, showGreenZones, selectedGreenZoneId`): обновляет только `GREEN_ZONES_SOURCE` и `GREEN_ZONES_SELECTED_SOURCE` (и только при смене списка/выбора).
   - Эффект 3 (`loadedStyle, airGridSamples`): только `AQ_GRID_SOURCE` / `AQ_STATION_SOURCE`.
   - Эффект 4 (`loadedStyle, points, alternativeRoutes, selectedRouteId, origin/dest`): только маршруты и маркеры А/Б.
6. **Ожидаемый эффект:** Снижение CPU/GC-нагрузки при открытой карте на ~80–95% на каждый GPS-тик, плавный скроллинг карты с включёнными Green Zones.
7. **Побочные риски:** Минимальные; нужно аккуратно проверять `ensureRoadGuideLayers(activeStyle)` перед обновлением любого из источников после смены стиля.
8. **Влияние на точность трекинга:** Не влияет (чисто визуальный рендеринг).
9. **Приоритет:** `P0 (Critical)`.

---

### OPT-05: Замена бесконечного 5-секундного `idleWatchdogJob` на событийный таймер простоя и оптимизация `TrackingWatchdogWorker`
1. **Текущая реализация:** `idleWatchdogJob` крутит `while (isActive) { delay(5000) }` 24/7. `TrackingWatchdogWorker` каждые 15 мин пересоздаёт `DailyReportScheduler`.
2. **Проблема:** Постоянные пробуждения корутины каждые 5 секунд даже при отсутствии активного движения; перевызов `AlarmManager`/`WorkManager.REPLACE` каждые 15 мин.
3. **Где находится:** `app/src/main/java/com/example/data/tracking/TrackingCoordinator.kt:160–183`; `app/src/main/java/com/example/data/tracking/TrackingWatchdogWorker.kt:20–58`; `app/src/main/java/com/example/data/tracking/DailyReportScheduler.kt:24–80`.
4. **Почему тратит батарею / ресурсы:** Избыточные таймеры корутин (17 280/сутки) + лишние IPC-вызовы в системные сервисы AlarmManager/JobScheduler (96/сутки).
5. **Что изменить:**
   - Вместо бесконечного `while(delay(5000))` при подтверждении активного сегмента (`hasConfirmedMovement == true`) запускать **одноразовый отменяемый таймер** `delay(STATIONARY_STOP_TIMEOUT_MS + 1000L)`, который сбрасывается при следующем движущемся фиксе (`scheduleIdleTimeoutIfMoving()`), и полностью отключается в состоянии покоя.
   - В `DailyReportScheduler.scheduleNextDailyReport` использовать `ExistingWorkPolicy.KEEP` (или проверять сохраненный `lastScheduledDateKey` в SharedPreferences) вместо `REPLACE` каждые 15 минут.
   - Увеличить период `TrackingWatchdogWorker` с 15 до **30–60 минут** (либо с `RequiresBatteryNotLow = false` только на восстановление при падении сервиса, так как `START_STICKY` + `onTaskRemoved` 3с уже покрывают выгрузку).
6. **Ожидаемый эффект:** Полное обнуление 17 280 суточных тиков в состоянии покоя и сокращение фоновых WorkManager-запусков на 50–75%.
7. **Побочные риски:** Если системный таймер задержится на пару секунд в глубоком Doze, финализация сегмента произойдёт при следующем пробуждении или в 22:00 — логика `recoverUnprocessedPointsSync` корректно это восстанавливает.
8. **Влияние на точность трекинга:** Не влияет; временные метки точек и стоп-таймаут (`5 мин`) остаются прежними.
9. **Приоритет:** `P0 (Critical)`.

---

### OPT-06: Батчевая запись `location_points`, отказ от квадратичной перезаписи `routes.points` и лёгкая DAO-проекция для UI
1. **Текущая реализация:**
   - Каждая GPS-точка вставляется отдельной Room-транзакцией (`insertPoint`).
   - Каждые 150 м или 60 с `persistSegmentSync` пересобирает JSON всех точек с начала маршрута (`upsertRoute`), а `RouteDao.getAllRoutes()` перечитывает всю таблицу с JSON для UI, плюс `stayDao.getRecentStaysSync()` вызывается на каждый стационарный фикс.
2. **Проблема:** `O(N^2)` сериализация JSON через reflection (`KotlinJsonAdapterFactory`), частые WAL fsync-операции и повторная десериализация всей истории на UI-потоке/корутинах.
3. **Где находится:** `app/src/main/java/com/example/data/tracking/TrackingCoordinator.kt:205–208, 405–624`; `app/src/main/java/com/example/data/local/RouteDao.kt:14–15, 38–39`; `app/src/main/java/com/example/data/local/RouteConverters.kt:12–33`.
4. **Почему тратит батарею / ресурсы:** Частые записи на флеш-память не дают UFS-контроллеру и CPU уйти в глубокий C-state, а квадратичная JSON-сериализация с reflection нагружает CPU и GC.
5. **Что изменить:**
   - Буферизировать `LocationPointEntity` в памяти (`ArrayDeque`) и сбрасывать пакетом через `locationPointDao.insertPoints(batch)` раз в **15–30 секунд** или при накоплении **10 точек**, а также при паузе/чекпоинте/финализации (`onDestroy`/flush).
   - На чекпоинтах (увеличить шаг до **500 м / 180 с**) НЕ перезаписывать всю историю JSON или хранить точки активного/завершённого маршрута по `segmentUuid` в `location_points` (или отдельной нормализованной таблице), а в `routes` на чекпоинте обновлять только **метаданные** (длительность, дистанция, средняя скорость, статус). Полный JSON/полилинию собирать 1 раз при финализации сегмента (и по запросу в `RouteDetailDialog`).
   - Ввести `@Dao` проекцию `RouteSummaryTuple` (без `points` и `segments` JSON!) для `HistoryScreen`, `ActivityScreen` и проверки соседних маршрутов в `persistSegmentSync`.
   - В `persistStaySync` кэшировать `activeStayRecord` и последний `endTimeMs` в памяти, избегая SQL-запросов `getRecentStaysSync()` чаще 1 раза в 60 с при неизменной стоянке.
   - Добавить `@JsonClass(generateAdapter = true)` к `RoutePoint`, `RouteSegment` и убрать `KotlinJsonAdapterFactory`.
6. **Ожидаемый эффект:** Снижение числа SQLite-транзакций на ~85–90%, устранение квадратичного `O(N^2)` CPU/IO роста на длинных поездках на авто/автобусе, мгновенное открытие вкладок «Перемещения» и «Активность».
7. **Побочные риски:** При внезапном kernel panic / жестком отключении питания устройства могут потеряться до 15–30 секунд не сброшенного RAM-буфера (при `onTaskRemoved` / `onDestroy` / низком заряде буфер сбрасывается принудительно).
8. **Влияние на точность трекинга:** Нулевое — все точки сохраняются с исходными координатами и метками времени.
9. **Приоритет:** `P1 (High)`.

---

### OPT-07: Согласование сетевого TTL с почасовыми моделями (30–60 мин), HTTP-кэш и дедупликация запросов
1. **Текущая реализация:** TTL для `AirQualityRepository` и `Weather` равен **5 минут**, `GreenZoneRepository` и `fetchEnvironmentalData` имеют отдельные некэшируемые `OkHttpClient`, и возможен дублирующий вызов `Sensor.Community` + `AirQualityBatch`.
2. **Проблема:** Почасовые атмосферные данные CAMS/Open-Meteo перезапрашиваются до 12 раз в час с 4 HTTP-запросами за цикл.
3. **Где находится:** `app/src/main/java/com/example/data/repository/AirQualityRepository.kt:23–26`; `app/src/main/java/com/example/data/api/OpenMeteoApi.kt:202, 223`; `app/src/main/java/com/example/data/repository/GreenZoneRepository.kt:215–224`.
4. **Почему тратит батарею / ресурсы:** Частые пробуждения Wi-Fi/LTE модема и лишние TLS-сессии.
5. **Что изменить:**
   - Увеличить `POINT_CACHE_TTL_MS`, `GRID_CACHE_TTL_MS` и `WEATHER_CACHE_TTL_MS` с 5 мин до **30 минут** (или выровнять до ближайшего следующего часа CAMS + jitter, сохранив явную кнопку `forceRefresh = true` по нажатию пользователя).
   - Объединить `OkHttpClient` (через `sharedHttpClient` с общим `ConnectionPool` и дисковым `Cache` 10 МБ для Open-Meteo/OSRM/Nominatim).
   - Переиспользовать уже полученную сетку CAMS и список станций `Sensor.Community` между `fetchEnvironmentalData` и `GreenZoneRepository`, не вызывая их повторно при совпадающем районе (< 3 км и < 30 мин).
6. **Ожидаемый эффект:** Снижение фонового/активного сетевого трафика и радиопробуждений Open-Meteo/Sensor.Community в ~6 раз.
7. **Побочные риски:** При ручном ожидании мгновенного обновления погоды/AQI работает явный `forceRefresh = true` по свайпу/нажатию.
8. **Влияние на точность трекинга:** Не влияет на GPS; экологическая оценка маршрута остаётся точной в пределах часовой гранулярности CAMS.
9. **Приоритет:** `P1 (High)`.

---

### OPT-08: Оптимизация сборки: удаление неиспользуемых библиотек, включение R8 и ABI Splits / AAB
1. **Текущая реализация:** `isMinifyEnabled = false`, `material-icons-extended`, неиспользуемые `firebase-ai`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug`, `coil-compose`, `logging-interceptor`, 4 ABI в одном APK (67.64 МБ, 14 DEX).
2. **Проблема:** Раздутый APK, лишние DEX-файлы, автозапуск неиспользуемых Firebase/Recaptcha провайдеров при старте приложения.
3. **Где находится:** `app/build.gradle.kts:44–47, 85–130`; `app/proguard-rules.pro`.
4. **Почему тратит батарею / ресурсы:** Замедляет холодный запуск (`WorkManager`/приёмники при пробуждении в фоне тоже оплачивают инициализацию `Application` + `ContentProvider`!), увеличивает потребление RAM под байткод и кэш классов.
5. **Что изменить:**
   - Закомментировать/удалить неиспользуемые `firebase-ai`, `firebase-appcheck-recaptcha`, `firebase-appcheck-debug`, `coil-compose`, `logging-interceptor`.
   - Заменить `material-icons-extended` на ~35 нужных векторных иконок (или включить `isMinifyEnabled = true` + `isShrinkResources = true` для `release` с правилами keep для Moshi/MapLibre/Room/Retrofit).
   - Настроить `splits { abi { ... } }` или сборку через App Bundle (`.aab`), чтобы на Pixel 9 попадал только `arm64-v8a` (~10.5 МБ `libmaplibre.so` вместо 39.77 МБ).
6. **Ожидаемый эффект:** Уменьшение APK на **55–75%** (ориентировочно до ~15–22 МБ на `arm64-v8a`), сокращение DEX с 14 до 1–3 файлов, ускорение холодного запуска в фоне (`BootAndTimeChangeReceiver`, `DailyReportWorker`).
7. **Побочные риски:** При включении R8 необходимо обязательно протестировать ProGuard-правила для Moshi-моделей, Retrofit-интерфейсов и нативных JNI-вызовов MapLibre.
8. **Влияние на точность трекинга:** Отсутствует.
9. **Приоритет:** `P2 (Medium)`.

---

### OPT-09: Пространственное bbox-отсечение в `GreenZoneGeometryProcessor`, упрощение полигонов и оптимизация Room-кэша Green Zones
1. **Текущая реализация:** `O(N×M)` перебор без bbox-фильтра, `dao.getAllSnapshots()` тянет все JSON-блобы из SQLite, сырые полигоны передаются в MapLibre целиком.
2. **Проблема:** Повышенный CPU и аллокации при загрузке/панорамировании Green Zones.
3. **Где находится:** `app/src/main/java/com/example/domain/GreenZoneGeometryProcessor.kt:525–905`; `app/src/main/java/com/example/data/repository/GreenZoneRepository.kt:338–348`.
4. **Почему тратит батарею / ресурсы:** Лишние тысячи тригонометрических вызовов `haversineMeters` и чтение мегабайт JSON из SQLite при каждом сдвиге карты.
5. **Что изменить:**
   - Предвычислять `GeoBoundingBox` для каждого полигона/дороги и пропускать пары с непересекающимися/удалёнными bbox до расчёта `haversineMeters` и пересечений отрезков.
   - Применять лёгкое упрощение Douglas–Peucker (допуск ~2–3 м) после `processOsmEnvironment` — сократит число вершин и размер JSON в Room/MapLibre на 50–80%.
   - В `GreenZoneDao` сделать лёгкий запрос только `(viewportKey, centerLat, centerLon, airFetchedAtMs)` без JSON-полей, и загружать полный `GreenZoneCacheEntity` только по найденному `viewportKey`.
6. **Ожидаемый эффект:** Ускорение обработки Green Zones и снижение пиковой памяти RAM/SQLite при просмотре карты в несколько раз.
7. **Побочные риски:** При допуске 2–3 м визуальная точность парковых границ на масштабе 15–17 практически неотличима; слишком грубый допуск (>10 м) не использовать.
8. **Влияние на точность трекинга:** Не влияет (касается только визуализации и оценки зелёных зон).
9. **Приоритет:** `P2 (Medium)`.

---

### OPT-10: Локализация `StateFlow` в Compose, оптимизация ресурсов изображений и изоляция симуляции навигации
1. **Текущая реализация:** `MainActivity` собирает 25+ `StateFlow` в корне; `HistoryScreen`/`ActivityScreen` группируют поездки на UI-потоке; JPG-картинки весят по 1 МБ; `startNavigation` шлёт фейковые координаты в продовый `onNewLocation`.
2. **Проблема:** Частые корневые рекомпозиции каждые 2 с, всплески bitmap-памяти, засорение БД при симуляции.
3. **Где находится:** `app/src/main/java/com/example/MainActivity.kt:93–125`; `HistoryScreen.kt:139–200, 456–503`; `ActivityScreen.kt:126–195`; `MainViewModel.kt:860–895`; `app/src/main/res/drawable/img_*.jpg`.
4. **Почему тратит батарею / ресурсы:** Частые проходы рекомпозиции и перерисовки на CPU/GPU; лишнее декодирование мегабайтных JPG.
5. **Что изменить:**
   - Собирать `currentLocation` и `trackingState` непосредственно внутри дочерних компонентов, которым они нужны (или передавать стабильные лямбды `() -> State`), чтобы `HistoryScreen`/`SettingsScreen` не рекомпозировались каждые 2 с.
   - Перенести `groupRoutesIntoJourneys` и подсчёт статистики во `ViewModel` (`mapLatest` на `Dispatchers.Default`).
   - Сжать `img_place_*.jpg` и `img_settings_skyline.jpg` в WebP (макс. 600–800 px по ширине, ~30–60 КБ вместо 1.1 МБ).
   - Отделить симулированную навигацию (`_navigationSimulatedLocation`) от `TrackingCoordinator.onNewLocation`, чтобы тест-маршруты не писались в реальную историю.
6. **Ожидаемый эффект:** Плавный UI без джиттера, экономия ~3.5 МБ APK и десятков МБ heap под Bitmap, чистая история.
7. **Побочные риски:** Минимальные при аккуратном пробросе состояний.
8. **Влияние на точность трекинга:** Положительное — реальные треки перестанут смешиваться с симуляцией навигации.
9. **Приоритет:** `P3 (Low)` (для UX/памяти) / `P2` для изоляции симуляции.
