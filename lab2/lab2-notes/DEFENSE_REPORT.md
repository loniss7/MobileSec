# Лабораторная работа № 2. Безопасность Android, разрешения и IPC

## 1. Цель работы

У приложения «Заметки» есть несколько точек входа. Android может передать ему ссылку или действие из уведомления, а другое приложение может запросить файл или список заголовков. IPC (межпроцессное взаимодействие) позволяет передавать такие запросы и данные между процессами. Например, Android доставляет запрос клиента к `TitlesProvider` через Binder, а файловый менеджер читает экспорт через выданный ему URI.

В лабораторной нужно ограничить доступ на каждой границе. Манифест задаёт, кто может вызвать компонент. Код проверяет формат и смысл входных данных. Для уведомлений и файлов приложение делегирует только предусмотренное действие. Провайдер заголовков проверяется системой по подписи и возвращает ограниченный набор полей.

## 2. Технологии и где они используются

| Технология | Назначение в проекте |
|---|---|
| Kotlin | Язык модулей `:notes` и `:client`. Например, `IncomingNote` описывает три возможных результата разбора ссылки, а `toLongOrNull()` обрабатывает переполнение ID без исключения. |
| Jetpack Compose | Рисует список и карточку заметки по состоянию. Экран также запускает системные диалоги разрешения, выбора фото и отправки файла. |
| Room | Хранит заметки в SQLite. `NoteDao.getById()` загружает заметку по ID, а `titlesBlocking()` выбирает только ID и заголовки. |
| ViewModel | Хранит состояние редактора, вызывает репозиторий и принимает результат выбора фото. `NoteViewModel` проверяет наличие заметки перед тем, как разрешить её редактировать. |
| StateFlow | Хранит актуальное состояние для подписчиков. `NoteScreen` читает `uiState`, а `NotesNavHost` наблюдает за входящими ссылками. |
| Корутина | Выполняет операции, которые могут приостанавливаться. Room загружается из `viewModelScope`, фото копируется на `Dispatchers.IO`, таймер напоминания использует `delay()`. |
| Intent | Описывает действие, данные и, при необходимости, получателя. Входящая ссылка приходит как `ACTION_VIEW`, файл отправляется через `ACTION_SEND`. |
| PendingIntent | Даёт системе возможность выполнить подготовленное действие позднее от имени приложения-создателя. Используется для открытия заметки и закрытия напоминания. |
| BroadcastReceiver | Получает широковещательный Intent. `ReminderActionReceiver` принимает «Готово» и отменяет напоминание. |
| ContentProvider | Публикует контракт доступа к данным через `content://`. `TitlesProvider` отдаёт строки с заголовками по одному URI. |
| FileProvider | Реализация ContentProvider для файлов. Формирует URI для экспортированного текста и позволяет дать получателю временное право чтения. |
| AndroidManifest | Регистрирует компоненты, объявляет разрешения и фильтры Intent. В APK попадает результат слияния с манифестами библиотек. |
| Runtime permission | Пользователь выдаёт его через системный диалог. `POST_NOTIFICATIONS` запрашивается при нажатии «Напомнить» на API 33 и новее. |
| Signature permission | Система выдаёт его приложению, запросившему разрешение и имеющему совместимую подпись. Так ограничивается доступ к `TitlesProvider`. |
| ADB | Позволяет устанавливать APK, запускать Activity, читать журналы и проверять, что система отклоняет запросы от shell. |

## 3. Архитектура

~~~text
lab2-notes/
├── notes/                   Основное приложение
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/edu/androidsec/notes/
│       │   ├── NotesApp.kt, MainActivity.kt
│       │   ├── di/          Создание зависимостей
│       │   ├── data/db/     Room, DAO, таблица заметок
│       │   ├── data/        Репозиторий
│       │   ├── domain/      Модели Note и NoteTitle
│       │   ├── ui/          Список, редактор и навигация
│       │   ├── deeplink/    Разбор ссылки
│       │   ├── reminder/    Разрешение, планировщик и ресивер
│       │   ├── photo/       Выбор фото и приватная копия
│       │   ├── share/       Экспорт текста и отправка
│       │   └── provider/    Доступ к заголовкам
│       └── res/             Строки интерфейса и каталог FileProvider
├── client/                  Приложение-клиент для чтения заголовков
├── gradle/                  Gradle Wrapper и версии зависимостей
└── scripts/check.sh         Проверки установленного APK через ADB
~~~

