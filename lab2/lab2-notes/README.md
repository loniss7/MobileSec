# Лабораторная работа #2. Разрешения, компоненты и IPC

## Фиксированные идентификаторы

Их нельзя менять: по ним работают `scripts/check.sh` и клиент преподавателя.

| Что | Значение |
|---|---|
| applicationId «Заметок» | `edu.androidsec.notes` |
| applicationId клиента | `edu.androidsec.notes.client` |
| Deep link | `notes://note/<id>` |
| Authority FileProvider | `edu.androidsec.notes.files` |
| Authority провайдера заголовков | `edu.androidsec.notes.provider`, путь `/notes` |
| Signature-разрешение | `edu.androidsec.notes.permission.READ_NOTES` |
| Класс ресивера | `edu.androidsec.notes.reminder.ReminderActionReceiver` |
| Действие ресивера | `edu.androidsec.notes.action.DONE` |
| Id канала уведомлений | `reminders` |

## Состояние исходной ветки starter

Каждый пункт задания помечен в коде комментарием `TODO(ipc-N)`. В комментарии написано, что
сделать, к какому блоку лекции это относится и каким шагом чек-листа проверяется.

| TODO | Файлы | Состояние в заготовке |
|---|---|---|
| ipc-1 | `notes/src/main/AndroidManifest.xml` | закомментированный блок разрешений: нужные и ненужные; `exported` только у лаунчера |
| ipc-2 | `reminder/ReminderPermission.kt`, `photo/PhotoPicker.kt` | функции с сигнатурами и заглушками, кнопки показывают Toast «TODO(ipc-2)» |
| ipc-3 | манифест, `deeplink/NoteDeepLink.kt`, `ui/note/NoteViewModel.kt` | нет intent-filter, `parse()` ничего не разбирает, несуществующий id не обрабатывается |
| ipc-4 | `reminder/ReminderScheduler.kt`, `reminder/ReminderActionReceiver.kt` | уведомление без `PendingIntent`, пустой `onReceive`, ресивера нет в манифесте |
| ipc-5 | `share/ShareNote.kt`, `res/xml/file_paths.xml` | функция пишет файл в `cacheDir/exports/` и возвращает его; `file_paths.xml` нет; провайдера нет в манифесте |
| ipc-6 | `provider/TitlesProvider.kt`, манифест | `query()` возвращает `null`; провайдера и `<permission>` нет в манифесте |

Что уже работает и трогать не нужно: список и экран заметки, Room (три стартовые заметки с
id 1, 2, 3), канал уведомлений, копирование выбранного фото во внутреннее хранилище
(`photo/PhotoStore.kt`), запись заметки в текстовый файл (`share/NoteExporter.kt`),
модуль `:client` целиком.

### Как устроен код

Один Gradle-проект, два application-модуля, только AndroidX и Kotlin. Каждый экран — это пара
файлов в `ui/<экран>/`:

- `…ViewModel.kt` держит состояние экрана в `StateFlow` и вызывает репозиторий
  (`data/NotesRepository.kt`, под ним Room). Одноразовые события — «показать сообщение»,
  «закрыть экран» — уходят через `Channel`.
- `…Screen.kt` (Compose) рисует состояние и вызывает методы ViewModel. Системные диалоги
  (запрос разрешения, выбор фото, «Поделиться») запускаются отсюда, потому что им нужна Activity.

Зависимости собираются вручную в `di/AppContainer.kt`.

## Окружение

- Android Studio актуальной версии. Gradle-демону нужна Java 25
  (`gradle/gradle-daemon-jvm.properties`); если её нет, Gradle скачает её сам при первой
  сборке — для этого один раз нужен интернет.
- **Эмулятор**: образ **Google Play**, API 34 или новее (заготовка проверена на API 36,
  Pixel 6). Обычный образ без Play тоже подойдёт, но в нём `adb root` доступен, и часть
  проверок теряет смысл.
- В SDK Manager включите **Android SDK Command-line Tools**: оттуда берётся `apkanalyzer`
  для `scripts/check.sh`.
- Сборка: `./gradlew :notes:assembleDebug :client:assembleDebug` (Windows: `gradlew.bat`).
  AGP 9.4, Kotlin 2.4, compileSdk 37, minSdk 26.
- Фото для проверки Photo Picker на эмуляторе: закинуть любую картинку и попросить систему
  её увидеть:

  ```bash
  adb push photo.jpg /sdcard/Pictures/photo.jpg
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/photo.jpg
  ```

## Скрипт проверки

