package com.example.domain

data class PollutantGuide(
    val id: String,
    val symbol: String,
    val name: String,
    val shortDescription: String,
    val whatItIs: String,
    val healthHarm: String,
    val protectionTip: String,
    val whoLimit: String
)

object PollutantKnowledgeBase {

    fun getAllGuides(lang: AppLanguage): List<PollutantGuide> = listOf(
        getGuide("PM2.5", lang),
        getGuide("PM10", lang),
        getGuide("NO2", lang),
        getGuide("O3", lang),
        getGuide("SO2", lang),
        getGuide("CO", lang)
    )

    fun getGuide(id: String, lang: AppLanguage): PollutantGuide = when (id) {
        "PM2.5" -> PollutantGuide(
            id = "PM2.5",
            symbol = "PM₂.₅",
            name = when (lang) {
                AppLanguage.RUSSIAN -> "Мелкие твёрдые частицы PM2.5"
                AppLanguage.GERMAN -> "Feinstaub PM2.5"
                AppLanguage.FRENCH -> "Particules fines PM2.5"
                AppLanguage.SPANISH -> "Partículas finas PM2.5"
                else -> "Fine Particulate Matter (PM2.5)"
            },
            shortDescription = when (lang) {
                AppLanguage.RUSSIAN -> "Микрочастицы диаметром ≤ 2.5 мкм из выхлопов и дыма"
                AppLanguage.GERMAN -> "Ultrafeine Partikel ≤ 2,5 µm aus Abgasen und Rauch"
                AppLanguage.FRENCH -> "Particules ≤ 2,5 µm issues des gaz d'échappement"
                AppLanguage.SPANISH -> "Partículas microscópicas ≤ 2,5 µm de gases y humo"
                else -> "Microscopic airborne particles ≤ 2.5 µm from exhaust and smoke"
            },
            whatItIs = when (lang) {
                AppLanguage.RUSSIAN -> "Мельчайшие твёрдые и жидкие частицы сажи, тяжёлых металлов и сульфатов, в 30 раз тоньше человеческого волоса. Образуются при работе двигателей, отоплении и стирании шин."
                AppLanguage.GERMAN -> "Winzige Ruß-, Staub- und Aerosolpartikel, 30-mal dünner als ein Haar. Entstehen durch Straßenverkehr, Heizung und Reifenabrieb."
                AppLanguage.FRENCH -> "Minuscules particules de suie et d'aérosols issues du trafic routier, du chauffage et de l'usure des pneus."
                AppLanguage.SPANISH -> "Dimutas partículas de hollín y metales procedentes del tráfico, calefacción y desgaste de neumáticos."
                else -> "Microscopic soot, sulfate, and aerosol droplets 30x thinner than a human hair, emitted by vehicles, heating, and tire wear."
            },
            healthHarm = when (lang) {
                AppLanguage.RUSSIAN -> "Из-за микроскопического размера проникают глубоко в альвеолы лёгких и попадают напрямую в кровоток. Вызывают воспаление сосудов, обострение астмы и бронхита, повышают нагрузку на сердце и риск гипертонии."
                AppLanguage.GERMAN -> "Dringen tief in die Lungenbläschen und den Blutkreislauf ein. Fördern Asthma, Bronchitis und Herz-Kreislauf-Belastungen."
                AppLanguage.FRENCH -> "Pénètrent profondément dans les alvéoles pulmonaires et le sang. Aggravent l'asthme, la bronchite et la charge cardiovasculaire."
                AppLanguage.SPANISH -> "Penetran hasta los alvéolos pulmonares y el torrente sanguíneo, agravando el asma y el riesgo cardiovascular."
                else -> "Penetrates deep into lung alveoli and enters the bloodstream. Triggers asthma, airway inflammation, and increases cardiovascular strain."
            },
            protectionTip = when (lang) {
                AppLanguage.RUSSIAN -> "Выбирайте маршруты через парки и зелёные бульвары: листва задерживает до 25% частиц PM2.5."
                AppLanguage.GERMAN -> "Wählen Sie Parkwege: Bäume filtern bis zu 25 % des Feinstaubs."
                AppLanguage.FRENCH -> "Privilégiez les parcs : les arbres filtrent jusqu'à 25 % des PM2.5."
                AppLanguage.SPANISH -> "Elige rutas por parques: los árboles filtran hasta un 25 % de PM2.5."
                else -> "Choose tree-lined park corridors: canopies trap up to 25% of airborne PM2.5."
            },
            whoLimit = "≤ 15 µg/m³"
        )

        "PM10" -> PollutantGuide(
            id = "PM10",
            symbol = "PM₁₀",
            name = when (lang) {
                AppLanguage.RUSSIAN -> "Крупная взвешенная пыль PM10"
                AppLanguage.GERMAN -> "Grobstaub PM10"
                AppLanguage.FRENCH -> "Particules en suspension PM10"
                AppLanguage.SPANISH -> "Partículas gruesas PM10"
                else -> "Coarse Particulate Matter (PM10)"
            },
            shortDescription = when (lang) {
                AppLanguage.RUSSIAN -> "Дорожная и строительная пыль диаметром до 10 мкм"
                AppLanguage.GERMAN -> "Straßen- und Baustellenstaub bis 10 µm"
                AppLanguage.FRENCH -> "Poussière routière et de construction jusqu'à 10 µm"
                AppLanguage.SPANISH -> "Polvo vial y de construcción de hasta 10 µm"
                else -> "Inhalable road dust, pollen, and construction particles ≤ 10 µm"
            },
            whatItIs = when (lang) {
                AppLanguage.RUSSIAN -> "Крупные частицы пыли, песка, пыльцы и износа дорожного покрытия, поднимаемые в воздух автомобилями и ветром."
                AppLanguage.GERMAN -> "Aufgewirbelter Straßenstaub, Pollen und Abriebpartikel von Fahrbahnen und Baustellen."
                AppLanguage.FRENCH -> "Poussières soulevées par la circulation, pollens et débris de chaussée."
                AppLanguage.SPANISH -> "Polvo levantado por el tráfico, polen y partículas de obras."
                else -> "Airborne dust, road grit, pollen, and construction debris kicked up by traffic and wind."
            },
            healthHarm = when (lang) {
                AppLanguage.RUSSIAN -> "Оседает в носоглотке, трахее и бронхах. Вызывает раздражение глаз, першение в горле, кашель, заложенность носа и аллергические реакции."
                AppLanguage.GERMAN -> "Reizt Nase, Rachen und obere Atemwege; kann Husten und allergische Reaktionen auslösen."
                AppLanguage.FRENCH -> "Irrite les voies respiratoires supérieures, les yeux et déclenche toux et allergies."
                AppLanguage.SPANISH -> "Irrita ojos, garganta y vías respiratorias superiores, provocando tos y alergias."
                else -> "Settles in upper airways and bronchi, causing throat irritation, coughing, eye discomfort, and allergic flare-ups."
            },
            protectionTip = when (lang) {
                AppLanguage.RUSSIAN -> "После дождя концентрация PM10 резко падает. Избегайте строек и обочин сухих трасс."
                AppLanguage.GERMAN -> "Meiden Sie trockene Hauptstraßen und Baustellen bei starkem Wind."
                AppLanguage.FRENCH -> "Évitez les grands axes secs et les zones de travaux par temps venteux."
                AppLanguage.SPANISH -> "Evita avenidas secas y zonas de obras con viento."
                else -> "Avoid dusty roadsides and construction areas on dry, windy days."
            },
            whoLimit = "≤ 45 µg/m³"
        )

        "NO2" -> PollutantGuide(
            id = "NO2",
            symbol = "NO₂",
            name = when (lang) {
                AppLanguage.RUSSIAN -> "Диоксид азота (NO₂)"
                AppLanguage.GERMAN -> "Stickstoffdioxid (NO₂)"
                AppLanguage.FRENCH -> "Dioxyde d'azote (NO₂)"
                AppLanguage.SPANISH -> "Dióxido de nitrógeno (NO₂)"
                else -> "Nitrogen Dioxide (NO₂)"
            },
            shortDescription = when (lang) {
                AppLanguage.RUSSIAN -> "Токсичный газ из автомобильных выхлопов"
                AppLanguage.GERMAN -> "Reizgas aus Kraftfahrzeug-Abgasen"
                AppLanguage.FRENCH -> "Gaz irritant issu des gaz d'échappement"
                AppLanguage.SPANISH -> "Gas tóxico procedente de tubos de escape"
                else -> "Reddish-brown irritant gas emitted primarily by road traffic"
            },
            whatItIs = when (lang) {
                AppLanguage.RUSSIAN -> "Едкий газ, образующийся при сгорании топлива в двигателях внутреннего сгорания (особенно дизельных) и на ТЭЦ. Максимальная концентрация — у перекрёстков и в пробках."
                AppLanguage.GERMAN -> "Stechendes Gas aus Verbrennungsmotoren (besonders Diesel) und Kraftwerken; am höchsten an Kreuzungen."
                AppLanguage.FRENCH -> "Gaz issu de la combustion des moteurs thermiques et centrales, très concentré près des carrefours."
                AppLanguage.SPANISH -> "Gas formado en motores de combustión y tráfico denso; máximo en cruces y atascos."
                else -> "Pungent traffic exhaust gas produced when fuel burns in vehicle engines, peaking near intersections and highways."
            },
            healthHarm = when (lang) {
                AppLanguage.RUSSIAN -> "Сильно раздражает слизистую оболочку бронхов, вызывает спазм дыхательных путей, снижает местный иммунитет лёгких к вирусам и усугубляет течение астмы."
                AppLanguage.GERMAN -> "Entzündet die Bronchien, löst Atemwegsverengungen aus und schwächt die Lungenabwehr gegen Infekte."
                AppLanguage.FRENCH -> "Enflamme les bronches, réduit la fonction pulmonaire et augmente la vulnérabilité aux infections."
                AppLanguage.SPANISH -> "Inflama los bronquios, provoca broncoespasmo y reduce la defensa pulmonar frente a infecciones."
                else -> "Irritates bronchial linings, triggers airway constriction and asthma attacks, and lowers lung resistance to infections."
            },
            protectionTip = when (lang) {
                AppLanguage.RUSSIAN -> "Отойдите от проезжей части на 15–20 метров во дворы или параллельные улицы — уровень NO₂ снижается в 2 раза."
                AppLanguage.GERMAN -> "Gehen Sie 15–20 m abseits von Hauptstraßen in Nebenstraßen — NO₂ halbiert sich dort."
                AppLanguage.FRENCH -> "Éloignez-vous de 15 à 20 m des grands axes pour diviser par deux le niveau de NO₂."
                AppLanguage.SPANISH -> "Camina por calles paralelas a 20 m de avenidas principales para reducir el NO₂ a la mitad."
                else -> "Walk along side streets just 20 m away from busy avenues to cut NO₂ inhalation in half."
            },
            whoLimit = "≤ 40 µg/m³"
        )

        "O3" -> PollutantGuide(
            id = "O3",
            symbol = "O₃",
            name = when (lang) {
                AppLanguage.RUSSIAN -> "Приземный озон (O₃)"
                AppLanguage.GERMAN -> "Bodennahes Ozon (O₃)"
                AppLanguage.FRENCH -> "Ozone troposphérique (O₃)"
                AppLanguage.SPANISH -> "Ozono troposférico (O₃)"
                else -> "Ground-Level Ozone (O₃)"
            },
            shortDescription = when (lang) {
                AppLanguage.RUSSIAN -> "Агрессивный окислитель, возникающий на солнце из выхлопов"
                AppLanguage.GERMAN -> "Aggressives Oxidationsmittel bei starker Sonneneinstrahlung"
                AppLanguage.FRENCH -> "Gaz oxydant formé par le soleil et les gaz d'échappement"
                AppLanguage.SPANISH -> "Gas oxidante formado por radiación solar y tráfico"
                else -> "Reactive oxidant formed when sunlight reacts with vehicle emissions"
            },
            whatItIs = when (lang) {
                AppLanguage.RUSSIAN -> "В отличие от защитного озонового слоя высоко в стратосфере, приземный озон — вторичный загрязнитель, образующийся под действием ультрафиолета из выхлопных газов днём."
                AppLanguage.GERMAN -> "Sekundärschadstoff, der bei starkem Sonnenlicht aus Abgasen entsteht (Sommersmog)."
                AppLanguage.FRENCH -> "Polluant secondaire formé sous l'effet des UV à partir des oxydes d'azote."
                AppLanguage.SPANISH -> "Contaminante secundario generado por la luz solar sobre gases del tráfico."
                else -> "Unlike the protective upper-atmosphere ozone layer, ground-level ozone forms chemically in sunlight from exhaust gases."
            },
            healthHarm = when (lang) {
                AppLanguage.RUSSIAN -> "Вызывает окислительный стресс тканей лёгких, боль в груди при глубоком вдохе, сухой кашель, одышку и быструю утомляемость при беге."
                AppLanguage.GERMAN -> "Verursacht Lungenreizungen, Husten, Engegefühl in der Brust und geringere Belastbarkeit beim Sport."
                AppLanguage.FRENCH -> "Provoque un stress oxydatif pulmonaire, toux sèche, douleur thoracique et essoufflement."
                AppLanguage.SPANISH -> "Causa estrés oxidativo pulmonar, tos seca, opresión en el pecho y fatiga al hacer ejercicio."
                else -> "Causes oxidative damage to lung tissue, chest tightness during deep breaths, dry cough, and shortness of breath."
            },
            protectionTip = when (lang) {
                AppLanguage.RUSSIAN -> "Планируйте пробежки до 10:00 или вечером после заката, когда приземный озон минимален."
                AppLanguage.GERMAN -> "Trainieren Sie am besten morgens vor 10 Uhr oder abends nach Sonnenuntergang."
                AppLanguage.FRENCH -> "Privilégiez le sport tôt le matin ou après le coucher du soleil."
                AppLanguage.SPANISH -> "Corre temprano antes de las 10:00 o al atardecer cuando el ozono baja."
                else -> "Schedule outdoor workouts before 10:00 or after sunset when ozone concentrations drop."
            },
            whoLimit = "≤ 100 µg/m³"
        )

        "SO2" -> PollutantGuide(
            id = "SO2",
            symbol = "SO₂",
            name = when (lang) {
                AppLanguage.RUSSIAN -> "Диоксид серы (SO₂)"
                AppLanguage.GERMAN -> "Schwefeldioxid (SO₂)"
                AppLanguage.FRENCH -> "Dioxyde de soufre (SO₂)"
                AppLanguage.SPANISH -> "Dióxido de azufre (SO₂)"
                else -> "Sulphur Dioxide (SO₂)"
            },
            shortDescription = when (lang) {
                AppLanguage.RUSSIAN -> "Промышленный сернистый газ от ТЭЦ и заводов"
                AppLanguage.GERMAN -> "Industriegas aus Kraftwerken und Schwerindustrie"
                AppLanguage.FRENCH -> "Gaz industriel issu des centrales et usines"
                AppLanguage.SPANISH -> "Gas industrial de centrales térmicas y refinerías"
                else -> "Sharp-smelling industrial gas from power plants and heavy fuel burning"
            },
            whatItIs = when (lang) {
                AppLanguage.RUSSIAN -> "Бесцветный газ с резким запахом, выделяющийся при сжигании угля, мазута и в промышленном производстве."
                AppLanguage.GERMAN -> "Stechend riechendes Gas aus der Verbrennung schwefelhaltiger Brennstoffe und Industrieanlagen."
                AppLanguage.FRENCH -> "Gaz à odeur piquante émis par les centrales thermiques et installations industrielles."
                AppLanguage.SPANISH -> "Gas irritante liberado al quemar carbón o combustibles industriales."
                else -> "Colorless gas with a sharp odor released by coal/oil power plants, refineries, and industrial processes."
            },
            healthHarm = when (lang) {
                AppLanguage.RUSSIAN -> "Раздражает глаза и слизистые дыхательных путей, способен провоцировать резкий бронхоспазм у людей с астмой даже при кратковременном воздействии."
                AppLanguage.GERMAN -> "Reizt Augen und Atemwege stark; kann bei Asthmatikern rasch Bronchospasmen auslösen."
                AppLanguage.FRENCH -> "Irrite les yeux et les voies respiratoires, pouvant déclencher des crises d'asthme rapides."
                AppLanguage.SPANISH -> "Irrita ojos y mucosas, y puede provocar broncoespasmo en personas con asma."
                else -> "Strongly irritates eyes and upper respiratory tract, and can rapidly trigger bronchospasm in people with asthma."
            },
            protectionTip = when (lang) {
                AppLanguage.RUSSIAN -> "Держитесь с наветренной стороны от промзон и крупных котельных."
                AppLanguage.GERMAN -> "Halten Sie Abstand zu Industriegebieten und Heizkraftwerken."
                AppLanguage.FRENCH -> "Restez à l'écart des zones industrielles sous le vent."
                AppLanguage.SPANISH -> "Mantén distancia de zonas industriales cuando el viento sople hacia la ciudad."
                else -> "Stay upwind and away from industrial corridors when SO₂ levels rise."
            },
            whoLimit = "≤ 40 µg/m³"
        )

        else -> PollutantGuide( // CO
            id = "CO",
            symbol = "CO",
            name = when (lang) {
                AppLanguage.RUSSIAN -> "Угарный газ (CO)"
                AppLanguage.GERMAN -> "Kohlenmonoxid (CO)"
                AppLanguage.FRENCH -> "Monoxyde de carbone (CO)"
                AppLanguage.SPANISH -> "Monóxido de carbono (CO)"
                else -> "Carbon Monoxide (CO)"
            },
            shortDescription = when (lang) {
                AppLanguage.RUSSIAN -> "Газ без запаха от неполного сгорания топлива"
                AppLanguage.GERMAN -> "Geruchloses Gas aus unvollständiger Verbrennung"
                AppLanguage.FRENCH -> "Gaz inodore issu d'une combustion incomplète"
                AppLanguage.SPANISH -> "Gas inodoro de combustión incompleta"
                else -> "Colorless, odorless gas from incomplete fuel combustion"
            },
            whatItIs = when (lang) {
                AppLanguage.RUSSIAN -> "Газ без цвета и запаха, выделяемый двигателями автомобилей в плотных заторах, тоннелях и подземных паркингах."
                AppLanguage.GERMAN -> "Farb- und geruchloses Gas in dichten Staus, Tunneln und Tiefgaragen."
                AppLanguage.FRENCH -> "Gaz invisible émis dans les embouteillages denses, tunnels et parkings."
                AppLanguage.SPANISH -> "Gas invisible generado en atascos densos, túneles y aparcamientos."
                else -> "Odorless gas emitted by idling engines in heavy traffic jams, tunnels, and enclosed garages."
            },
            healthHarm = when (lang) {
                AppLanguage.RUSSIAN -> "Связывается с гемоглобином крови в 200 раз сильнее кислорода, снижая снабжение мозга и сердца кислородом. Вызывает головную боль, головокружение и слабость."
                AppLanguage.GERMAN -> "Blockiert den Sauerstofftransport im Blut; verursacht Kopfschmerzen, Müdigkeit und Schwindel."
                AppLanguage.FRENCH -> "Réduit le transport d'oxygène dans le sang, causant maux de tête, fatigue et vertiges."
                AppLanguage.SPANISH -> "Reduce el transporte de oxígeno en la sangre, causando dolor de cabeza, mareos y fatiga."
                else -> "Binds to hemoglobin 200x faster than oxygen, reducing oxygen delivery to brain and heart, causing headaches and fatigue."
            },
            protectionTip = when (lang) {
                AppLanguage.RUSSIAN -> "Избегайте длительного пребывания в автомобильных пробках и плохо проветриваемых тоннелях."
                AppLanguage.GERMAN -> "Vermeiden Sie lange Aufenthalte in Tunneln und dichten Staus."
                AppLanguage.FRENCH -> "Évitez de rester dans les tunnels ou les files de véhicules à l'arrêt."
                AppLanguage.SPANISH -> "Evita permanecer junto a vehículos al ralentí en túneles o atascos."
                else -> "Avoid lingering inside traffic bottlenecks, tunnels, or enclosed parking structures."
            },
            whoLimit = "≤ 4000 µg/m³"
        )
    }
}