В новом процессе [NotesApp](notes/src/main/java/edu/androidsec/notes/NotesApp.kt) создаёт канал уведомлений `reminders`. [AppContainer](notes/src/main/java/edu/androidsec/notes/di/AppContainer.kt) лениво создаёт базу, репозиторий, хранилище фото и планировщик. При первом запуске [MainActivity.onCreate()](notes/src/main/java/edu/androidsec/notes/MainActivity.kt) разбирает входящий Intent и устанавливает Compose-интерфейс. При восстановлении Activity навигация восстанавливает сохранённый экран. Пока `MainActivity` находится наверху стека, `singleTop` позволяет обработать новый Intent в `onNewIntent()`. Метод заменяет сохранённый Intent и передаёт новый результат в навигацию.

Compose передаёт события во ViewModel. ViewModel вызывает репозиторий, который преобразует доменные модели в записи Room и обратно. DAO выполняет SQL. Список обновляется из потока Room. На экране заметки результат запроса попадает в `NoteUiState`. Одноразовые сообщения идут через `Channel`.

Клиент использует собственные Activity и ViewModel. [TitlesClient](client/src/main/java/edu/androidsec/notes/client/TitlesClient.kt) вызывает `ContentResolver.query()` для фиксированного URI. Android проверяет разрешение до вызова `TitlesProvider.query()`.

~~~mermaid
sequenceDiagram
    participant A as Android
    participant M as MainActivity
    participant N as NotesNavHost
    participant V as NoteViewModel
    participant R as Repository
    participant D as DAO и Room
    A->>M: ACTION_VIEW
    M->>M: Проверка URI и ID
    alt Корректная ссылка
        M->>N: IncomingNote.Open(id)
        N->>V: Открыть маршрут с ID
        V->>R: get(id)
        R->>D: getById(id)
        D-->>V: Заметка или null
        V-->>N: Редактор или «Заметка не найдена»
    else Некорректная ссылка
        M->>N: IncomingNote.Invalid
        N->>N: Сообщение без перехода
    end
~~~

~~~mermaid
sequenceDiagram
    participant U as Пользователь
    participant A as Android
    participant R as ReminderActionReceiver
    participant F as FileProvider
    participant C as Стороннее приложение
    U->>A: Нажимает «Готово»
    A->>R: Отправляет явный immutable PendingIntent
    R->>R: Сверяет действие и ID, отменяет напоминание
    U->>A: Выбирает получателя текстового файла
    A-->>C: ACTION_SEND и временное право чтения URI
    C->>F: openFile(uri)
    F-->>C: Данные экспортированного файла
~~~