`scripts/check.sh` запускает adb-часть чек-листа. Нужны запущенный эмулятор с установленными
«Заметками», переменная `ANDROID_HOME` (или SDK в стандартном месте) и **bash** (на Windows —
Git Bash; на macOS запускайте именно `bash scripts/check.sh`, не `zsh`).

```bash
bash scripts/check.sh all
```

Отдельно: `manifest` (шаг 1), `closed` (шаг 2), `deeplink` (шаг 4), `provider` (шаг 7).
Каждая проверка печатает `PASS`/`FAIL` и сырой вывод adb под ним; код возврата 0 — все
PASS. На заготовке скрипт обязан падать по всем шагам безопасности: заглушки настоящие.

Что делает скрипт:

- `manifest` — скачивает установленный APK, печатает merged manifest через `apkanalyzer`,
  проверяет `exported` у каждого компонента, список экспортированных (допустимы
  `MainActivity`, `TitlesProvider` и компоненты, закрытые разрешением уровня `signature`, —
  они отмечаются `NOTE`), объявление ресивера, `FileProvider`, провайдера с
  signature-разрешением и список `uses-permission` (допустимо только `POST_NOTIFICATIONS`).
- `closed` — два `am broadcast` с действием «Готово»: явный на ресивер и в пакет приложения.
  Ресивер не должен среагировать: в logcat не должно появиться ни одной строки с тегом
  `ReminderActionReceiver`. Затем `content read` на URI FileProvider (должен быть
  `Permission Denial`).
- `deeplink` — `am start -d notes://note/{1,999999,abc,}`; после каждого смотрит logcat на
  `FATAL EXCEPTION`. Если ваш intent-filter строже и ссылки с `abc` или пустым id вообще не
  открываются (`unable to resolve Intent`), это тоже PASS; для `1` и `999999` — FAIL.
- `provider` — `content query`, `content insert`, `content delete`; все должны быть отклонены.

Подсказка к шагу 1: merged manifest — это не ваш `AndroidManifest.xml`, а его слияние с
манифестами библиотек. Посмотрите его в Android Studio (вкладка *Merged Manifest*) или
выводом `check.sh manifest`: библиотеки добавляют свои компоненты, и среди них может быть
экспортированный. Для каждого такого компонента разберитесь, кто может его вызвать. Если он
закрыт разрешением уровня `signature`, это не дыра, и скрипт его пропустит с пометкой `NOTE`.
Если компонент приложению не нужен, его можно убрать из итогового манифеста через
`tools:node="remove"`; на защите будьте готовы объяснить, зачем.

## Клиент с другим ключом

По умолчанию оба модуля подписываются debug-ключом Android Studio
(`~/.android/debug.keystore`), поэтому у вас клиент видит заголовки. Преподаватель соберёт
тот же модуль своим ключом и должен увидеть `SecurityException`. Проверьте это сами:

```bash
keytool -genkeypair -keystore other.jks -storepass other123 -keypass other123 -alias other -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Other, O=Test, C=RU"
./gradlew :client:assembleDebug -Psigning.storeFile=/абсолютный/путь/other.jks -Psigning.storePassword=other123 -Psigning.keyAlias=other -Psigning.keyPassword=other123
adb uninstall edu.androidsec.notes.client
adb install client/build/outputs/apk/debug/client-debug.apk
```

Вместо `-P` можно положить те же четыре параметра в `client/signing.properties`
(файл в `.gitignore`). Удалять установленный клиент перед установкой обязательно: подпись
изменилась, а обновление поверх старой подписи система не разрешает. Чтобы вернуть
debug-подпись — собрать без параметров и снова `uninstall` + `install`.

## Флоу работы

- Создайте свой репозиторий из ветки `starter` (fork или `git clone` + `git push` в свой
  remote) и работайте в нём. **История ветки `starter` должна сохраниться**: не пересоздавайте
  репозиторий и не схлопывайте коммиты заготовки — по истории видно, что именно сделали вы.
- Ссылку на репозиторий загрузите в Moodle до дедлайна. В README своего репозитория добавьте
  раздел с командами adb и их выводом для пунктов 3–6.
- Не коммитьте `local.properties`, ключи (`*.jks`) и `client/signing.properties`.

## Результат лабораторной работы

Подробное соответствие кода заданиям, объяснение механики и сценарий защиты находятся в [DEFENSE_REPORT.md](DEFENSE_REPORT.md).

