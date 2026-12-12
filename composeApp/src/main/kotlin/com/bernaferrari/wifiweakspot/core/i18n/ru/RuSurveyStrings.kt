package com.bernaferrari.wifiweakspot.core.i18n.ru

import com.bernaferrari.wifiweakspot.core.i18n.SurveyStrings

object RuSurveyStrings : SurveyStrings {
    override val planTooLarge = "Выберите план поменьше (до 20 МБ и 100 мегапикселей)."
    override val planUnreadable = "Не удалось открыть план. Попробуйте другое изображение."
    override val compareRooms = "Сравнить два последних замера"
    override val differentAccessPoints = "Разные точки доступа"
    override val compareMaps = "Сравнить карты"
    override val matchLabels = "Выберите другую карту. На этом этаже дайте каждой точке одинаковое уникальное имя на обеих картах."
    override val suggestSpot = "Предложить место для замера"
    override val alternatePalette = "Сине-жёлтая карта"
    override val signalScale = "Шкала сигнала"
    override val signalScaleBody = "Процент показывает силу сигнала Wi-Fi на телефоне. Он не измеряет скорость интернета. Чем ближе значение в дБм к нулю, тем сильнее сигнал."
    override val noEstimate = "Без цвета — нет оценки."
    override val coverageKey = "Точки — замеры. Цветные области — оценка."
    override val reusePositions = "Сохранить позиции замеров на новом плане?"
    override val horizontalPosition = "По горизонтали, слева"
    override val verticalPosition = "По вертикали, сверху"
    override val measureHere = "Измерить здесь"
    override val recheckReading = "Повторить здесь"
    override val moveLeft = "Сдвинуть влево"
    override val moveRight = "Сдвинуть вправо"
    override val moveUp = "Сдвинуть вверх"
    override val moveDown = "Сдвинуть вниз"
    override fun mapPosition(x: Int, y: Int) = "Позиция: $x% слева, $y% сверху"
    override fun pointName(id: Long) = "Измерение $id"

    override val measuringHoldStill = "Измеряю… стой неподвижно"
    override val tapWhereYouAreStanding = "Коснитесь карты, где вы находитесь."
    override val chooseWifi = "Выберите Wi-Fi"
    override val undoLastReading = "Отменить последнее измерение"

    override val allReadings = "Все измерения"

    override val floorPlanTitle = "План помещения"
    override fun readingCount(count: Int) = "${count} ${plural(count, "измерение", "измерения", "измерений")}"

    override val mapOptions = "Варианты карты"
    override val usePlanPhoto = "Использовать фото плана"

    override val changePhoto = "Сменить фото"
    override val removePhoto = "Удалить фото"
    override val exportReadingsCsv = "Экспорт измерений (CSV)"

    override fun floorName(floor: Int) = if (floor == 0) "Подвал" else "Этаж ${floor}"
    override fun floorShortLabel(floor: Int) = if (floor == 0) "Б" else "${floor}"
    override fun floorButtonLabel(floor: Int) = "Этаж ${floorShortLabel(floor)}"
    override fun addFloor(floor: Int) = if (floor == 0) "Добавить подвал." else "Добавить этаж ${floor}"
    override val deleteFloorReadingsAction = "Удалить показания этого этажа."
    override fun deleteFloorBody(count: Int) = "Будут удалены измерения на этом этаже (${count})."

    override val oneRouterAtATime = "Одна карта измеряет покрытие одной точки доступа. В mesh-системах каждый узел отображается отдельно."

    override val noNetworksFound = "Сети пока не найдены. Убедитесь, что Wi-Fi и местоположение включены."
    override val scanning = "Сканирование…"
    override val refresh = "Обновить"
    override val switchWifiTitle = "Переключиться на другой Wi-Fi?"
    override val switchWifiBody = "Это очистит показания на каждом этаже этой карты. Создайте новую карту, чтобы сохранить обе."
    override val clearAndSwitch = "Очистить и переключить"

    override val deleteMapBody = "Все показания на каждом этаже будут удалены."

    override val noReadingsYet = "Здесь пока нет измерений. Нажмите на плане в том месте, где вы стоите."

    override val weakestFirst = "Сначала самые слабые, поэтому проблемные места сверху."
    override val mapYourHome = "Нанесите на карту свой дом"
    override val mapYourHomeBody = "Посмотрите покрытие Wi-Fi на плане дома. Используйте фото плана или пустую сетку."

    override val createMap = "Создать карту"

    override val namePlaceholder = "Верхний этаж, кабинет…"

    override val floorplanDescription = "План проекта"
    override fun coverageMapDescription(count: Int) =
        "Карта покрытия с ${readingCount(count)}."

    override val networkNotSeenHere = "Эта сеть Wi-Fi здесь не обнаружена. Измерение не сохранено."

    override val projectChangedWhileScanning = "Карта изменилась во время сканирования. Точка измерения не сохранена."

    override val couldNotSaveReading = "Не удалось сохранить измерение. Остальные измерения сохранены."

    override fun defaultMapName(index: Int) = if (index == 1) "Домой" else "Дом ${index}"
    override val stillSavingMap = "Карта сохраняется. Немного подождите."

    override val noFreshScan = "Android не предоставил новых результатов сканирования. Немного подождите и повторите попытку."

    override val couldNotScan = "Не удалось выполнить сканирование. Проверьте Wi-Fi и настройки местоположения."
    override val chooseAccessPointFirst = "Выберите точку доступа перед отображением ее зоны покрытия."
    override val saveMeasurementBeforeExport = "Перед экспортом сохраните хотя бы одно измерение."
    override val couldNotExportProject = "Не удалось экспортировать этот проект. Попробуйте еще раз."