~~~mermaid
sequenceDiagram
    participant C as Клиент
    participant A as Android
    participant T as TitlesProvider
    participant D as Room
    C->>A: query(content://…/notes)
    alt Разрешение signature выдано
        A->>T: query с фиксированным URI
        T->>D: SELECT id, title FROM notes ORDER BY id
        D-->>T: ID и заголовки
        T-->>C: MatrixCursor
    else Разрешение отсутствует
        A-->>C: SecurityException
    end
~~~

## 4. Что выполнено по каждому заданию

### IPC-1. Манифест и границы доступа

**Требование и заготовка.** Явно выставить `android:exported` в итоговом манифесте и оставить системное разрешение уведомлений. В `starter` в манифесте приложения объявлена точка входа `MainActivity`, список разрешений находится в XML-комментарии. Библиотеки AndroidX уже участвуют в слиянии.

**Изменение.** В [AndroidManifest.xml](notes/src/main/AndroidManifest.xml#L4) активировано `POST_NOTIFICATIONS`. У ресивера и файлового провайдера выставлено `exported="false"`. `MainActivity` оставлена открытой для лаунчера и ссылок. `TitlesProvider` открыт, а доступ к нему ограничен разрешением `READ_NOTES` уровня `signature`.

~~~xml
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<permission
    android:name="edu.androidsec.notes.permission.READ_NOTES"
    android:description="@string/permission_read_notes_description"
    android:label="@string/permission_read_notes_label"
    android:protectionLevel="signature" />
~~~

Первая строка позволяет запросить право показа уведомлений. Блок `permission` определяет новое разрешение для клиента. Атрибут `protectionLevel` указывает Android проверять подпись. На этапе сборки Gradle объединяет манифесты. `InitializationProvider` и `androidx.room.MultiInstanceInvalidationService` имеют `exported="false"`. `ProfileInstallReceiver` запускает операции с профилями выполнения для инструментов и защищён системным `android.permission.DUMP` с уровнем `signature|privileged|development`. Разрешение `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` генерируется при сборке, принадлежит приложению и имеет уровень `signature`.

**Как проверить.** Выполнить `bash scripts/check.sh manifest` и посмотреть список компонентов установленного APK. Вывод и статус приведены в [разделе 7](#7-результаты-проверок).

### IPC-2. Разрешение на уведомления и системный выбор фото

**Требование и заготовка.** На API 33+ право нужно запрашивать при нажатии «Напомнить». Фото нужно выбирать через системный UI. В заготовке обе кнопки показывали Toast о незавершённой функции. Копирование фото в приватный каталог, подключение лямбд в Compose и обработка ошибки в модели уже были предусмотрены.

**Изменение.** [rememberNotificationPermission()](notes/src/main/java/edu/androidsec/notes/reminder/ReminderPermission.kt#L31) показывает объяснение до запроса. Для API ниже 33 и уже выданного разрешения сразу запускается `scheduleReminder()`. Первый отказ, после которого Android ещё разрешает запрос, сохраняется в приватных настройках. Если после такого отказа Android перестаёт рекомендовать повторный запрос, открывается предложение перейти в настройки уведомлений. После выдачи права в диалоге или возврата из настроек выполняется исходное действие.

~~~kotlin
when {
    context.hasNotificationPermission() -> completeRequest()
    shouldExplainAgain() || !preferences.getBoolean(KEY_PREVIOUS_DENIAL, false) -> explanation = true
    else -> settings = true
}
~~~

Первая ветка выполняет действие сразу. Вторая открывает объяснение при первом запросе или после отказа, когда запрос ещё можно повторить. Третья ведёт к настройкам. Флаг отказа сохраняется вместе с настройками приложения. После выдачи права флаг удаляется.

В [rememberPhotoPicker()](notes/src/main/java/edu/androidsec/notes/photo/PhotoPicker.kt#L11) контракт `PickVisualMedia` запускается с `ImageOnly`. Нулевой результат означает отмену. В остальных случаях [NoteViewModel.onPhotoPicked()](notes/src/main/java/edu/androidsec/notes/ui/note/NoteViewModel.kt) передаёт полученный URI в [PhotoStore.copyToPrivateStorage()](notes/src/main/java/edu/androidsec/notes/photo/PhotoStore.kt#L23). После успешного копирования редактор получает путь к своей копии. При ошибке удаляется неполный файл и появляется сообщение, а прежнее вложение сохраняется. Системный выбор даёт право на выбранный URI без доступа ко всей галерее.

**Как проверить.** На API 33+ открыть сохранённую заметку, нажать «Напомнить», проверить объяснение, два отказа и выдачу права в настройках. Выбрать фото, отменить повторный выбор и убедиться, что прежнее вложение осталось. Статусы приведены в [разделе 7](#7-результаты-проверок).

### IPC-3. Проверка deep link

**Требование и заготовка.** Открывать заметки по `notes://note/<id>`. В заготовке Activity и навигация уже принимали результат парсера. Сам парсер всегда выдавал `None`, фильтра в манифесте не было, а для отсутствующей записи открывался пустой редактор.

**Изменение.** [Манифест](notes/src/main/AndroidManifest.xml#L28) маршрутизирует `ACTION_VIEW` со схемой `notes` и хостом `note`. [NoteDeepLink.parse()](notes/src/main/java/edu/androidsec/notes/deeplink/NoteDeepLink.kt#L20) сначала проверяет действие, схему и точный authority. Параметры query и fragment запрещены. Затем проверяется закодированный путь.

~~~kotlin
val path = uri.encodedPath ?: return IncomingNote.Invalid
if (!idPath.matches(path)) return IncomingNote.Invalid
val id = path.substring(1).toLongOrNull() ?: return IncomingNote.Invalid
return if (id > 0) IncomingNote.Open(id) else IncomingNote.Invalid
~~~

Первая строка требует путь. Регулярное выражение допускает один сегмент из ASCII-цифр. Преобразование обрабатывает переполнение. Последняя строка исключает нулевой ID, который занят маршрутом создания заметки. [NoteViewModel.load()](notes/src/main/java/edu/androidsec/notes/ui/note/NoteViewModel.kt#L60) обращается в Room. При отсутствии записи выставляется `isMissing`. [NoteScreen](notes/src/main/java/edu/androidsec/notes/ui/note/NoteScreen.kt) показывает сообщение и убирает кнопки редактора. Методы сохранения, удаления и напоминания также проверяют состояние.

**Как проверить.** Подать через ADB существующий ID, отсутствующий ID, буквы, пустой, отрицательный, составной ID и ID за пределами `Long`. Проверить холодный запуск и новый Intent в запущенной Activity. Вывод приведён в [разделе 7](#7-результаты-проверок).

### IPC-4. Безопасные действия в уведомлении

**Требование и заготовка.** У уведомления нужна кнопка «Готово», а открытие заметки и закрытие напоминания должны использовать явные immutable `PendingIntent`. В заготовке были канал, задержка и построение уведомления. Действия не были подключены, метод ресивера был пуст.

**Изменение.** [ReminderScheduler.showNotification()](notes/src/main/java/edu/androidsec/notes/reminder/ReminderScheduler.kt#L48) готовит два явных интента. `getActivity()` открывает `MainActivity` по ссылке. `getBroadcast()` адресует действие `DONE` закрытому `ReminderActionReceiver`. Оба интента используют URI с полным ID; он входит в идентичность `PendingIntent`. Уведомления также различаются по строковому тегу с полным ID.

~~~kotlin
val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
~~~

`FLAG_IMMUTABLE` блокирует изменение интента его получателем. `FLAG_UPDATE_CURRENT` позволяет приложению-создателю обновить собственный токен. `PendingIntent.getBroadcast(context, 0, markDone, flags)` сохраняет операцию доставки подготовленного интента. [ReminderActionReceiver.onReceive()](notes/src/main/java/edu/androidsec/notes/reminder/ReminderActionReceiver.kt#L11) проверяет действие, положительный ID и совпадение ID в URI с extra. Затем [ReminderScheduler.cancel()](notes/src/main/java/edu/androidsec/notes/reminder/ReminderScheduler.kt#L41) отменяет таймер и снимает уведомление. Запрос к Room здесь не выполняется.

**Как проверить.** Создать напоминание, раскрыть уведомление, нажать «Готово» и проверить строку `DONE received for note 1` в logcat. При прямом запросе от shell обработка действия должна отсутствовать. Вывод приведён в [разделе 7](#7-результаты-проверок).

### IPC-5. Экспорт заметки через FileProvider

**Требование и заготовка.** Передавать текстовый файл через chooser и давать выбранному приложению временное право чтения одного URI. В заготовке `NoteExporter` записывал текст в `cacheDir/exports`, а `ShareNote` показывал Toast. Провайдер и карта путей отсутствовали.

**Изменение.** [NoteExporter.export()](notes/src/main/java/edu/androidsec/notes/share/NoteExporter.kt#L11) сохраняет каждую отправку в отдельный файл, чтобы действующее разрешение на старый URI не давало доступ к более поздней версии текста. [file_paths.xml](notes/src/main/res/xml/file_paths.xml) разрешает только `cacheDir/exports/`. [ShareNote.shareNoteAsFile()](notes/src/main/java/edu/androidsec/notes/share/ShareNote.kt#L17) запрашивает URI у провайдера.

~~~kotlin
val uri = FileProvider.getUriForFile(context, AUTHORITY, file)
val send = Intent(Intent.ACTION_SEND).apply {
    type = "text/plain"
    putExtra(Intent.EXTRA_STREAM, uri)
    clipData = ClipData.newRawUri(file.name, uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
~~~

Первая строка возвращает `content://` для файла из настроенного каталога. MIME-тип описывает текст. `EXTRA_STREAM` передаёт URI приложению-получателю, а `ClipData` связывает вложение с URI, на который Android распространяет grant. Флаг даёт только чтение. `Intent.createChooser()` открывает системный выбор получателя. Android ограничивает действие разрешения жизненным циклом получателя.

**Как проверить.** Нажать «Поделиться файлом», открыть выбранное приложение и проверить текст. Затем запросить чтение того же URI из shell, у которого нет grant. Вывод приведён в [разделе 7](#7-результаты-проверок).

### IPC-6. Чтение заголовков доверенным клиентом

**Требование и заготовка.** Доверенный клиент должен видеть только ID и заголовки, а клиент с другой подписью должен получить отказ. В заготовке клиент и `NoteDao.titlesBlocking()` уже существовали. `TitlesProvider.query()` возвращал `null`, провайдер и разрешение отсутствовали в манифесте.

**Изменение.** У [TitlesProvider](notes/src/main/java/edu/androidsec/notes/provider/TitlesProvider.kt) один канонический URI `content://edu.androidsec.notes.provider/notes`. Android требует `edu.androidsec.notes.permission.READ_NOTES` для доступа. `grantUriPermissions="false"` отключает выдачу обходного временного доступа. `query()` отклоняет неподдерживаемые параметры и передаёт Room фиксированный запрос, без SQL из входных данных.

~~~kotlin
val columns = projection?.toList() ?: COLUMNS
require(columns.isNotEmpty() && columns.all { it in COLUMNS }) { "Unsupported projection" }
val titles = checkNotNull(context).appContainer.database.noteDao().titlesBlocking()
~~~

Первая строка выбирает колонки клиента или стандартные `_id` и `title`. Вторая отклоняет всё за пределами контракта, в том числе попытки запросить текст заметки. Третья читает данные из Room. Затем `MatrixCursor` формирует ответ с разрешёнными полями. `insert()`, `update()`, `delete()` и `call()` отклоняются. Стандартные операции пакетной записи делегируют тем же методам. Файлового интерфейса у этого провайдера нет.

**Как проверить.** Сравнить отпечатки сертификатов через `apksigner`, открыть обычный клиент и клиент с отдельным тестовым ключом, проверить диагностику и запрос. Отдельно выполнить отрицательные запросы от shell. Вывод приведён в [разделе 7](#7-результаты-проверок).

## 5. Изменённые файлы относительно starter

| Файл | IPC | В заготовке | Что сделано и зачем |
|---|---|---|---|
| [AndroidManifest.xml](notes/src/main/AndroidManifest.xml) | 1, 2, 3, 4, 5, 6 | Лаунчер, закомментированные разрешения | Объявлены нужное системное разрешение, фильтр ссылок, ресивер, оба провайдера и защита signature. |
| [ReminderPermission.kt](notes/src/main/java/edu/androidsec/notes/reminder/ReminderPermission.kt) | 2 | Заглушка запроса, функция проверки права | Добавлены объяснение, системный запрос, обработка отказов и переход в настройки. |
| [PhotoPicker.kt](notes/src/main/java/edu/androidsec/notes/photo/PhotoPicker.kt) | 2 | Toast вместо выбора | Добавлен системный выбор одного изображения. |
| [PhotoStore.kt](notes/src/main/java/edu/androidsec/notes/photo/PhotoStore.kt) | 2 | Копирование и превью | Добавлена очистка неполного файла при ошибке. |
| [NoteDeepLink.kt](notes/src/main/java/edu/androidsec/notes/deeplink/NoteDeepLink.kt) | 3 | Парсер всегда возвращал `None` | Добавлена проверка контракта ссылки и границ ID. |
| [NoteViewModel.kt](notes/src/main/java/edu/androidsec/notes/ui/note/NoteViewModel.kt) | 2, 3 | Пустой редактор после неудачного поиска | Добавлено состояние отсутствующей заметки и проверки действий. Отмена корутины копирования пробрасывается. |
| [NoteScreen.kt](notes/src/main/java/edu/androidsec/notes/ui/note/NoteScreen.kt) | 3 | Всегда показывал редактор после загрузки | Добавлен экран отсутствующей заметки без кнопок изменения. |
| [ReminderScheduler.kt](notes/src/main/java/edu/androidsec/notes/reminder/ReminderScheduler.kt) | 4 | Таймер и простое уведомление | Добавлены два неизменяемых действия и независимая идентификация таймеров и уведомлений. |
| [ReminderActionReceiver.kt](notes/src/main/java/edu/androidsec/notes/reminder/ReminderActionReceiver.kt) | 4 | Пустой обработчик | Добавлена проверка действия и ID, отмена и запись результата в журнал. |
| [NoteExporter.kt](notes/src/main/java/edu/androidsec/notes/share/NoteExporter.kt) | 5 | Файл перезаписывался при повторной отправке одной заметки | Каждый экспорт получает свой URI, предыдущий grant действует только на свой файл. |
| [ShareNote.kt](notes/src/main/java/edu/androidsec/notes/share/ShareNote.kt) | 5 | Создавал файл и показывал Toast | Добавлены URI, chooser и временное право чтения. |
| [file_paths.xml](notes/src/main/res/xml/file_paths.xml) | 5 | Файл отсутствовал | Объявлен единственный корень `cacheDir/exports`. |
| [strings.xml](notes/src/main/res/values/strings.xml) | 5 | Строка заголовка chooser | Добавлено сообщение об ошибке отправки. |
| [TitlesProvider.kt](notes/src/main/java/edu/androidsec/notes/provider/TitlesProvider.kt) | 6 | Пустые методы | Добавлены строгий контракт чтения и явный запрет записи. |
| [README.md](README.md) | 7 | Описание заготовки, чек-лист | Добавлены результаты, команды запуска и проверок. |
| [DEFENSE_REPORT.md](DEFENSE_REPORT.md) | 7 | Файл отсутствовал | Добавлен отчёт с привязкой к заданиям, схемами и сценарием защиты. |

`MainActivity`, граф навигации, DAO, клиент, начальные заметки и код создания канала были предоставлены в `starter` и используются в реализации.

## 6. Модель безопасности

| Точка входа | Кто имеет доступ | Механизм | Проверка |
|---|---|---|---|
| `MainActivity` | Лаунчер, система, приложения с подходящим Intent | `exported=true`, фильтр ссылок, проверка URI и ID в коде | Манифест APK, ссылки из ADB |
| `ReminderActionReceiver` | Само приложение и система через выданный PendingIntent | `exported=false`, явное действие, immutable токен, проверка ID | Кнопка уведомления, запрос от shell |
| `FileProvider` | Само приложение и получатель конкретного URI | `exported=false`, один каталог и временный read grant | Манифест, chooser, попытка чтения от shell |
| `TitlesProvider` | Приложения с выданным `READ_NOTES` | `signature`, один URI, проекция двух колонок, запрет записи | Два сертификата клиента и запросы от shell |
| `InitializationProvider` | AndroidX при запуске процесса | `exported=false` | Манифест APK |
| `androidx.room.MultiInstanceInvalidationService` | Приложение | `exported=false` | Манифест APK |
| `ProfileInstallReceiver` | Вызывающие стороны с системным `DUMP` | Системное разрешение `signature` с дополнительными флагами | Манифест и уровень защиты на эмуляторе |
| `client.MainActivity` | Лаунчер и приложения, запускающие Activity | Экспортируется экран. Запрос к заметкам проверяется независимо у провайдера | Запуск клиента с двумя подписями |

- `exported=true` разрешает системную маршрутизацию извне с учётом разрешений. `exported=false` закрывает обычные внешние вызовы. Адресный URI grant или PendingIntent даёт конкретное делегированное действие.
- Неявный Intent описывает действие, а Android выбирает получателя по фильтрам. Явный Intent указывает компонент. Intent содержит описание операции. PendingIntent даёт право позже выполнить её от имени создателя.
- Mutable PendingIntent допускает заполнение или изменение части данных получателем. Immutable PendingIntent фиксирует их для получателя. Создатель может обновить свои extras с `FLAG_UPDATE_CURRENT`.
- ContentProvider задаёт контракт чтения строк или других данных. FileProvider реализует файловый контракт и выдаёт адреса ограниченных каталогов.
- Runtime-разрешение зависит от решения пользователя. Разрешение уровня signature проверяется по подписи и запросу в манифесте клиента.
- Deep link с пользовательской схемой сопоставляется по фильтру. Android App Link использует HTTPS и проверяемую связь приложения с доменом через Digital Asset Links.
- Подпись APK подтверждает происхождение и целостность APK. При выдаче signature-разрешения Android проверяет совместимость сертификатов приложений. SHA-256 отпечатки в тесте показывают, какие сборки подписаны одинаково.

## 7. Результаты проверок

Проверка выполнена на Google Play AVD `emulator-5554`, Android 17 (API 37). Сборка обоих модулей прошла. Исходная проверка ветки `starter` дала `PASS=5 FAIL=13`, итоговая — `PASS=18 FAIL=0`. Проверочный скрипт использован в исходном виде. [Команды сборки и запуска](README.md#сборка-и-запуск) · [Вывод чек-листа](README.md#автоматическая-проверка).

| Пункт | Проверка | Статус | Фактический результат |
|---|---|---|---|
| IPC-1 | Компоненты и разрешения в APK | PASS | У всех семи компонентов `:notes` задан `exported`. Скрипт подтвердил защиту `DUMP` у библиотечного ресивера и отсутствие лишних системных разрешений. |
| IPC-2 | Запрос после действия, повторный отказ, настройки | PASS | Первый отказ сохранил доступ к редактору. После второго появилась кнопка настроек. Состояние права изменилось на `granted=true`, после возврата появилось напоминание. |
| IPC-2 | Выбор фото и последующая отмена | PASS | Системный выбор вернул фото. В `files/photos` появилась приватная копия на 9353 байта. Отмена нового выбора сохранила вложение на экране. |
| IPC-2 | Недоступный URI в хранилище фото | PASS | Инструментальный вызов `PhotoStore` вернул `FileNotFoundException`. В приватном каталоге был один файл до вызова и один после. |
| IPC-2 | Сообщение об ошибке в интерфейсе, запуск на API ниже 33 | NOT TESTED | Ошибка проверена на уровне хранилища. На эмуляторе API 37 проверены обычный выбор, отмена и разрешение на уведомления. |
| IPC-3 | Холодный запуск и новый Intent | PASS | URI `/1` открыл первую заметку с `LaunchState: COLD`. URI `/2` в открытой Activity сменил экран на «Прочитать лекцию 6». |
| IPC-3 | Отсутствующий и некорректный ID | PASS | `/999999` показал «Заметка не найдена». Для `/abc`, пустого пути, `/-1`, `/1/2`, переполнения и `/0` осталась ранее открытая заметка. |
| IPC-4 | Действия в уведомлении | PASS | Появились записи с разными тегами `1` и `2`. Кнопка записала `DONE received for note 2` и закрыла уведомление № 2. Нажатие на оставшееся уведомление открыло заметку № 1. |
| IPC-4 | Рассылка из shell | PASS | Явная рассылка и рассылка в пакет вернули `Broadcast completed: result=0`. Записи от ресивера нет. |
| IPC-5 | Чтение файла получателем и отказ без grant | PASS | Получатель из chooser прочитал 158 байт. Запись у него и чтение того же URI из shell дали `SecurityException`. Для файла вне корня провайдер отказался формировать URI. |
| IPC-6 | Подпись штатного клиента | PASS | `READ_NOTES` выдано, сертификаты совпадают, получено три заголовка. |
| IPC-6 | Другая подпись | PASS | Сертификат отличается. Клиент показал `READ_NOTES: не выдано` и `SecurityException: Permission Denial`. |
| IPC-6 | Доступ из shell и попытки записи доверенного приложения | PASS | Запросы shell отклонены системой. В доверенном тестовом приложении `insert`, `update`, `delete` и `call` дали `UnsupportedOperationException`. |

### Команды ADB и показательный вывод

**IPC-3.** Запустить команды для первого и отсутствующего ID. Семь остальных ссылок и результаты по каждой приведены в [README](README.md#ipc-3-deep-link).

~~~bash
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/1"
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/999999"
~~~

~~~text
Status: ok
LaunchState: COLD
Activity: edu.androidsec.notes/.MainActivity
~~~

Для второй команды `am start` вывел `Warning: Activity not started, intent has been delivered to currently running top-most instance.`, `Status: ok` и `Activity: edu.androidsec.notes/.MainActivity`. `uiautomator dump` показал «Заметка не найдена». Вывод `Status: ok` подтверждает доставку Intent. Наличие заметки проверено по экрану.

**IPC-4.** Внешний запрос и проверка журнала:

~~~bash
adb shell am broadcast -n edu.androidsec.notes/.reminder.ReminderActionReceiver -a edu.androidsec.notes.action.DONE --el edu.androidsec.notes.extra.NOTE_ID 1
adb logcat -d -s ReminderActionReceiver:I
~~~

В скрипте вывод рассылки — `Broadcast completed: result=0`, а строки от ресивера отсутствуют. При нажатии системной кнопки для заметки № 2 журнал показал:

~~~text
12-02 15:05:40.668  5072  5072 I ReminderActionReceiver: DONE received for note 2
~~~

**IPC-5.** Проверка именно URI, который передан локальному получателю:

~~~bash
adb shell content read --uri content://edu.androidsec.notes.files/exports/note-1-2839581975600850980.txt
~~~

~~~text
Error while accessing provider:edu.androidsec.notes.files
java.lang.SecurityException: Permission Denial: opening provider androidx.core.content.FileProvider from (null) (pid=6055, uid=2000) that is not exported from UID 10236
~~~

**IPC-6.** Проверка провайдера из shell и запуск штатного клиента:

~~~bash
adb shell content query --uri content://edu.androidsec.notes.provider/notes
adb shell am start -W -n edu.androidsec.notes.client/.MainActivity
~~~

~~~text
java.lang.SecurityException: Permission Denial: opening provider edu.androidsec.notes.provider.TitlesProvider from (null) (pid=4207, uid=2000) requires edu.androidsec.notes.permission.READ_NOTES or edu.androidsec.notes.permission.READ_NOTES
~~~

Штатный клиент показал «Разрешение READ_NOTES: выдано» и три заголовка. После установки сборки с другим ключом тот же запуск показал «Разрешение READ_NOTES: не выдано», «Подпись НЕ совпадает с «Заметками»» и `SecurityException`. [Команды, отпечатки и фрагменты вывода](README.md#ipc-6-провайдер-заголовков-и-подпись).

### Ограничения

Напоминания используют существующую архитектуру с таймером в процессе. Если Android остановит процесс до истечения задержки, отложенное уведомление не появится. На устройстве проверена API 37. Бонус с App Links в обязательный объём работы не входил.

## 8. Сценарий защиты на 6–7 минут

| Время | Что показать и объяснить | Ожидаемый результат |
|---|---|---|
| 0:00–0:50 | Открыть исходный и merged manifest. Показать системное разрешение, экспорт и signature-защиту. | Наружу открыты Activity, провайдер заголовков под signature и библиотечный ресивер под `DUMP`. |
| 0:50–1:55 | В сохранённой заметке нажать «Напомнить». Объяснить переходы при отказе. Открыть Photo Picker и выбрать изображение. | Запрос начинается после объяснения. Фото видно в редакторе. |
| 1:55–2:50 | Запустить `notes://note/1`, затем `/999999` и `/abc` через ADB. Показать `toLongOrNull()` и `isMissing`. | Открывается существующая заметка. Для отсутствующей показано сообщение. Некорректная ссылка не запускает редактор. |
| 2:50–3:55 | Создать напоминание. Показать два явных PendingIntent в коде и нажать «Готово» в системной шторке. | Уведомление исчезает, в logcat появляется строка `DONE received for note 1`. |
| 3:55–4:55 | Нажать «Поделиться файлом». Показать `file_paths.xml` и право на чтение URI. Проверить чтение от shell. | Выбранный получатель получает файл. Shell без grant получает отказ. |
| 4:55–6:20 | Открыть клиент с обычной подписью. Показать вывод клиента с другим ключом и запрос shell из README. | Обычный клиент видит заголовки. Другой клиент и shell получают отказ. |
| 6:20–6:45 | Показать итог `scripts/check.sh all` и проговорить оставшиеся ограничения. | Видны фактические статусы проверок. |

## 9. Вопросы к защите

1. **Что такое IPC?** Обмен данными или вызовами между процессами. В этой работе используются Intent, Binder-запросы к провайдерам и делегированные операции.
2. **Что означает `android:exported`?** Определяет доступность компонента обычному вызову из другого приложения.
3. **Зачем нужен merged manifest?** Android применяет манифест из APK после объединения деклараций приложения и зависимостей.
4. **Почему `MainActivity` экспортирована?** Её запускают лаунчер и внешние приложения по ссылке.
5. **Почему ресивер закрыт?** Отправка `DONE` должна быть доступна через действие уведомления. Обычная внешняя рассылка отклоняется.
6. **Как закрытый ресивер получает действие из уведомления?** Система исполняет PendingIntent с идентичностью приложения-создателя.
7. **Зачем нужен PendingIntent?** Он позволяет системе позже выполнить заранее подготовленную операцию от имени приложения.
8. **Зачем `FLAG_IMMUTABLE`?** Получатель PendingIntent не может изменить подготовленную операцию и подменить ID.
9. **Почему данным deep link нельзя доверять?** URI и Intent может сформировать любой внешний отправитель.
10. **Как проверяется существование заметки?** `NoteViewModel` запрашивает запись через репозиторий и Room. `null` переводит экран в состояние «Заметка не найдена».
11. **Почему используется Photo Picker?** Пользователь сам выдаёт доступ к выбранному изображению через системный интерфейс.
12. **Почему не нужны разрешения на чтение всей галереи?** Контракт предоставляет временный доступ к одному выбранному URI, который сразу копируется в приватный каталог.
13. **Зачем используется FileProvider?** Он формирует `content://` URI и позволяет выдать доступ к файлу из одного настроенного каталога.
14. **Как работает временное право чтения URI?** Android связывает URI и режим чтения с выбранным получателем на время обработки интента.
15. **Чем FileProvider отличается от TitlesProvider?** Первый открывает файлы из настроенного каталога, второй отдаёт строки курсора по конкретному контракту.
16. **Почему `TitlesProvider` экспортирован?** Клиент работает в другом приложении и должен обратиться к провайдеру. Доступ ограничивает `READ_NOTES`.
17. **Как работает signature permission?** Android проверяет подпись приложения-заявителя при решении, выдать ли разрешение.
18. **Почему клиент с другой подписью не получает данные?** Подпись не проходит проверку и клиент не получает право запроса.
19. **Может ли доверенный клиент изменять данные?** Нет. Доступ разрешает обратиться к провайдеру, а его методы записи выбрасывают `UnsupportedOperationException`.
20. **Чем App Link отличается от deep link?** App Link использует HTTPS и проверенную связь домена с приложением. `notes://` распределяется по объявленным intent-фильтрам.
21. **Почему ID передан и в URI, и в extra?** URI отличает PendingIntent разных заметок при сравнении интентов. Extra несёт числовой параметр, который ресивер сверяет с URI.
22. **Почему на API 32 нет запроса `POST_NOTIFICATIONS`?** Это runtime-разрешение появилось на API 33. На старых системах доступность всё равно зависит от системных настроек уведомлений.
23. **Что происходит при `notes://note/0`?** Парсер возвращает `Invalid`. Ноль зарезервирован для внутреннего создания новой заметки и не принимается из ссылки.
24. **Зачем нужен разрешённый список колонок?** Он ограничивает контракт двумя полями. Room выполняет фиксированный запрос независимо от внешних параметров.
25. **Почему `ProfileInstallReceiver` виден снаружи?** AndroidX предоставляет его инструментам работы с профилями. Вызов требует системного разрешения `DUMP`.