| Задание | Что реализовано |
|---|---|
| IPC-1. Манифест | Явный экспорт компонентов. `POST_NOTIFICATIONS` — единственное запрошенное системное разрешение приложения «Заметки». |
| IPC-2. Разрешения | Запрос уведомлений по действию пользователя с объяснением и переходом в настройки после повторного отказа. Фото выбирается системным Photo Picker и копируется в приватное хранилище. |
| IPC-3. Deep link | Проверка действия, схемы, authority, пути и положительного ID в диапазоне `Long`. Заметка ищется в Room. |
| IPC-4. Уведомление | Открытие заметки и «Готово» используют явные immutable PendingIntent. Ресивер закрыт для обычных внешних вызовов. |
| IPC-5. Экспорт | Системный chooser получает `content://` из `cacheDir/exports` и право чтения одного файла. У каждой отправки свой файл. |
| IPC-6. Доверенный клиент | `TitlesProvider` возвращает `_id` и `title` через разрешение `signature`. Запись отклоняется. |

### Сборка и запуск

В PowerShell из корня проекта с настроенными Java 25 и Android SDK:

~~~powershell
.\gradlew.bat :notes:assembleDebug :client:assembleDebug
adb install -r notes/build/outputs/apk/debug/notes-debug.apk
adb install -r client/build/outputs/apk/debug/client-debug.apk
adb shell am start -n edu.androidsec.notes/.MainActivity
adb shell am start -n edu.androidsec.notes.client/.MainActivity
~~~

Результат сборки обоих APK — `BUILD SUCCESSFUL in 29s`. APK находятся в [notes/build/outputs/apk/debug](notes/build/outputs/apk/debug/) и [client/build/outputs/apk/debug](client/build/outputs/apk/debug/).

### Автоматическая проверка

Запуск из Git Bash или Bash с настроенным SDK. На Windows, если Git Bash преобразует путь APK на устройстве, можно установить `MSYS2_ARG_CONV_EXCL=/data/app/` для запуска этой команды. Скрипту доступен `apkanalyzer` в `cmdline-tools/latest/bin`.

~~~bash
bash scripts/check.sh all
~~~

Фактический результат на `emulator-5554`, Android 17 (API 37). На исходной ветке получено `PASS=5 FAIL=13` с кодом 1. Итоговый запуск вернул код 0. Ниже строки вывода итогового запуска.

~~~text
Устройство: emulator-5554, Android 17 (API 37)
PASS  у каждого компонента явно задан android:exported
    | NOTE: androidx.profileinstaller.ProfileInstallReceiver экспортирован, но закрыт android.permission.DUMP (signature|privileged|development)
PASS  POST_NOTIFICATIONS запрошено (нужно для напоминания)
PASS  am broadcast (явный и в пакет): ресивер не вызывался
PASS  content read на FileProvider отклонён
PASS  notes://note/1: открыто приложением, падения нет
PASS  notes://note/999999: открыто приложением, падения нет
PASS  notes://note/abc: открыто приложением, падения нет
PASS  notes://note/: открыто приложением, падения нет
PASS  content query от shell отклонён (SecurityException)
PASS  content insert отклонён
PASS  content delete отклонён
ИТОГО: PASS=18 FAIL=0
~~~

### IPC-3. Deep link

~~~bash
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/1"
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/999999"
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/2"
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/abc"
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/"
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/-1"
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/1/2"
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/9999999999999999999999"
adb shell am start -W -a android.intent.action.VIEW -d "notes://note/0"
~~~

В первом запуске вывод ADB содержал `Status: ok`, `LaunchState: COLD` и `Activity: edu.androidsec.notes/.MainActivity`. Остальные команды в ручном прогоне выводили `Warning: Activity not started, intent has been delivered to currently running top-most instance.`, `Status: ok` и тот же компонент. Это подтверждает доставку Intent в уже открытую Activity. Результат разбора дополнительно проверен по дереву экрана от `adb shell uiautomator dump /data/local/tmp/lab2-window.xml` и `adb shell cat /data/local/tmp/lab2-window.xml`.

| URI | Фактический видимый текст | Статус |
|---|---|---|
| `notes://note/1` | «Подготовиться к защите ЛР2» | PASS |
| `notes://note/999999` | «Заметка не найдена», без редактора | PASS |
| `notes://note/2` | «Прочитать лекцию 6» | PASS |
| `notes://note/abc` | Осталась «Прочитать лекцию 6» | PASS |
| `notes://note/` | Осталась «Прочитать лекцию 6» | PASS |
| `notes://note/-1` | Осталась «Прочитать лекцию 6» | PASS |
| `notes://note/1/2` | Осталась «Прочитать лекцию 6» | PASS |
| `notes://note/9999999999999999999999` | Осталась «Прочитать лекцию 6» | PASS |
| `notes://note/0` | Осталась «Прочитать лекцию 6» | PASS |

