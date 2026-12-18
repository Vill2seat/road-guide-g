package com.example.domain

enum class AppLanguage(val code: String, val title: String, val flag: String) {
    ENGLISH("en", "English", "🇬🇧"),
    RUSSIAN("ru", "Русский", "🇷🇺"),
    GERMAN("de", "Deutsch", "🇩🇪"),
    FRENCH("fr", "Français", "🇫🇷"),
    SPANISH("es", "Español", "🇪🇸")
}

enum class AppThemeMode(val titleEn: String, val titleRu: String) {
    LIGHT("Light Theme", "Светлая тема"),
    DARK("Dark Theme (Move Green)", "Тёмная тема (Move Green)")
}

object AppStrings {
    fun appTitle(lang: AppLanguage): String = "Road Guide"
    
    fun appSubtitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Eco Timeline & Navigator"
        AppLanguage.RUSSIAN -> "Эко-таймлайн и навигатор"
        AppLanguage.GERMAN -> "Öko-Timeline & Navigator"
        AppLanguage.FRENCH -> "Éco-chronologie & Navigateur"
        AppLanguage.SPANISH -> "Eco-cronología y Navegador"
    }

    // Tabs
    fun tabTracker(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Tracker"
        AppLanguage.RUSSIAN -> "Трекер"
        AppLanguage.GERMAN -> "Tracker"
        AppLanguage.FRENCH -> "Traqueur"
        AppLanguage.SPANISH -> "Rastreador"
    }
    fun tabEcoRoutes(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Eco Routes"
        AppLanguage.RUSSIAN -> "Эко-маршруты"
        AppLanguage.GERMAN -> "Öko-Routen"
        AppLanguage.FRENCH -> "Éco-itinéraires"
        AppLanguage.SPANISH -> "Rutas ecológicas"
    }
    fun tabTimeline(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Timeline"
        AppLanguage.RUSSIAN -> "Таймлайн"
        AppLanguage.GERMAN -> "Verlauf"
        AppLanguage.FRENCH -> "Historique"
        AppLanguage.SPANISH -> "Cronología"
    }
    fun tabMonitor(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Eco Monitor"
        AppLanguage.RUSSIAN -> "Эко-монитор"
        AppLanguage.GERMAN -> "Öko-Monitor"
        AppLanguage.FRENCH -> "Éco-moniteur"
        AppLanguage.SPANISH -> "Eco-monitor"
    }

    // Timeline badge & status
    fun timelineActive(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Timeline Active • Auto-tracking"
        AppLanguage.RUSSIAN -> "Таймлайн активен • Автозапись"
        AppLanguage.GERMAN -> "Verlauf aktiv • Auto-Aufzeichnung"
        AppLanguage.FRENCH -> "Chronologie active • Suivi auto"
        AppLanguage.SPANISH -> "Cronología activa • Registro auto"
    }

    fun noData(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "No data"
        AppLanguage.RUSSIAN -> "Нет данных"
        AppLanguage.GERMAN -> "Keine Daten"
        AppLanguage.FRENCH -> "Aucune donnée"
        AppLanguage.SPANISH -> "Sin datos"
    }

    fun searchingGps(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Searching for GPS..."
        AppLanguage.RUSSIAN -> "Поиск спутников GPS..."
        AppLanguage.GERMAN -> "GPS-Signal wird gesucht..."
        AppLanguage.FRENCH -> "Recherche du signal GPS..."
        AppLanguage.SPANISH -> "Buscando señal GPS..."
    }

    // Search bar
    fun searchAddressPlaceholder(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Search destination to plan eco route..."
        AppLanguage.RUSSIAN -> "Поиск адреса или места для эко-маршрута..."
        AppLanguage.GERMAN -> "Ziel suchen, um Öko-Route zu planen..."
        AppLanguage.FRENCH -> "Rechercher une destination pour l'itinéraire éco..."
        AppLanguage.SPANISH -> "Buscar destino para planificar ruta ecológica..."
    }

    fun planEcoRouteAction(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Plan Eco Route"
        AppLanguage.RUSSIAN -> "Построить эко-маршрут"
        AppLanguage.GERMAN -> "Öko-Route planen"
        AppLanguage.FRENCH -> "Planifier l'itinéraire"
        AppLanguage.SPANISH -> "Planificar ruta"
    }

    // Gestures hints
    fun swipeDownHint(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Swipe down to collapse blocks & use full map"
        AppLanguage.RUSSIAN -> "Смахните вниз, чтобы свернуть блоки и открыть карту"
        AppLanguage.GERMAN -> "Nach unten wischen, um Blöcke zu minimieren"
        AppLanguage.FRENCH -> "Glissez vers le bas pour réduire les blocs"
        AppLanguage.SPANISH -> "Desliza hacia abajo para minimizar bloques"
    }
    fun swipeUpHint(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Swipe up or tap to expand environmental info"
        AppLanguage.RUSSIAN -> "Смахните вверх или нажмите, чтобы открыть инфо"
        AppLanguage.GERMAN -> "Nach oben wischen für Umweltdetails"
        AppLanguage.FRENCH -> "Glissez vers le haut pour les infos environnementales"
        AppLanguage.SPANISH -> "Desliza hacia arriba para ver datos ambientales"
    }

    // Stats
    fun todayDistance(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Today's Distance"
        AppLanguage.RUSSIAN -> "Дистанция за сегодня"
        AppLanguage.GERMAN -> "Heutige Distanz"
        AppLanguage.FRENCH -> "Distance aujourd'hui"
        AppLanguage.SPANISH -> "Distancia de hoy"
    }
    fun activeTime(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Active Time"
        AppLanguage.RUSSIAN -> "Время в пути"
        AppLanguage.GERMAN -> "Aktive Zeit"
        AppLanguage.FRENCH -> "Temps actif"
        AppLanguage.SPANISH -> "Tiempo activo"
    }
    fun speed(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Current Speed"
        AppLanguage.RUSSIAN -> "Текущая скорость"
        AppLanguage.GERMAN -> "Geschwindigkeit"
        AppLanguage.FRENCH -> "Vitesse actuelle"
        AppLanguage.SPANISH -> "Velocidad actual"
    }

    // Weather
    fun weatherTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Live Weather & Dispersion"
        AppLanguage.RUSSIAN -> "Погода и рассеивание"
        AppLanguage.GERMAN -> "Wetter & Ausbreitungsbedingungen"
        AppLanguage.FRENCH -> "Météo et dispersion"
        AppLanguage.SPANISH -> "Clima y dispersión"
    }
    fun humidity(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Humidity"
        AppLanguage.RUSSIAN -> "Влажность"
        AppLanguage.GERMAN -> "Luftfeuchtigkeit"
        AppLanguage.FRENCH -> "Humidité"
        AppLanguage.SPANISH -> "Humedad"
    }
    fun wind(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Wind"
        AppLanguage.RUSSIAN -> "Ветер"
        AppLanguage.GERMAN -> "Wind"
        AppLanguage.FRENCH -> "Vent"
        AppLanguage.SPANISH -> "Viento"
    }
    fun precipitation(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Precipitation"
        AppLanguage.RUSSIAN -> "Осадки"
        AppLanguage.GERMAN -> "Niederschlag"
        AppLanguage.FRENCH -> "Précipitations"
        AppLanguage.SPANISH -> "Precipitación"
    }

    // Exposure score
    fun exposureTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Environmental Exposure"
        AppLanguage.RUSSIAN -> "Экологическое воздействие"
        AppLanguage.GERMAN -> "Umweltbelastung"
        AppLanguage.FRENCH -> "Exposition environnementale"
        AppLanguage.SPANISH -> "Exposición ambiental"
    }

    fun exposureCategoryLow(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Low Exposure (Favorable)"
        AppLanguage.RUSSIAN -> "Низкое воздействие (Благоприятно)"
        AppLanguage.GERMAN -> "Geringe Belastung (Günstig)"
        AppLanguage.FRENCH -> "Faible exposition (Favorable)"
        AppLanguage.SPANISH -> "Baja exposición (Favorable)"
    }
    fun exposureCategoryModerate(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Moderate Exposure"
        AppLanguage.RUSSIAN -> "Умеренное воздействие"
        AppLanguage.GERMAN -> "Mäßige Belastung"
        AppLanguage.FRENCH -> "Exposition modérée"
        AppLanguage.SPANISH -> "Exposición moderada"
    }
    fun exposureCategoryHigh(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Elevated Exposure (Unfavorable)"
        AppLanguage.RUSSIAN -> "Повышенное воздействие (Неблагоприятно)"
        AppLanguage.GERMAN -> "Erhöhte Belastung (Ungünstig)"
        AppLanguage.FRENCH -> "Exposition élevée (Défavorable)"
        AppLanguage.SPANISH -> "Exposición elevada (Desfavorable)"
    }
    fun exposureCategorySevere(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Severe / Hazardous Exposure"
        AppLanguage.RUSSIAN -> "Опасное загрязнение"
        AppLanguage.GERMAN -> "Gefährliche Belastung"
        AppLanguage.FRENCH -> "Exposition dangereuse"
        AppLanguage.SPANISH -> "Exposición peligrosa"
    }

    // Telemetry & Pollutants
    fun livePollutants(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Live Pollutant Telemetry"
        AppLanguage.RUSSIAN -> "Текущие показатели загрязнителей"
        AppLanguage.GERMAN -> "Echtzeit-Schadstoffmessungen"
        AppLanguage.FRENCH -> "Télémétrie des polluants en direct"
        AppLanguage.SPANISH -> "Telemetría de contaminantes en vivo"
    }

    // Settings
    fun settingsTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Settings & Preferences"
        AppLanguage.RUSSIAN -> "Настройки и параметры"
        AppLanguage.GERMAN -> "Einstellungen & Optionen"
        AppLanguage.FRENCH -> "Paramètres & Préférences"
        AppLanguage.SPANISH -> "Ajustes y preferencias"
    }
    fun languageTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "App Language"
        AppLanguage.RUSSIAN -> "Язык приложения"
        AppLanguage.GERMAN -> "App-Sprache"
        AppLanguage.FRENCH -> "Langue de l'application"
        AppLanguage.SPANISH -> "Idioma de la aplicación"
    }
    fun themeTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Appearance Theme"
        AppLanguage.RUSSIAN -> "Тема оформления"
        AppLanguage.GERMAN -> "Erscheinungsbild"
        AppLanguage.FRENCH -> "Thème d'affichage"
        AppLanguage.SPANISH -> "Tema de apariencia"
    }
    fun metricUnitsTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Metric Units (km, °C)"
        AppLanguage.RUSSIAN -> "Метрическая система (км, °C)"
        AppLanguage.GERMAN -> "Metrisches System (km, °C)"
        AppLanguage.FRENCH -> "Système métrique (km, °C)"
        AppLanguage.SPANISH -> "Sistema métrico (km, °C)"
    }
    fun alertsTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Air Quality Alerts"
        AppLanguage.RUSSIAN -> "Уведомления о качестве воздуха"
        AppLanguage.GERMAN -> "Luftqualitäts-Warnungen"
        AppLanguage.FRENCH -> "Alertes de qualité de l'air"
        AppLanguage.SPANISH -> "Alertas de calidad del aire"
    }

    fun parksZone(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Parks & Green Canopies"
        AppLanguage.RUSSIAN -> "Парки и зелёные зоны"
        AppLanguage.GERMAN -> "Parks & Grünflächen"
        AppLanguage.FRENCH -> "Parcs et espaces verts"
        AppLanguage.SPANISH -> "Parques y áreas verdes"
    }
    fun trafficZone(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Road Traffic (NO₂)"
        AppLanguage.RUSSIAN -> "Автотрассы (NO₂)"
        AppLanguage.GERMAN -> "Straßenverkehr (NO₂)"
        AppLanguage.FRENCH -> "Circulation routière (NO₂)"
        AppLanguage.SPANISH -> "Tráfico vial (NO₂)"
    }
    fun industrialZone(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Industrial Zones"
        AppLanguage.RUSSIAN -> "Промзоны"
        AppLanguage.GERMAN -> "Industriegebiete"
        AppLanguage.FRENCH -> "Zones industrielles"
        AppLanguage.SPANISH -> "Zonas industriales"
    }

    // Map style switch
    fun mapStyleVoyager(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Street Map"
        AppLanguage.RUSSIAN -> "Карта улиц"
        AppLanguage.GERMAN -> "Straßenkarte"
        AppLanguage.FRENCH -> "Carte des rues"
        AppLanguage.SPANISH -> "Mapa de calles"
    }
    fun mapStyleOsm(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "OpenStreetMap"
        AppLanguage.RUSSIAN -> "OpenStreetMap"
        AppLanguage.GERMAN -> "OpenStreetMap"
        AppLanguage.FRENCH -> "OpenStreetMap"
        AppLanguage.SPANISH -> "OpenStreetMap"
    }

    // Simulation
    fun gpsSimulation(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "GPS Simulation Mode (testing)"
        AppLanguage.RUSSIAN -> "Режим симуляции GPS (для тестов)"
        AppLanguage.GERMAN -> "GPS-Simulationsmodus (Test)"
        AppLanguage.FRENCH -> "Mode simulation GPS (test)"
        AppLanguage.SPANISH -> "Modo de simulación GPS (prueba)"
    }

    // History screen
    fun historyTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Timeline History"
        AppLanguage.RUSSIAN -> "История перемещений"
        AppLanguage.GERMAN -> "Verlaufshistorie"
        AppLanguage.FRENCH -> "Historique des déplacements"
        AppLanguage.SPANISH -> "Historial de trayectos"
    }
    fun historySubtitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Review your recorded journeys and environmental exposure"
        AppLanguage.RUSSIAN -> "Просмотр записанных маршрутов и экологического воздействия"
        AppLanguage.GERMAN -> "Aufgezeichnete Fahrten und Umweltbelastungen überprüfen"
        AppLanguage.FRENCH -> "Consultez vos trajets enregistrés et votre exposition"
        AppLanguage.SPANISH -> "Revisa tus trayectos registrados y la exposición ambiental"
    }
    fun totalDistance(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Total Distance"
        AppLanguage.RUSSIAN -> "Общая дистанция"
        AppLanguage.GERMAN -> "Gesamtdistanz"
        AppLanguage.FRENCH -> "Distance totale"
        AppLanguage.SPANISH -> "Distancia total"
    }
    fun averageExposure(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Average Exposure"
        AppLanguage.RUSSIAN -> "Среднее воздействие"
        AppLanguage.GERMAN -> "Durchschnittl. Belastung"
        AppLanguage.FRENCH -> "Exposition moyenne"
        AppLanguage.SPANISH -> "Exposición media"
    }
    fun cleanestTrip(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Cleanest Trip"
        AppLanguage.RUSSIAN -> "Чистейший маршрут"
        AppLanguage.GERMAN -> "Sauberste Fahrt"
        AppLanguage.FRENCH -> "Trajet le plus sain"
        AppLanguage.SPANISH -> "Trayecto más limpio"
    }
    fun noSavedRoutes(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "No saved journeys yet"
        AppLanguage.RUSSIAN -> "Маршрутов пока нет"
        AppLanguage.GERMAN -> "Noch keine Routen gespeichert"
        AppLanguage.FRENCH -> "Aucun trajet enregistré"
        AppLanguage.SPANISH -> "Aún no hay rutas guardadas"
    }
    fun noSavedRoutesDesc(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Walk or travel with the app to automatically record your timeline."
        AppLanguage.RUSSIAN -> "Гуляйте или перемещайтесь с приложением для автоматической записи таймлайна."
        AppLanguage.GERMAN -> "Gehen oder fahren Sie mit der App, um den Verlauf automatisch zu erfassen."
        AppLanguage.FRENCH -> "Déplacez-vous avec l'application pour enregistrer automatiquement vos trajets."
        AppLanguage.SPANISH -> "Camina o desplázate con la app para registrar tu cronología automáticamente."
    }

    // Monitor screen
    fun monitorTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Environmental Monitor"
        AppLanguage.RUSSIAN -> "Экологический монитор"
        AppLanguage.GERMAN -> "Umwelt-Monitor"
        AppLanguage.FRENCH -> "Moniteur environnemental"
        AppLanguage.SPANISH -> "Monitor ambiental"
    }
    fun monitorSubtitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Real telemetry from CAMS & Open-Meteo atmospheric models"
        AppLanguage.RUSSIAN -> "Реальные данные атмосферных моделей CAMS и Open-Meteo"
        AppLanguage.GERMAN -> "Echtdaten aus den Atmosphärenmodellen von CAMS & Open-Meteo"
        AppLanguage.FRENCH -> "Données réelles des modèles atmosphériques CAMS & Open-Meteo"
        AppLanguage.SPANISH -> "Datos reales de modelos atmosféricos CAMS y Open-Meteo"
    }
    fun dualAqiTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Air Quality Indices (Dual Scales)"
        AppLanguage.RUSSIAN -> "Индексы качества воздуха (Две шкалы)"
        AppLanguage.GERMAN -> "Luftqualitätsindizes (Doppelte Skala)"
        AppLanguage.FRENCH -> "Indices de qualité de l'air (Double échelle)"
        AppLanguage.SPANISH -> "Índices de calidad del aire (Doble escala)"
    }
    fun europeanAqi(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "European AQI Scale"
        AppLanguage.RUSSIAN -> "Европейский индекс EAQI"
        AppLanguage.GERMAN -> "Europäischer AQI"
        AppLanguage.FRENCH -> "Échelle européenne AQI"
        AppLanguage.SPANISH -> "Escala europea AQI"
    }
    fun usAqi(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "US AQI Scale (EPA)"
        AppLanguage.RUSSIAN -> "Американский индекс US AQI (EPA)"
        AppLanguage.GERMAN -> "US AQI Skala (EPA)"
        AppLanguage.FRENCH -> "Échelle américaine AQI (EPA)"
        AppLanguage.SPANISH -> "Escala estadounidense AQI"
    }

    // Alternative routes screen
    fun ecoPlannerTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Eco Route Planner"
        AppLanguage.RUSSIAN -> "Планировщик эко-маршрутов"
        AppLanguage.GERMAN -> "Öko-Routenplaner"
        AppLanguage.FRENCH -> "Planificateur d'itinéraires éco"
        AppLanguage.SPANISH -> "Planificador de rutas ecológicas"
    }
    fun ecoPlannerSubtitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Compare alternative paths and choose corridors with minimal exposure"
        AppLanguage.RUSSIAN -> "Сравнение альтернативных путей и выбор коридоров с наименьшим загрязнением"
        AppLanguage.GERMAN -> "Alternative Wege vergleichen und die Route mit geringster Belastung wählen"
        AppLanguage.FRENCH -> "Comparez les options et choisissez le chemin le moins pollué"
        AppLanguage.SPANISH -> "Compara rutas alternativas y elige la de menor contaminación"
    }
    fun selectDestination(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Select travel destination:"
        AppLanguage.RUSSIAN -> "Выберите пункт назначения:"
        AppLanguage.GERMAN -> "Reiseziel auswählen:"
        AppLanguage.FRENCH -> "Sélectionnez une destination :"
        AppLanguage.SPANISH -> "Selecciona el destino:"
    }
    fun applyRoute(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Select & Track on Map"
        AppLanguage.RUSSIAN -> "Выбрать и отслеживать на карте"
        AppLanguage.GERMAN -> "Auswählen & auf Karte verfolgen"
        AppLanguage.FRENCH -> "Sélectionner et suivre sur la carte"
        AppLanguage.SPANISH -> "Seleccionar y seguir en el mapa"
    }
    fun retryConnection(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Retry Connection"
        AppLanguage.RUSSIAN -> "Повторить попытку"
        AppLanguage.GERMAN -> "Erneut versuchen"
        AppLanguage.FRENCH -> "Réessayer"
        AppLanguage.SPANISH -> "Reintentar conexión"
    }
    fun dataOffline(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Environmental Data Offline"
        AppLanguage.RUSSIAN -> "Данные недоступны офлайн"
        AppLanguage.GERMAN -> "Umweltdaten offline"
        AppLanguage.FRENCH -> "Données environnementales hors ligne"
        AppLanguage.SPANISH -> "Datos ambientales sin conexión"
    }

    // Turn-by-Turn Navigation
    fun startNavigation(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Start Navigation"
        AppLanguage.RUSSIAN -> "Начать навигацию"
        AppLanguage.GERMAN -> "Navigation starten"
        AppLanguage.FRENCH -> "Démarrer la navigation"
        AppLanguage.SPANISH -> "Iniciar navegación"
    }

    fun stopNavigation(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Stop Navigation"
        AppLanguage.RUSSIAN -> "Завершить навигацию"
        AppLanguage.GERMAN -> "Navigation beenden"
        AppLanguage.FRENCH -> "Arrêter la navigation"
        AppLanguage.SPANISH -> "Detener navegación"
    }

    fun destinationReached(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "You have arrived at your destination!"
        AppLanguage.RUSSIAN -> "Вы прибыли в пункт назначения!"
        AppLanguage.GERMAN -> "Sie haben Ihr Ziel erreicht!"
        AppLanguage.FRENCH -> "Vous êtes arrivé à destination !"
        AppLanguage.SPANISH -> "¡Has llegado a tu destino!"
    }

    fun navigationStepOf(lang: AppLanguage, step: Int, total: Int): String = when (lang) {
        AppLanguage.ENGLISH -> "Step $step of $total"
        AppLanguage.RUSSIAN -> "Шаг $step из $total"
        AppLanguage.GERMAN -> "Schritt $step von $total"
        AppLanguage.FRENCH -> "Étape $step sur $total"
        AppLanguage.SPANISH -> "Paso $step de $total"
    }

    // Strict 4-Tab Navigation (Figma)
    fun navMap(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Map"
        AppLanguage.RUSSIAN -> "Карта"
        AppLanguage.GERMAN -> "Karte"
        AppLanguage.FRENCH -> "Carte"
        AppLanguage.SPANISH -> "Mapa"
    }

    fun navMovements(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Movements"
        AppLanguage.RUSSIAN -> "Движения"
        AppLanguage.GERMAN -> "Wege"
        AppLanguage.FRENCH -> "Trajets"
        AppLanguage.SPANISH -> "Rutas"
    }

    fun navActivity(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Activity"
        AppLanguage.RUSSIAN -> "Активность"
        AppLanguage.GERMAN -> "Aktivität"
        AppLanguage.FRENCH -> "Activité"
        AppLanguage.SPANISH -> "Actividad"
    }

    fun navSettings(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Settings"
        AppLanguage.RUSSIAN -> "Настройки"
        AppLanguage.GERMAN -> "Optionen"
        AppLanguage.FRENCH -> "Réglages"
        AppLanguage.SPANISH -> "Ajustes"
    }

    // Map Tracking Badge & Weather Sheet
    fun trackingActiveShort(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Tracking on"
        AppLanguage.RUSSIAN -> "Трекинг вкл."
        AppLanguage.GERMAN -> "Tracking an"
        AppLanguage.FRENCH -> "Suivi actif"
        AppLanguage.SPANISH -> "Seguimiento"
    }

    fun trackingOffShort(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Tracking off"
        AppLanguage.RUSSIAN -> "Трекинг выкл."
        AppLanguage.GERMAN -> "Tracking aus"
        AppLanguage.FRENCH -> "Suivi inactif"
        AppLanguage.SPANISH -> "Pausado"
    }

    fun airQualityTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Air Quality"
        AppLanguage.RUSSIAN -> "Качество воздуха"
        AppLanguage.GERMAN -> "Luftqualität"
        AppLanguage.FRENCH -> "Qualité de l'air"
        AppLanguage.SPANISH -> "Calidad del aire"
    }

    fun rainTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Rain"
        AppLanguage.RUSSIAN -> "Осадки"
        AppLanguage.GERMAN -> "Regen"
        AppLanguage.FRENCH -> "Pluie"
        AppLanguage.SPANISH -> "Lluvia"
    }

    fun noPrecipitation(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "No precipitation"
        AppLanguage.RUSSIAN -> "Без осадков"
        AppLanguage.GERMAN -> "Kein Niederschlag"
        AppLanguage.FRENCH -> "Aucune précipitation"
        AppLanguage.SPANISH -> "Sin precipitaciones"
    }

    fun rainActiveDesc(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Active rainfall"
        AppLanguage.RUSSIAN -> "Идут осадки"
        AppLanguage.GERMAN -> "Niederschlag aktiv"
        AppLanguage.FRENCH -> "Pluie active"
        AppLanguage.SPANISH -> "Lluvia activa"
    }

    fun sunTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Sun"
        AppLanguage.RUSSIAN -> "Солнце"
        AppLanguage.GERMAN -> "Sonne"
        AppLanguage.FRENCH -> "Soleil"
        AppLanguage.SPANISH -> "Sol"
    }

    fun sunriseSunsetLine(lang: AppLanguage, sunrise: String, sunset: String): String = when (lang) {
        AppLanguage.ENGLISH -> "Sunrise $sunrise • Sunset $sunset"
        AppLanguage.RUSSIAN -> "Восход $sunrise • Закат $sunset"
        AppLanguage.GERMAN -> "Aufgang $sunrise • Untergang $sunset"
        AppLanguage.FRENCH -> "Lever $sunrise • Coucher $sunset"
        AppLanguage.SPANISH -> "Amanecer $sunrise • Ocaso $sunset"
    }

    fun aqiShortStatus(lang: AppLanguage, aqi: Int?): String = when {
        aqi == null -> noData(lang)
        aqi <= 25 -> when (lang) {
            AppLanguage.RUSSIAN -> "Отличное"
            AppLanguage.GERMAN -> "Sehr gut"
            AppLanguage.FRENCH -> "Très bon"
            AppLanguage.SPANISH -> "Excelente"
            else -> "Good"
        }
        aqi <= 50 -> when (lang) {
            AppLanguage.RUSSIAN -> "Умеренное"
            AppLanguage.GERMAN -> "Mäßig"
            AppLanguage.FRENCH -> "Moyen"
            AppLanguage.SPANISH -> "Moderado"
            else -> "Fair"
        }
        aqi <= 75 -> when (lang) {
            AppLanguage.RUSSIAN -> "Повышенное"
            AppLanguage.GERMAN -> "Erhöht"
            AppLanguage.FRENCH -> "Dégradé"
            AppLanguage.SPANISH -> "Elevado"
            else -> "Moderate"
        }
        else -> when (lang) {
            AppLanguage.RUSSIAN -> "Плохое"
            AppLanguage.GERMAN -> "Schlecht"
            AppLanguage.FRENCH -> "Mauvais"
            AppLanguage.SPANISH -> "Malo"
            else -> "Poor"
        }
    }

    fun weatherConditionLocalized(lang: AppLanguage, rawEn: String): String {
        if (lang == AppLanguage.ENGLISH) return rawEn
        return when (rawEn.lowercase()) {
            "clear sky" -> when (lang) {
                AppLanguage.RUSSIAN -> "Ясно"
                AppLanguage.GERMAN -> "Klarer Himmel"
                AppLanguage.FRENCH -> "Ciel dégagé"
                AppLanguage.SPANISH -> "Cielo despejado"
                else -> rawEn
            }
            "mainly clear" -> when (lang) {
                AppLanguage.RUSSIAN -> "Малооблачно"
                AppLanguage.GERMAN -> "Überwiegend klar"
                AppLanguage.FRENCH -> "Peu nuageux"
                AppLanguage.SPANISH -> "Poco nuboso"
                else -> rawEn
            }
            "overcast" -> when (lang) {
                AppLanguage.RUSSIAN -> "Пасмурно"
                AppLanguage.GERMAN -> "Bedeckt"
                AppLanguage.FRENCH -> "Couvert"
                AppLanguage.SPANISH -> "Nublado"
                else -> rawEn
            }
            "foggy" -> when (lang) {
                AppLanguage.RUSSIAN -> "Туман"
                AppLanguage.GERMAN -> "Neblig"
                AppLanguage.FRENCH -> "Brouillard"
                AppLanguage.SPANISH -> "Niebla"
                else -> rawEn
            }
            "drizzle", "moderate rain", "heavy rain", "rain showers" -> when (lang) {
                AppLanguage.RUSSIAN -> "Дождь"
                AppLanguage.GERMAN -> "Regen"
                AppLanguage.FRENCH -> "Pluie"
                AppLanguage.SPANISH -> "Lluvia"
                else -> rawEn
            }
            "snowfall" -> when (lang) {
                AppLanguage.RUSSIAN -> "Снег"
                AppLanguage.GERMAN -> "Schnee"
                AppLanguage.FRENCH -> "Neige"
                AppLanguage.SPANISH -> "Nieve"
                else -> rawEn
            }
            else -> when (lang) {
                AppLanguage.RUSSIAN -> "Переменная облачность"
                AppLanguage.GERMAN -> "Teilweise bewölkt"
                AppLanguage.FRENCH -> "Partiellement nuageux"
                AppLanguage.SPANISH -> "Parcialmente nublado"
                else -> "Partly cloudy"
            }
        }
    }

    // Period Filters (Today / 7 days / 30 days / Custom)
    fun periodToday(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Today"
        AppLanguage.RUSSIAN -> "Сегодня"
        AppLanguage.GERMAN -> "Heute"
        AppLanguage.FRENCH -> "Aujourd'hui"
        AppLanguage.SPANISH -> "Hoy"
    }

    fun period7Days(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "7 days"
        AppLanguage.RUSSIAN -> "7 дней"
        AppLanguage.GERMAN -> "7 Tage"
        AppLanguage.FRENCH -> "7 jours"
        AppLanguage.SPANISH -> "7 días"
    }

    fun period30Days(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "30 days"
        AppLanguage.RUSSIAN -> "30 дней"
        AppLanguage.GERMAN -> "30 Tage"
        AppLanguage.FRENCH -> "30 jours"
        AppLanguage.SPANISH -> "30 días"
    }

    fun periodCustom(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "All"
        AppLanguage.RUSSIAN -> "Все"
        AppLanguage.GERMAN -> "Alle"
        AppLanguage.FRENCH -> "Tout"
        AppLanguage.SPANISH -> "Todo"
    }

    // Movements & Activity Screen Labels
    fun labelDistance(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Distance"
        AppLanguage.RUSSIAN -> "Дистанция"
        AppLanguage.GERMAN -> "Distanz"
        AppLanguage.FRENCH -> "Distance"
        AppLanguage.SPANISH -> "Distancia"
    }

    fun labelDuration(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Duration"
        AppLanguage.RUSSIAN -> "Время"
        AppLanguage.GERMAN -> "Dauer"
        AppLanguage.FRENCH -> "Durée"
        AppLanguage.SPANISH -> "Duración"
    }

    fun labelWalking(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Walking"
        AppLanguage.RUSSIAN -> "Пешком"
        AppLanguage.GERMAN -> "Gehen"
        AppLanguage.FRENCH -> "Marche"
        AppLanguage.SPANISH -> "Caminata"
    }

    fun labelRunning(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Running"
        AppLanguage.RUSSIAN -> "Бег"
        AppLanguage.GERMAN -> "Laufen"
        AppLanguage.FRENCH -> "Course"
        AppLanguage.SPANISH -> "Correr"
    }

    fun labelCycling(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Transit"
        AppLanguage.RUSSIAN -> "Транспорт"
        AppLanguage.GERMAN -> "ÖPNV"
        AppLanguage.FRENCH -> "Transport"
        AppLanguage.SPANISH -> "Transporte"
    }

    fun labelOther(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Driving"
        AppLanguage.RUSSIAN -> "Авто"
        AppLanguage.GERMAN -> "Auto"
        AppLanguage.FRENCH -> "Voiture"
        AppLanguage.SPANISH -> "Coche"
    }

    fun labelBike(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Cycling"
        AppLanguage.RUSSIAN -> "Велосипед"
        AppLanguage.GERMAN -> "Radfahren"
        AppLanguage.FRENCH -> "Vélo"
        AppLanguage.SPANISH -> "Bicicleta"
    }

    fun labelCar(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Driving"
        AppLanguage.RUSSIAN -> "Автомобиль"
        AppLanguage.GERMAN -> "Auto"
        AppLanguage.FRENCH -> "Voiture"
        AppLanguage.SPANISH -> "Coche"
    }

    fun labelTransit(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Public Transit"
        AppLanguage.RUSSIAN -> "Общественный транспорт"
        AppLanguage.GERMAN -> "ÖPNV"
        AppLanguage.FRENCH -> "Transports en commun"
        AppLanguage.SPANISH -> "Transporte público"
    }

    fun labelWaiting(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Waiting"
        AppLanguage.RUSSIAN -> "Ожидание"
        AppLanguage.GERMAN -> "Wartezeit"
        AppLanguage.FRENCH -> "Attente"
        AppLanguage.SPANISH -> "Espera"
    }

    fun labelWaitingStopDesc(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Stop / waiting"
        AppLanguage.RUSSIAN -> "Остановка / ожидание"
        AppLanguage.GERMAN -> "Haltestelle / Warten"
        AppLanguage.FRENCH -> "Arrêt / attente"
        AppLanguage.SPANISH -> "Parada / espera"
    }

    fun dayYesterday(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Yesterday"
        AppLanguage.RUSSIAN -> "Вчера"
        AppLanguage.GERMAN -> "Gestern"
        AppLanguage.FRENCH -> "Hier"
        AppLanguage.SPANISH -> "Ayer"
    }

    fun routeStartLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Старт"
        AppLanguage.GERMAN -> "Start"
        AppLanguage.FRENCH -> "Départ"
        AppLanguage.SPANISH -> "Inicio"
        else -> "Start"
    }

    fun routeEndLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Финиш"
        AppLanguage.GERMAN -> "Ziel"
        AppLanguage.FRENCH -> "Arrivée"
        AppLanguage.SPANISH -> "Fin"
        else -> "Finish"
    }

    fun labelTotalDistance(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Total distance"
        AppLanguage.RUSSIAN -> "Всего пройдено"
        AppLanguage.GERMAN -> "Gesamtdistanz"
        AppLanguage.FRENCH -> "Distance totale"
        AppLanguage.SPANISH -> "Distancia total"
    }

    fun labelTotalTime(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Total time"
        AppLanguage.RUSSIAN -> "Общее время"
        AppLanguage.GERMAN -> "Gesamtzeit"
        AppLanguage.FRENCH -> "Temps total"
        AppLanguage.SPANISH -> "Tiempo total"
    }

    fun labelCalories(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Calories"
        AppLanguage.RUSSIAN -> "Калории"
        AppLanguage.GERMAN -> "Kalorien"
        AppLanguage.FRENCH -> "Calories"
        AppLanguage.SPANISH -> "Calorías"
    }

    fun activityBreakdownTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Activity breakdown"
        AppLanguage.RUSSIAN -> "Распределение активности"
        AppLanguage.GERMAN -> "Aktivitätsübersicht"
        AppLanguage.FRENCH -> "Répartition d'activité"
        AppLanguage.SPANISH -> "Desglose de actividad"
    }

    fun recentActivitiesTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Recent activities"
        AppLanguage.RUSSIAN -> "Недавние активности"
        AppLanguage.GERMAN -> "Letzte Aktivitäten"
        AppLanguage.FRENCH -> "Activités récentes"
        AppLanguage.SPANISH -> "Actividades recientes"
    }

    fun activityHistoryTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Activity history"
        AppLanguage.RUSSIAN -> "История активности"
        AppLanguage.GERMAN -> "Aktivitätsverlauf"
        AppLanguage.FRENCH -> "Historique d'activité"
        AppLanguage.SPANISH -> "Historial de actividad"
    }

    fun historyColActivity(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Activity"
        AppLanguage.RUSSIAN -> "Активность"
        AppLanguage.GERMAN -> "Aktivität"
        AppLanguage.FRENCH -> "Activité"
        AppLanguage.SPANISH -> "Actividad"
    }

    fun historyColTime(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Time"
        AppLanguage.RUSSIAN -> "Время"
        AppLanguage.GERMAN -> "Zeit"
        AppLanguage.FRENCH -> "Heure"
        AppLanguage.SPANISH -> "Hora"
    }

    fun historyColDuration(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Duration"
        AppLanguage.RUSSIAN -> "Длительность"
        AppLanguage.GERMAN -> "Dauer"
        AppLanguage.FRENCH -> "Durée"
        AppLanguage.SPANISH -> "Duración"
    }

    // Settings Screen Labels (Figma)
    fun mottoTagline(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Breathe. Move. Live Better."
        AppLanguage.RUSSIAN -> "Дыши. Двигайся. Живи лучше."
        AppLanguage.GERMAN -> "Atmen. Bewegen. Besser leben."
        AppLanguage.FRENCH -> "Respirez. Bougez. Vivez mieux."
        AppLanguage.SPANISH -> "Respira. Muévete. Vive mejor."
    }

    fun yourProfile(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Your Profile"
        AppLanguage.RUSSIAN -> "Ваш профиль"
        AppLanguage.GERMAN -> "Ihr Profil"
        AppLanguage.FRENCH -> "Votre profil"
        AppLanguage.SPANISH -> "Tu perfil"
    }

    fun localProfileDesc(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Local profile • No account required"
        AppLanguage.RUSSIAN -> "Локальный профиль • Вход не обязателен"
        AppLanguage.GERMAN -> "Lokales Profil • Kein Konto nötig"
        AppLanguage.FRENCH -> "Profil local • Sans compte requis"
        AppLanguage.SPANISH -> "Perfil local • Sin cuenta obligatoria"
    }

    fun sectionPrivacyData(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Privacy & Data"
        AppLanguage.RUSSIAN -> "Приватность и данные"
        AppLanguage.GERMAN -> "Datenschutz & Daten"
        AppLanguage.FRENCH -> "Confidentialité et données"
        AppLanguage.SPANISH -> "Privacidad y datos"
    }

    fun sectionMapTracking(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Map & Tracking"
        AppLanguage.RUSSIAN -> "Карта и трекинг"
        AppLanguage.GERMAN -> "Karte & Tracking"
        AppLanguage.FRENCH -> "Carte et suivi"
        AppLanguage.SPANISH -> "Mapa y seguimiento"
    }

    fun sectionUnitsLanguage(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Units & Language"
        AppLanguage.RUSSIAN -> "Единицы и язык"
        AppLanguage.GERMAN -> "Einheiten & Sprache"
        AppLanguage.FRENCH -> "Unités et langue"
        AppLanguage.SPANISH -> "Unidades e idioma"
    }

    fun sectionAbout(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "About"
        AppLanguage.RUSSIAN -> "О приложении"
        AppLanguage.GERMAN -> "Über"
        AppLanguage.FRENCH -> "À propos"
        AppLanguage.SPANISH -> "Acerca de"
    }

    // Pollution Modal Labels
    fun tapPollutantHint(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Tap any indicator to see what it is and its health impact"
        AppLanguage.RUSSIAN -> "Нажмите на любой показатель, чтобы узнать описание и какой вред он наносит"
        AppLanguage.GERMAN -> "Tippen Sie auf einen Wert für Beschreibung & Gesundheitsrisiken"
        AppLanguage.FRENCH -> "Touchez un indicateur pour voir sa description et ses effets"
        AppLanguage.SPANISH -> "Toca cualquier indicador para ver su descripción y daño a la salud"
    }

    fun whatIsItLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Description & Sources"
        AppLanguage.RUSSIAN -> "Описание и источники"
        AppLanguage.GERMAN -> "Beschreibung & Quellen"
        AppLanguage.FRENCH -> "Description et sources"
        AppLanguage.SPANISH -> "Descripción y fuentes"
    }

    fun healthHarmLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Health Impact & Harm"
        AppLanguage.RUSSIAN -> "Какой вред наносит здоровью"
        AppLanguage.GERMAN -> "Gesundheitsschäden"
        AppLanguage.FRENCH -> "Effets nocifs sur la santé"
        AppLanguage.SPANISH -> "Daño a la salud"
    }

    fun protectionTipLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "How to Protect Yourself"
        AppLanguage.RUSSIAN -> "Рекомендация по защите"
        AppLanguage.GERMAN -> "Schutztipp"
        AppLanguage.FRENCH -> "Conseil de protection"
        AppLanguage.SPANISH -> "Cómo protegerse"
    }

    // Detailed Modal Titles & Fields (Weather, Wind, Rain, Sun)
    fun weatherDetailsTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Weather Conditions"
        AppLanguage.RUSSIAN -> "Погодные условия"
        AppLanguage.GERMAN -> "Wetterbedingungen"
        AppLanguage.FRENCH -> "Conditions météo"
        AppLanguage.SPANISH -> "Condiciones del tiempo"
    }

    fun feelsLikeLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Feels like"
        AppLanguage.RUSSIAN -> "Ощущается как"
        AppLanguage.GERMAN -> "Gefühlt wie"
        AppLanguage.FRENCH -> "Ressenti"
        AppLanguage.SPANISH -> "Sensación térmica"
    }

    fun cloudCoverLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Cloud cover"
        AppLanguage.RUSSIAN -> "Облачность"
        AppLanguage.GERMAN -> "Bewölkung"
        AppLanguage.FRENCH -> "Nébulosité"
        AppLanguage.SPANISH -> "Nubosidad"
    }

    fun pressureLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Pressure"
        AppLanguage.RUSSIAN -> "Давление"
        AppLanguage.GERMAN -> "Luftdruck"
        AppLanguage.FRENCH -> "Pression"
        AppLanguage.SPANISH -> "Presión"
    }

    fun windDetailsTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Wind & Dispersion"
        AppLanguage.RUSSIAN -> "Ветер и рассеивание"
        AppLanguage.GERMAN -> "Wind & Ausbreitung"
        AppLanguage.FRENCH -> "Vent et dispersion"
        AppLanguage.SPANISH -> "Viento y dispersión"
    }

    fun windSpeedLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Wind speed"
        AppLanguage.RUSSIAN -> "Скорость ветра"
        AppLanguage.GERMAN -> "Windgeschwindigkeit"
        AppLanguage.FRENCH -> "Vitesse du vent"
        AppLanguage.SPANISH -> "Velocidad del viento"
    }

    fun windGustsLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Wind gusts"
        AppLanguage.RUSSIAN -> "Порывы ветра"
        AppLanguage.GERMAN -> "Windböen"
        AppLanguage.FRENCH -> "Rafales"
        AppLanguage.SPANISH -> "Ráfagas"
    }

    fun windDirectionLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Direction"
        AppLanguage.RUSSIAN -> "Направление"
        AppLanguage.GERMAN -> "Richtung"
        AppLanguage.FRENCH -> "Direction"
        AppLanguage.SPANISH -> "Dirección"
    }

    fun rainDetailsTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Precipitation & Rain"
        AppLanguage.RUSSIAN -> "Осадки и прогноз"
        AppLanguage.GERMAN -> "Niederschlag & Prognose"
        AppLanguage.FRENCH -> "Précipitations et prévisions"
        AppLanguage.SPANISH -> "Precipitación y pronóstico"
    }

    fun rainProbabilityLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Chance of precipitation"
        AppLanguage.RUSSIAN -> "Вероятность осадков"
        AppLanguage.GERMAN -> "Niederschlagswahrscheinlichkeit"
        AppLanguage.FRENCH -> "Probabilité de pluie"
        AppLanguage.SPANISH -> "Probabilidad de lluvia"
    }

    fun rainIntensityLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Current intensity"
        AppLanguage.RUSSIAN -> "Интенсивность сейчас"
        AppLanguage.GERMAN -> "Aktuelle Intensität"
        AppLanguage.FRENCH -> "Intensité actuelle"
        AppLanguage.SPANISH -> "Intensidad actual"
    }

    fun hourlyForecastLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Short-term forecast"
        AppLanguage.RUSSIAN -> "Ближайший прогноз"
        AppLanguage.GERMAN -> "Kurzfristprognose"
        AppLanguage.FRENCH -> "Prévision à court terme"
        AppLanguage.SPANISH -> "Pronóstico próximo"
    }

    fun sunDetailsTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Sun & UV Index"
        AppLanguage.RUSSIAN -> "Солнце и УФ-индекс"
        AppLanguage.GERMAN -> "Sonne & UV-Index"
        AppLanguage.FRENCH -> "Soleil et indice UV"
        AppLanguage.SPANISH -> "Sol e índice UV"
    }

    fun sunriseLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Sunrise"
        AppLanguage.RUSSIAN -> "Восход"
        AppLanguage.GERMAN -> "Sonnenaufgang"
        AppLanguage.FRENCH -> "Lever du soleil"
        AppLanguage.SPANISH -> "Amanecer"
    }

    fun sunsetLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Sunset"
        AppLanguage.RUSSIAN -> "Закат"
        AppLanguage.GERMAN -> "Sonnenuntergang"
        AppLanguage.FRENCH -> "Coucher du soleil"
        AppLanguage.SPANISH -> "Atardecer"
    }

    fun daylightDurationLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "Daylight duration"
        AppLanguage.RUSSIAN -> "Световой день"
        AppLanguage.GERMAN -> "Tageslichtdauer"
        AppLanguage.FRENCH -> "Durée du jour"
        AppLanguage.SPANISH -> "Duración del día"
    }

    fun uvIndexLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.ENGLISH -> "UV Index"
        AppLanguage.RUSSIAN -> "УФ-индекс"
        AppLanguage.GERMAN -> "UV-Index"
        AppLanguage.FRENCH -> "Indice UV"
        AppLanguage.SPANISH -> "Índice UV"
    }

    fun uvRiskCategory(lang: AppLanguage, uv: Float?): String = when {
        uv == null -> noData(lang)
        uv < 3f -> when (lang) {
            AppLanguage.RUSSIAN -> "Низкий"
            AppLanguage.GERMAN -> "Niedrig"
            AppLanguage.FRENCH -> "Faible"
            AppLanguage.SPANISH -> "Bajo"
            else -> "Low"
        }
        uv < 6f -> when (lang) {
            AppLanguage.RUSSIAN -> "Умеренный"
            AppLanguage.GERMAN -> "Mäßig"
            AppLanguage.FRENCH -> "Modéré"
            AppLanguage.SPANISH -> "Moderado"
            else -> "Moderate"
        }
        uv < 8f -> when (lang) {
            AppLanguage.RUSSIAN -> "Высокий"
            AppLanguage.GERMAN -> "Hoch"
            AppLanguage.FRENCH -> "Élevé"
            AppLanguage.SPANISH -> "Alto"
            else -> "High"
        }
        else -> when (lang) {
            AppLanguage.RUSSIAN -> "Очень высокий"
            AppLanguage.GERMAN -> "Sehr hoch"
            AppLanguage.FRENCH -> "Très élevé"
            AppLanguage.SPANISH -> "Muy alto"
            else -> "Very high"
        }
    }

    // Route Planner & Real Geocoding / OSRM Strings
    fun originLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Откуда"
        AppLanguage.GERMAN -> "Start"
        AppLanguage.FRENCH -> "Départ"
        AppLanguage.SPANISH -> "Origen"
        else -> "From"
    }

    fun destinationLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Куда"
        AppLanguage.GERMAN -> "Ziel"
        AppLanguage.FRENCH -> "Destination"
        AppLanguage.SPANISH -> "Destino"
        else -> "To"
    }

    fun myLocationLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Моё местоположение"
        AppLanguage.GERMAN -> "Mein Standort"
        AppLanguage.FRENCH -> "Ma position"
        AppLanguage.SPANISH -> "Mi ubicación"
        else -> "My location"
    }

    fun pickOnMapLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "На карте"
        AppLanguage.GERMAN -> "Auf Karte"
        AppLanguage.FRENCH -> "Sur carte"
        AppLanguage.SPANISH -> "En mapa"
        else -> "On map"
    }

    fun tapMapOriginHint(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Нажмите на карту, чтобы выбрать точку отправления"
        AppLanguage.GERMAN -> "Tippen Sie auf die Karte, um den Startpunkt zu wählen"
        AppLanguage.FRENCH -> "Touchez la carte pour choisir le point de départ"
        AppLanguage.SPANISH -> "Toca el mapa para elegir el punto de origen"
        else -> "Tap on the map to select origin point"
    }

    fun tapMapDestinationHint(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Нажмите на карту, чтобы выбрать пункт назначения"
        AppLanguage.GERMAN -> "Tippen Sie auf die Karte, um das Ziel zu wählen"
        AppLanguage.FRENCH -> "Touchez la carte pour choisir la destination"
        AppLanguage.SPANISH -> "Toca el mapa para elegir el destino"
        else -> "Tap on the map to select destination"
    }

    fun cancelLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Отмена"
        AppLanguage.GERMAN -> "Abbrechen"
        AppLanguage.FRENCH -> "Annuler"
        AppLanguage.SPANISH -> "Cancelar"
        else -> "Cancel"
    }

    fun modeWalkLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Пешком"
        AppLanguage.GERMAN -> "Zu Fuß"
        AppLanguage.FRENCH -> "À pied"
        AppLanguage.SPANISH -> "A pie"
        else -> "Walk"
    }

    fun modeBikeLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Вело"
        AppLanguage.GERMAN -> "Rad"
        AppLanguage.FRENCH -> "Vélo"
        AppLanguage.SPANISH -> "Bici"
        else -> "Bike"
    }

    fun modeCarLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Авто"
        AppLanguage.GERMAN -> "Auto"
        AppLanguage.FRENCH -> "Voiture"
        AppLanguage.SPANISH -> "Coche"
        else -> "Drive"
    }

    fun buildRouteButtonLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Построить маршрут"
        AppLanguage.GERMAN -> "Route berechnen"
        AppLanguage.FRENCH -> "Calculer l'itinéraire"
        AppLanguage.SPANISH -> "Calcular ruta"
        else -> "Build route"
    }

    fun searchingPlacesLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Поиск адресов OSM..."
        AppLanguage.GERMAN -> "Suche OSM-Adressen..."
        AppLanguage.FRENCH -> "Recherche d'adresses OSM..."
        AppLanguage.SPANISH -> "Buscando direcciones OSM..."
        else -> "Searching OSM places..."
    }

    fun emptySearchResultsLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Адреса и места не найдены"
        AppLanguage.GERMAN -> "Keine Orte gefunden"
        AppLanguage.FRENCH -> "Aucun lieu trouvé"
        AppLanguage.SPANISH -> "No se encontraron lugares"
        else -> "No places found"
    }

    fun buildingRouteLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Прокладываем маршрут по улицам..."
        AppLanguage.GERMAN -> "Berechne Straßenroute..."
        AppLanguage.FRENCH -> "Calcul de l'itinéraire routier..."
        AppLanguage.SPANISH -> "Calculando ruta por calles..."
        else -> "Calculating street route..."
    }

    fun routeBuildErrorTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Не удалось построить маршрут"
        AppLanguage.GERMAN -> "Routenfehler"
        AppLanguage.FRENCH -> "Échec du calcul d'itinéraire"
        AppLanguage.SPANISH -> "Error al calcular ruta"
        else -> "Could not build route"
    }

    fun reverseGeocodingLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Определяем адрес точки..."
        AppLanguage.GERMAN -> "Adresse wird ermittelt..."
        AppLanguage.FRENCH -> "Identification de l'adresse..."
        AppLanguage.SPANISH -> "Obteniendo dirección..."
        else -> "Resolving address..."
    }

    // Air Quality Provenance, Freshness, Station & Route Profile Strings
    fun dataOriginModelled(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Модельные данные • CAMS"
        AppLanguage.GERMAN -> "Modelldaten • CAMS"
        AppLanguage.FRENCH -> "Données modélisées • CAMS"
        AppLanguage.SPANISH -> "Datos modelados • CAMS"
        else -> "Modelled Data • CAMS"
    }

    fun dataOriginMeasured(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Замер физической станции"
        AppLanguage.GERMAN -> "Stationsmessung"
        AppLanguage.FRENCH -> "Mesure de station"
        AppLanguage.SPANISH -> "Medición de estación"
        else -> "Station Measurement"
    }

    fun dataOriginForecast(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Прогноз • Модель CAMS"
        AppLanguage.GERMAN -> "Prognose • CAMS-Modell"
        AppLanguage.FRENCH -> "Prévision • Modèle CAMS"
        AppLanguage.SPANISH -> "Pronóstico • Modelo CAMS"
        else -> "Forecast • CAMS Model"
    }

    fun dataFreshLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Актуально"
        AppLanguage.GERMAN -> "Aktuell"
        AppLanguage.FRENCH -> "À jour"
        AppLanguage.SPANISH -> "Actualizado"
        else -> "Up to date"
    }

    fun dataStaleLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Устарело"
        AppLanguage.GERMAN -> "Veraltet"
        AppLanguage.FRENCH -> "Obsolète"
        AppLanguage.SPANISH -> "Desactualizado"
        else -> "Stale"
    }

    fun nearestStationTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Ближайшая станция замеров"
        AppLanguage.GERMAN -> "Nächste Messstation"
        AppLanguage.FRENCH -> "Station de mesure la plus proche"
        AppLanguage.SPANISH -> "Estación de medición cercana"
        else -> "Nearest Physical Station"
    }

    fun noNearbyStationLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "В радиусе 20 км нет активных станций — отображены модельные данные CAMS"
        AppLanguage.GERMAN -> "Keine aktive Station im Umkreis von 20 km — CAMS-Modelldaten angezeigt"
        AppLanguage.FRENCH -> "Aucune station active dans un rayon de 20 km — données CAMS affichées"
        AppLanguage.SPANISH -> "Sin estaciones activas en 20 km — se muestran datos del modelo CAMS"
        else -> "No active ground station within 20 km — showing CAMS model grid"
    }

    fun distanceFromPointKm(lang: AppLanguage, km: Double): String = when (lang) {
        AppLanguage.RUSSIAN -> String.format(java.util.Locale.US, "%.1f км от точки", km)
        AppLanguage.GERMAN -> String.format(java.util.Locale.US, "%.1f km entfernt", km)
        AppLanguage.FRENCH -> String.format(java.util.Locale.US, "à %.1f km", km)
        AppLanguage.SPANISH -> String.format(java.util.Locale.US, "a %.1f km", km)
        else -> String.format(java.util.Locale.US, "%.1f km away", km)
    }

    fun camsHourlyForecastTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Прогноз CAMS по часам"
        AppLanguage.GERMAN -> "Stündliche CAMS-Prognose"
        AppLanguage.FRENCH -> "Prévision horaire CAMS"
        AppLanguage.SPANISH -> "Pronóstico por horas CAMS"
        else -> "Hourly CAMS Forecast"
    }

    fun routeAirProfileTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Воздух по участкам маршрута"
        AppLanguage.GERMAN -> "Luftqualität pro Abschnitt"
        AppLanguage.FRENCH -> "Qualité de l'air par segment"
        AppLanguage.SPANISH -> "Calidad del aire por tramos"
        else -> "Air Quality Along Route"
    }

    fun routeAirLoadingLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Загружаем данные о воздухе вдоль маршрута..."
        AppLanguage.GERMAN -> "Lade Luftdaten entlang der Route..."
        AppLanguage.FRENCH -> "Chargement des données d'air..."
        AppLanguage.SPANISH -> "Cargando calidad del aire de la ruta..."
        else -> "Loading air quality along route..."
    }

    fun aqiPlainExplanation(lang: AppLanguage, aqi: Int?): String = when {
        aqi == null -> noData(lang)
        aqi <= 25 -> when (lang) {
            AppLanguage.RUSSIAN -> "Воздух чистый: концентрация мелких частиц PM2.5 и газов низкая, прогулки и спорт комфортны."
            AppLanguage.GERMAN -> "Saubere Luft: niedrige Schadstoffwerte, ideal für Aktivitäten im Freien."
            AppLanguage.FRENCH -> "Air pur : faibles concentrations de polluants, idéal pour sortir."
            AppLanguage.SPANISH -> "Aire limpio: bajas concentraciones, ideal para actividades al aire libre."
            else -> "Clean air: low particle and gas concentrations, comfortable for walking and exercise."
        }
        aqi <= 50 -> when (lang) {
            AppLanguage.RUSSIAN -> "Качество воздуха приемлемое; возможен умеренный городской фон у оживлённых магистралей."
            AppLanguage.GERMAN -> "Akzeptable Luftqualität; leichte Belastung an Hauptstraßen möglich."
            AppLanguage.FRENCH -> "Qualité de l'air acceptable ; légère hausse possible près des axes routiers."
            AppLanguage.SPANISH -> "Calidad aceptable; posible fondo urbano moderado cerca de vías principales."
            else -> "Acceptable air quality; slight urban background possible near busy roads."
        }
        aqi <= 75 -> when (lang) {
            AppLanguage.RUSSIAN -> "Умеренно повышенное загрязнение: чувствительным людям лучше выбирать парковые улицы вдали от трафика."
            AppLanguage.GERMAN -> "Mäßig erhöhte Belastung: empfindliche Personen sollten verkehrsarme Wege wählen."
            AppLanguage.FRENCH -> "Pollution modérée : privilégiez les rues calmes ou les parcs."
            AppLanguage.SPANISH -> "Contaminación moderada: elige calles tranquilas o parques si eres sensible."
            else -> "Moderately elevated pollution: sensitive groups should prefer greener side streets."
        }
        else -> when (lang) {
            AppLanguage.RUSSIAN -> "Повышенный уровень загрязнения: ограничьте интенсивный бег вдоль дорог и сократите время у трасс."
            AppLanguage.GERMAN -> "Erhöhte Belastung: intensive Bewegung an Hauptstraßen vermeiden."
            AppLanguage.FRENCH -> "Pollution élevée : limitez les efforts intenses près des grands axes."
            AppLanguage.SPANISH -> "Contaminación alta: reduce el esfuerzo intenso cerca de carreteras."
            else -> "Elevated pollution: limit intense outdoor exertion near high-traffic roads."
        }
    }

    fun usAqiShortStatus(lang: AppLanguage, usAqi: Int?): String = when {
        usAqi == null -> noData(lang)
        usAqi <= 50 -> when (lang) {
            AppLanguage.RUSSIAN -> "Хорошее (0–50)"
            AppLanguage.GERMAN -> "Gut (0–50)"
            AppLanguage.FRENCH -> "Bon (0–50)"
            AppLanguage.SPANISH -> "Bueno (0–50)"
            else -> "Good (0–50)"
        }
        usAqi <= 100 -> when (lang) {
            AppLanguage.RUSSIAN -> "Умеренное (51–100)"
            AppLanguage.GERMAN -> "Mäßig (51–100)"
            AppLanguage.FRENCH -> "Modéré (51–100)"
            AppLanguage.SPANISH -> "Moderado (51–100)"
            else -> "Moderate (51–100)"
        }
        usAqi <= 150 -> when (lang) {
            AppLanguage.RUSSIAN -> "Для чувствительных (101–150)"
            AppLanguage.GERMAN -> "Sensible Gruppen (101–150)"
            AppLanguage.FRENCH -> "Groupes sensibles (101–150)"
            AppLanguage.SPANISH -> "Sensibles (101–150)"
            else -> "Sensitive Groups (101–150)"
        }
        usAqi <= 200 -> when (lang) {
            AppLanguage.RUSSIAN -> "Вредное (151–200)"
            AppLanguage.GERMAN -> "Ungesund (151–200)"
            AppLanguage.FRENCH -> "Mauvais (151–200)"
            AppLanguage.SPANISH -> "Dañino (151–200)"
            else -> "Unhealthy (151–200)"
        }
        else -> when (lang) {
            AppLanguage.RUSSIAN -> "Очень вредное (200+)"
            AppLanguage.GERMAN -> "Sehr ungesund (200+)"
            AppLanguage.FRENCH -> "Très mauvais (200+)"
            AppLanguage.SPANISH -> "Muy dañino (200+)"
            else -> "Very Unhealthy (200+)"
        }
    }

    fun stationShortLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Станция"
        AppLanguage.GERMAN -> "Station"
        AppLanguage.FRENCH -> "Station"
        AppLanguage.SPANISH -> "Estación"
        else -> "Station"
    }

    fun msUnit(lang: AppLanguage): String = if (lang == AppLanguage.RUSSIAN) "м/с" else "m/s"

    fun kmhUnit(lang: AppLanguage): String = if (lang == AppLanguage.RUSSIAN) "км/ч" else "km/h"

    fun mphUnit(lang: AppLanguage): String = if (lang == AppLanguage.RUSSIAN) "миль/ч" else "mph"

    fun mmUnit(lang: AppLanguage): String = if (lang == AppLanguage.RUSSIAN) "мм" else "mm"

    fun minutesShort(lang: AppLanguage, minutes: Int): String = when (lang) {
        AppLanguage.RUSSIAN -> "$minutes мин"
        AppLanguage.FRENCH -> "$minutes min"
        AppLanguage.SPANISH -> "$minutes min"
        AppLanguage.GERMAN -> "$minutes Min."
        else -> "$minutes min"
    }

    fun distanceShort(lang: AppLanguage, meters: Int, useMetricUnits: Boolean): String = if (useMetricUnits) {
        if (meters < 1000) {
            val u = if (lang == AppLanguage.RUSSIAN) "м" else "m"
            "$meters $u"
        } else {
            val u = if (lang == AppLanguage.RUSSIAN) "км" else "km"
            String.format(java.util.Locale.US, "%.1f %s", meters / 1000f, u)
        }
    } else {
        String.format(java.util.Locale.US, "%.1f mi", meters / 1609.34f)
    }

    fun exposureCategoryLocalized(
        lang: AppLanguage,
        category: com.example.data.model.ExposureCategory
    ): String = when (category) {
        com.example.data.model.ExposureCategory.LOW -> exposureCategoryLow(lang)
        com.example.data.model.ExposureCategory.MODERATE -> exposureCategoryModerate(lang)
        com.example.data.model.ExposureCategory.HIGH -> exposureCategoryHigh(lang)
        com.example.data.model.ExposureCategory.VERY_HIGH -> exposureCategorySevere(lang)
    }

    fun activityTypeLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Тип активности"
        AppLanguage.GERMAN -> "Aktivitätstyp"
        AppLanguage.FRENCH -> "Type d'activité"
        AppLanguage.SPANISH -> "Tipo de actividad"
        else -> "Activity type"
    }

    fun deleteRouteLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Удалить маршрут"
        AppLanguage.GERMAN -> "Route löschen"
        AppLanguage.FRENCH -> "Supprimer le trajet"
        AppLanguage.SPANISH -> "Eliminar ruta"
        else -> "Delete route"
    }

    fun deleteRouteConfirmLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Удалить этот маршрут из локальной истории?"
        AppLanguage.GERMAN -> "Diese Route dauerhaft aus dem lokalen Verlauf löschen?"
        AppLanguage.FRENCH -> "Supprimer cet itinéraire de l'historique local ?"
        AppLanguage.SPANISH -> "¿Eliminar esta ruta del historial local?"
        else -> "Delete this route from your local history?"
    }

    fun routeReadyPrompt(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Маршрут построен. Нажмите «Начать навигацию»"
        AppLanguage.GERMAN -> "Route berechnet. Tippen Sie auf «Navigation starten»"
        AppLanguage.FRENCH -> "Itinéraire prêt. Touchez «Démarrer la navigation»"
        AppLanguage.SPANISH -> "Ruta lista. Pulsa «Iniciar navegación»"
        else -> "Route ready. Tap Start Navigation"
    }

    fun followRoutePrompt(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Следуйте по маршруту"
        AppLanguage.GERMAN -> "Der Route folgen"
        AppLanguage.FRENCH -> "Suivez l'itinéraire"
        AppLanguage.SPANISH -> "Sigue la ruta"
        else -> "Follow the route"
    }

    fun compassNorthUpLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Компас: повернуть карту на север"
        AppLanguage.GERMAN -> "Kompass: Karte nach Norden ausrichten"
        AppLanguage.FRENCH -> "Boussole : orienter au nord"
        AppLanguage.SPANISH -> "Brújula: orientar al norte"
        else -> "Compass: Reset map to North"
    }

    fun greenZonesSettingTitle(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Зелёные зоны (Green Zones)"
        AppLanguage.GERMAN -> "Grünzonen (Green Zones)"
        AppLanguage.FRENCH -> "Zones vertes (Green Zones)"
        AppLanguage.SPANISH -> "Zonas verdes (Green Zones)"
        else -> "Green Zones"
    }

    fun greenZonesSettingDesc(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Парки и территории с воздухом ниже среднего по городу"
        AppLanguage.GERMAN -> "Parks und Gebiete unter dem städtischen Verschmutzungsdurchschnitt"
        AppLanguage.FRENCH -> "Parcs et zones sous la moyenne de pollution urbaine"
        AppLanguage.SPANISH -> "Parques y áreas bajo el promedio de contaminación urbana"
        else -> "Parks & urban areas cleaner than city average"
    }

    fun buildEcoRouteToZoneAction(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Построить маршрут"
        AppLanguage.GERMAN -> "Route erstellen"
        AppLanguage.FRENCH -> "Créer l'itinéraire"
        AppLanguage.SPANISH -> "Trazar ruta"
        else -> "Build Route"
    }

    fun morePollutionInfoAction(lang: AppLanguage): String = when (lang) {
        AppLanguage.RUSSIAN -> "Подробнее о загрязнении"
        AppLanguage.GERMAN -> "Details zur Luftbelastung"
        AppLanguage.FRENCH -> "Détails sur la pollution"
        AppLanguage.SPANISH -> "Más sobre la contaminación"
        else -> "Air Pollution Details"
    }
}