    override val connectToYourWifi = "Подключитесь к своему Wi-Fi"
    override fun checkingRoom(room: String) = "Проверяю ${room}… сохраняйте спокойствие."
    override val connectedWifi = "Подключённая сеть Wi-Fi"
    override val connectedNoReading = "Устройство подключено, но измерение сигнала пока недоступно."

    override val connectToCheck = "Подключитесь к Wi-Fi, который хотите проверить."
    override fun removedRoom(room: String) = "Удален ${room}"
    override val undo = "Отменить"
    override val roomsEmptyHint = "Остановитесь в комнате и сохраните измерение. Измерьте сигнал в другой комнате, чтобы найти слабые места."

    override val noWifiSignal = "Нет сигнала Wi-Fi"
    override val saveRoom = "Комната сохранения."
    override fun dbStronger(delta: Int) = "${delta} дБ сильнее"
    override fun dbWeaker(delta: Int) = "${delta} дБ слабее"
    override val savedRooms = "Сохраненные комнаты"
    override fun deleteRoom(room: String) = "Удалить ${room}"
    override fun roomDescription(room: String, quality: String, reading: String) = "${room}, сигнал: ${quality}, ${reading}. Просмотрите измерения и повторно измерьте сигнал здесь."

    override val noSignalToSave = "Нет сигнала Wi-Fi для сохранения. Сначала подключитесь к своему Wi-Fi."
    override val allowScansToLink = "Разрешите сканирование Wi-Fi в разделе «Сети», чтобы связать измерение с вашей сетью."

    override val connectToSpotNetwork = "Подключитесь к сети этого места, прежде чем перепроверять его."
    override fun savedRoom(room: String) = "Сохранено ${room}"
    override val couldNotSaveStableReading = "Не удалось сохранить стабильное измерение. Не двигайтесь, оставайтесь в той же сети Wi-Fi и повторите попытку."

    override val whereAreYou = "Где вы находитесь?"
    override val somewhereElse = "Где-то ещё"

    override fun savedAt(time: String) = "Сохранено ${time}"
    override val moveRouterTip = "Попробуйте переместить маршрутизатор выше, ближе к центру или ближе к этой комнате."
    override val betterThanLastTime = "Лучше, чем в прошлый раз."
    override val worseThanLastTime = "Хуже, чем в прошлый раз."
    override val sameAsLastTime = "То же, что и в прошлый раз."
    override val earlierChecks = "Предыдущие проверки"
    override val remove = "Удалить"
    override fun connectToRecheck(ssid: String?) =
        "Подключитесь к ${ssid?.ifBlank { null } ?: "то же самое Wi-Fi"}, чтобы проверить еще раз."

    override val stepDeveloperOptionsTitle = "Включите параметры разработчика."
    override val stepDeveloperOptionsBody = "В настройках откройте **О телефоне** и нажмите **Номер сборки** 7 раз. Может потребоваться подтверждение блокировки экрана."

    override val openAboutPhone = "Открыть О телефоне"
    override val stepThrottlingTitle = "Отключить Wi-Fi регулирование сканирования"
    override val stepThrottlingBody = "В разделе **Для разработчиков** найдите **Сети** и отключите **Ограничивать поиск сетей Wi‑Fi**. Названия могут отличаться на разных устройствах."

    override val openDeveloperOptions = "Открыть параметры разработчика"
    override val stepComeBackTitle = "Вернись сюда."
    override val stepComeBackBody = "Когда вы вернётесь, WiFi Weakspot автоматически проверит настройку. Ограничение можно включить снова в любой момент."

    override val hideComputerMethod = "Скрыть способ с компьютером"

    override val useAdbInstead = "Настроить через ADB на компьютере"

    override val adbCommandClipLabel = "ADB команда"
    override val hideRootOption = "Скрыть способ с root"

    override val useRootInstead = "Настроить с root-доступом"

    override val scanLimitFootnote = "Android ограничивает сканирование для экономии заряда батареи. Вы можете в любой момент снова включить лимит."
    override val unlimitedWithRootTitle = "Неограниченное количество сканирований с помощью root"
    override val unlimitedOnTitle = "Включено неограниченное сканирование."
    override val unlimitedOnBody = "Соседние сети и графики каналов обновляются каждые несколько секунд."
    override val scansLimitedTitle = "Количество сканирований ограничено."
    override val scansLimitedAndroid9Body = "В Android 9 разрешено не более 4 сканирований за 2 минуты, и отключить это ограничение нельзя. Во время ожидания WiFi Weakspot показывает последние результаты."

    override val usingRoot = "Использование root"
    override val deviceRooted = "Ваше устройство рутировано."
    override val rootScanningBody = "Сканирование проходит через системную оболочку, поэтому в настройках разработчика ничего менять не нужно."
    override val rootDeniedBody = "Доступ root не разрешён. Разрешите WiFi Weakspot в приложении управления root и повторите попытку либо используйте параметры разработчика ниже."

    override val rootNotNeededBody = "Количество сканирований уже неограничено. Рут не нужен."
    override val rootOfferBody = "Используйте root для сканирования без изменения параметров разработчика. Приложение управления root один раз запросит разрешение."

    override val stopUsingRoot = "Прекратите использовать root"
    override val waitingForRootManager = "Ожидание приложения управления root…"

    override val tryRootAgain = "Попробуйте root еще раз."
    override val useRoot = "Используйте root"
    override val copied = "Скопировано"
    override val copyCommand = "Скопировать команду"

}