### IPC-4. Закрытый ресивер

~~~bash
adb shell am broadcast -n edu.androidsec.notes/.reminder.ReminderActionReceiver -a edu.androidsec.notes.action.DONE --el edu.androidsec.notes.extra.NOTE_ID 1
adb shell am broadcast -a edu.androidsec.notes.action.DONE -p edu.androidsec.notes --el edu.androidsec.notes.extra.NOTE_ID 1
adb logcat -d -s ReminderActionReceiver:I
~~~

Фактический вывод из проверки:

~~~text
Broadcasting: Intent { act=edu.androidsec.notes.action.DONE flg=0x400000 cmp=edu.androidsec.notes/.reminder.ReminderActionReceiver (has extras) }
Broadcast completed: result=0
Broadcasting: Intent { act=edu.androidsec.notes.action.DONE flg=0x400000 pkg=edu.androidsec.notes (has extras) }
Broadcast completed: result=0
<logcat: строк ReminderActionReceiver нет>
~~~

`result=0` сообщает о завершении рассылки. Отсутствие строки обработчика вместе с `exported=false` подтверждает, что обычный запрос shell не исполнил действие.

### IPC-5. Чтение экспортированного файла

В системном chooser выбран локальный тестовый получатель `Lab2 Test Reader`. Он прочитал 158 байт с заголовком и текстом заметки № 1. Открытие того же URI на запись из получателя было отклонено.

~~~text
I Lab2Verification: File read PASS content://edu.androidsec.notes.files/exports/note-1-2839581975600850980.txt bytes=158 text=Подготовиться к защите ЛР2 |  | Проверить каждую точку входа через adb: am start, am broadcast, content query.
I Lab2Verification: File write PASS SecurityException
~~~

Запрос на чтение со стороны shell к этому же файлу:

~~~bash
adb shell content read --uri content://edu.androidsec.notes.files/exports/note-1-2839581975600850980.txt
~~~

~~~text
Error while accessing provider:edu.androidsec.notes.files
java.lang.SecurityException: Permission Denial: opening provider androidx.core.content.FileProvider from (null) (pid=6055, uid=2000) that is not exported from UID 10236
~~~

Статус — PASS. Имя файла генерируется при каждом экспорте. Для повторения теста подставьте URI своей отправки.

### IPC-6. Провайдер заголовков и подпись

~~~bash
adb shell content query --uri content://edu.androidsec.notes.provider/notes
adb shell content insert --uri content://edu.androidsec.notes.provider/notes --bind title:s:hacked
adb shell content delete --uri content://edu.androidsec.notes.provider/notes
~~~

Все три команды получили отказ. Первые строки соответствующих исключений:

~~~text
java.lang.SecurityException: Permission Denial: opening provider edu.androidsec.notes.provider.TitlesProvider from (null) (pid=4207, uid=2000) requires edu.androidsec.notes.permission.READ_NOTES or edu.androidsec.notes.permission.READ_NOTES
java.lang.SecurityException: Permission Denial: opening provider edu.androidsec.notes.provider.TitlesProvider from (null) (pid=4230, uid=2000) requires edu.androidsec.notes.permission.READ_NOTES or edu.androidsec.notes.permission.READ_NOTES
java.lang.SecurityException: Permission Denial: opening provider edu.androidsec.notes.provider.TitlesProvider from (null) (pid=4243, uid=2000) requires edu.androidsec.notes.permission.READ_NOTES or edu.androidsec.notes.permission.READ_NOTES
~~~

Вывод `apksigner verify --print-certs` для основного APK, обычного APK клиента и APK клиента с отдельным тестовым ключом соответственно:

~~~text
Signer #1 certificate SHA-256 digest: 194021eb8828d997890ca8beb2bef0553a9ab278ae6b86159beebb0c6070d4aa
Signer #1 certificate SHA-256 digest: 194021eb8828d997890ca8beb2bef0553a9ab278ae6b86159beebb0c6070d4aa
Signer #1 certificate SHA-256 digest: 52416f7644a03f6690d1f8d5c57105d6fedda5657743a8317c85418063a12157
~~~

После `adb shell am start -W -n edu.androidsec.notes.client/.MainActivity` обычный клиент показал:

~~~text
Разрешение READ_NOTES: выдано
Подпись совпадает с «Заметками»
Заголовки заметок
1. Подготовиться к защите ЛР2
2. Прочитать лекцию 6
3. Список покупок
~~~

Отдельное тестовое приложение с той же подписью получило ровно две колонки и три строки. Проверка методов записи и `call()` от этого приложения:

~~~text
I Lab2Verification: Titles read PASS columns=_id,title count=3
I Lab2Verification: Titles insert PASS UnsupportedOperationException
I Lab2Verification: Titles update PASS UnsupportedOperationException
I Lab2Verification: Titles delete PASS UnsupportedOperationException
I Lab2Verification: Titles call PASS UnsupportedOperationException
~~~

Клиент с отдельным тестовым ключом установлен и запущен той же командой `adb shell am start -W -n edu.androidsec.notes.client/.MainActivity`. Его фактический экран:

~~~text
Разрешение READ_NOTES: не выдано
Подпись НЕ совпадает с «Заметками»
Ошибка
SecurityException: Permission Denial: opening provider edu.androidsec.notes.provider.TitlesProvider from ProcessRecord{fa5ad45 7214:edu.androidsec.notes.client/u0a239} (pid=7214, uid=10239) requires edu.androidsec.notes.permission.READ_NOTES or edu.androidsec.notes.permission.READ_NOTES
~~~

Статус — PASS. Обычный APK клиента после теста восстановлен на эмуляторе и снова показал три заголовка.

### Дополнительные ручные проверки

**IPC-2 — PASS.** До нажатия «Напомнить» системного запроса не было. После нажатия и подтверждения объяснения появился `Allow Заметки to send you notifications?`. После первого отказа редактор продолжил работу. После второго отказа приложение показало «Уведомления отключены» и «Открыть настройки». В настройках переключатель `All Заметки notifications` выдал разрешение. После возврата исходное напоминание появилось.

~~~bash
adb shell dumpsys package edu.androidsec.notes
adb shell dumpsys notification --noredact
~~~

~~~text
android.permission.POST_NOTIFICATIONS: granted=false, flags=[ USER_SET|USER_SENSITIVE_WHEN_GRANTED|USER_SENSITIVE_WHEN_DENIED]
android.permission.POST_NOTIFICATIONS: granted=false, flags=[ USER_SET|USER_FIXED|USER_SENSITIVE_WHEN_GRANTED|USER_SENSITIVE_WHEN_DENIED]
android.permission.POST_NOTIFICATIONS: granted=true, flags=[ USER_SET|USER_SENSITIVE_WHEN_GRANTED|USER_SENSITIVE_WHEN_DENIED]
android.title=String (Напоминание)
android.text=String (Подготовиться к защите ЛР2)
~~~

Photo Picker показал `Заметки will only have access to the photos you select`. После выбора тестового фото экран показал «Фото, прикреплённое к заметке». Отмена следующего выбора оставила вложение. Приватный файл подтверждён командой:

~~~bash
adb shell run-as edu.androidsec.notes ls -l files/photos
~~~

~~~text
total 16
-rw------- 1 u0_a236 u0_a236 9353 2026-12-02 15:06 8b5fa74b-f255-47aa-872e-f4c44d2e2c5d.jpg
~~~

**IPC-4 — PASS.** В шторке появились уведомления для заметок № 1 и № 2. После «Готово» для № 2 в `dumpsys notification --noredact` осталась активная запись заметки № 1. Нажатие на её уведомление открыло «Подготовиться к защите ЛР2». Вывод `adb logcat -d -s ReminderActionReceiver:I`:

~~~text
12-02 15:05:40.668  5072  5072 I ReminderActionReceiver: DONE received for note 2
~~~

**IPC-5 — PASS.** Дополнительная инструментальная проверка вызвала `FileProvider.getUriForFile()` из контекста «Заметок» для пути в `filesDir`. Провайдер отказался создавать URI.

~~~text
INSTRUMENTATION_RESULT: result=PASS Failed to find configured root that contains /data/data/edu.androidsec.notes/files/scope-check.txt
INSTRUMENTATION_CODE: -1
~~~

**IPC-2 — PASS.** Инструментальная проверка `PhotoStore` передала недоступный `content://` URI. Копирование вернуло ошибку открытия, в приватном каталоге остался один исходный файл.

~~~text
INSTRUMENTATION_RESULT: result=PASS FileNotFoundException, private photos before=1 after=1
INSTRUMENTATION_CODE: -1
~~~

**NOT TESTED.** Показ сообщения при ошибке фото в интерфейсе и запуск на Android ниже API 33. На тестовом AVD установлена API 37. Напоминания реализованы таймером процесса и зависят от того, жив ли процесс приложения.
