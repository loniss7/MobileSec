## Исходное задание

В рамках этого задания вам предстоит добавить флоу аутентификации в приложение. Вы можете использовать любой готовый подход: Firebase, Supabase, etc.

**Подготовка**

1. Возьмите за основу [базовое приложение](https://github.com/FirebaseExtended/make-it-so-android/tree/main/v2).
2. Создайте свой проект Firebase, включите провайдеры Email/Password и Google, добавьте SHA-1 отладочного ключа.
3. Используйте эмулятор или устройство с Google Play и добавленным Google-аккаунтом.

**Что нужно сделать**

1. Сделать регистрацию и вход через почту/пароль (реализовано по умолчанию в базовом коде для Firebase).
2. Сохранение пароля через [Credential Manager](https://developer.android.com/identity/credential-manager):
   - после регистрации приложение предлагает сохранить пароль в менеджере паролей;
   - на экране входа сохранённая учётная запись предлагается системным диалогом;
   - само приложение пароль нигде не хранит.
3. Вход через Google через Credential Manager:
   - полученный ID-токен передаётся в Firebase Auth;
   - сохранённый пароль и Google-аккаунт предлагаются в одном системном диалоге;
4. Реализовать экран профиля с отображением данных аутентифицированного пользователя:
   - способ входа (почта/гугл/etc.)
   - информация об аккаунте: сама почта, имя аккаунта для авторизацииб etc.
5. В приложении должна быть реализована защищённая зона (главный экран TODO-шек, к примеру), доступная только аутентифицированному пользователю
   - без входа не должна открываться, в том числе после перезапуска приложения
   - данные одного пользователя недоступны другому, и это проверяет сервер (правила доступа в Firestore, RLS в Supabase), а не только клиент.
6. Должна быть возможность выхода из аккаунта: сессия завершается, кнопка «назад» не возвращает в защищённую зону

**Бонусное задание [`+4 балла`].** В качестве метода аутентификации используйте [Passkeys](https://developers.google.com/identity/passkeys#how-do-passkeys-work). Обратите внимание, чтобы Credential Manager завёлся с Passkeys, необходим веб-сайт, имплементирующий Digital Asset Links. В кодлабах выше предлагается 2 варианта: мокать ответы такого сервера, либо использовать сервис Glitch. Можно придумать что-то своё. Выбирайте на свой вкус.

# Make it So. Лабораторная работа по аутентификации Android

Приложение использует Firebase Authentication для Email/Password и Google, Android Credential Manager для системного выбора учётных данных и Cloud Firestore для задач. Исходная версия приложения — [Make it So v2](https://github.com/FirebaseExtended/make-it-so-android/tree/main/v2).

## 1. Окружение

- Откройте каталог `make-it-so-android/v2` в Android Studio Ladybug 2024.2.1 или более новой версии с поддержкой AGP 8.7.
- В Android Studio выберите JDK 17 в **Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK**. Для запуска из PowerShell укажите ту же установку в `JAVA_HOME`.
- Установите Android SDK Platform 34 и Android SDK Platform-Tools. Проект использует Gradle Wrapper 8.9, Kotlin 2.0.21, `compileSdk` 34 и `minSdk` 23. Для демонстрации используйте Android 14 или новее с рабочими Google Play Services.
- Для тестов правил установите Node.js 20 или новее и Firebase CLI. Для актуального Firestore Emulator используйте JDK 21, переключая `JAVA_HOME` в отдельном терминале.

[Совместимость AGP 8.7](https://developer.android.com/build/releases/agp-8-7-0-release-notes) · [Firebase Emulator Suite](https://firebase.google.com/docs/emulator-suite/install_and_configure)

## 2. Проект Firebase

1. Откройте [Firebase Console](https://console.firebase.google.com/) и создайте отдельный проект для лабораторной. Для обязательных сценариев используйте план Spark в пределах его бесплатных квот.
2. Добавьте приложение **Android**. В поле **Android package name** укажите `com.google.firebase.example.makeitso`.
3. В **Authentication → Sign-in method** включите **Email/Password**.
4. Там же включите **Google**, укажите адрес поддержки проекта и сохраните настройки. Убедитесь, что **Anonymous** отключён.
5. Из каталога `v2` запустите в PowerShell:

   ```powershell
   .\gradlew.bat :app:signingReport
   ```

6. В выводе для `Project :app` найдите `Variant: debug`. Скопируйте значения `SHA1` и `SHA-256`. Добавьте оба в **Project settings → General → Your apps → Android app → SHA certificate fingerprints**. Если APK подписан другим ключом, добавьте отпечатки его сертификата.
7. После включения Google, добавления сертификатов и настройки OAuth скачайте свежий `google-services.json` в карточке Android-приложения. Поместите его в `v2/app/google-services.json`. Повторно скачайте файл при изменении нужной приложению OAuth-конфигурации.
8. В JSON найдите запись `client` с подходящим `client_info.android_client_info.package_name`. В её массиве `oauth_client` должна быть запись `client_type: 3`. Это Web OAuth Client ID. Google Services Gradle Plugin формирует из неё ресурс `R.string.default_web_client_id`. В Android Studio выберите **Sync Project with Gradle Files**.

[Подключение Firebase](https://firebase.google.com/docs/android/setup) · [Google Authentication](https://firebase.google.com/docs/auth/android/google-signin) · [Ресурсы Google Services Gradle Plugin](https://firebase.google.com/docs/android/google-services-plugin-and-file)

## 3. Firestore и правила

1. В Firebase Console откройте **Firestore Database → Create database**, выберите базу `(default)` и подходящий регион. Выберите **Production mode**.
2. На вкладке **Rules** вставьте содержимое [firestore.rules](firestore.rules) и нажмите **Publish**. Для публикации из каталога `v2` можно вместо этого использовать Firebase CLI с явно выбранным ID своего проекта:

   ```powershell
   firebase login
   firebase deploy --only "firestore:rules,firestore:indexes" --project YOUR_FIREBASE_PROJECT_ID
   ```

3. Основному TODO-запросу с фильтром `ownerId` хватает стандартного индекса по одному полю. Для дополнительного запроса коллекции `todolist` с сортировкой по `createdAt` предусмотрен составной индекс `userId ASC, createdAt DESC` в [firestore.indexes.json](firestore.indexes.json). При публикации через консоль такой индекс можно добавить на вкладке **Indexes**.
4. Для проверки правил запустите из `v2`:

   ```powershell
   npm.cmd ci --prefix rules-tests
   npx.cmd firebase-tools@15.36.0 emulators:exec --only firestore --project demo-make-it-so-lab "npm.cmd --prefix rules-tests test"
   ```

   Тесты обращаются к локальному Firestore Emulator и проверяют разрешённые операции владельца и серверный отказ для другого UID, гостя и анонимного пользователя. Тестовые документы создаются и очищаются в локальном проекте с префиксом `demo-`.

Коллекции сохранены. У задач в `todoitems` владелец записан в `ownerId`, у заготовки множественных списков в `todolist` — в `userId`. Правила требуют совпадения с Firebase UID и запрещают менять владельца. Старые документы, принадлежащие анонимным UID, остаются в базе под прежним владельцем. Автоматический перенос этих документов не предусмотрен.

[Условия правил Firestore](https://firebase.google.com/docs/firestore/security/rules-conditions) · [Запросы и правила](https://firebase.google.com/docs/firestore/security/rules-query) · [Тесты в эмуляторе](https://firebase.google.com/docs/firestore/security/test-rules-emulator)

## 4. Сборка и запуск

В PowerShell из каталога `v2`:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

### Физическое устройство

1. В настройках телефона откройте сведения об устройстве и нажмите **Номер сборки** семь раз. В параметрах разработчика включите **USB-отладку**.
2. Подключите телефон кабелем для передачи данных, разблокируйте его и подтвердите запрос на USB-отладку.
3. Выполните `adb devices`. Рядом с серийным номером должен быть статус `device`. При `unauthorized` проверьте запрос на телефоне. Если команда отсутствует в PATH, запустите `adb.exe` из `platform-tools` Android SDK.
4. Выберите телефон в списке устройств Android Studio и нажмите **Run** для конфигурации `app`.

[Запуск Android-приложения на устройстве](https://developer.android.com/studio/run/device)

### Эмулятор

1. В **Tools → Device Manager** создайте виртуальный Pixel с образом **Google Play** для API 34 или новее.
2. Запустите AVD. Образ Google Play позволяет использовать Google Play Services и добавить обычный Google-аккаунт для проверки системного диалога.
3. Войдите в Google-аккаунт. В настройках Android найдите раздел **Passwords, passkeys & accounts** или аналогичный и выберите Google Password Manager в качестве поставщика учётных данных. Названия пунктов зависят от версии Android.
4. Выберите AVD в Android Studio и нажмите **Run**. Для демонстрации с двумя разными UID используйте Google-аккаунт с адресом, отличным от адреса Email/Password.

[Создание AVD](https://developer.android.com/studio/run/managing-avds) · [Android Credential Manager](https://developer.android.com/identity/credential-manager)

Приложение использует учётные данные, сохранённые системным менеджером для этого APK. Если потребуется делиться паролями с собственным сайтом, опубликуйте корректный `/.well-known/assetlinks.json` на HTTPS-домене и объявите `asset_statements` в манифесте. В текущей сборке Android Lint пропускает проверку связи с сайтом, поскольку у приложения нет связанного домена. [Digital Asset Links для обмена учётными данными](https://developers.google.com/identity/credential-sharing/set-up)

## 5. Сценарий защиты

1. Запустите приложение без активной сессии и покажите экран входа.
2. Зарегистрируйтесь через Email/Password и подтвердите сохранение пароля в системном диалоге. Отдельно повторите сценарий с другим адресом и отклоните сохранение. В обоих случаях должен открыться TODO.
3. Создайте несколько задач, измените одну и удалите другую. Откройте профиль и покажите UID, способ входа, провайдеры и статус подтверждения почты.
4. Выйдите из аккаунта. Системная кнопка **Назад** не должна возвращать к задачам или профилю.
5. Откройте **Use a saved password or Google account**. Покажите варианты одного системного диалога при наличии сохранённого пароля и Google-аккаунта. Проверьте отмену и повторно войдите сохранённым паролем.
6. Выйдите и войдите через Google-аккаунт с другим адресом. Сравните UID в профиле. Задачи первого пользователя отсутствуют в списке второго.
7. Запустите тесты Firestore Emulator и покажите, что сервер отклоняет чтение, изменение и удаление чужих документов.
8. Закройте и повторно запустите приложение с действующей сессией. Повторите после выхода и убедитесь, что появляется экран входа.

## 6. Диагностика

| Симптом | Что проверить |
|---|---|
| `google-services.json is missing` | Файл лежит именно в `v2/app` и назван `google-services.json`. |
| `default_web_client_id` отсутствует | Включите Google в Firebase Authentication, проверьте запись `client_type: 3`, обновите JSON, выполните Gradle Sync и пересоберите APK. |
| Google-вход не проходит | Сверьте package name, SHA-1/SHA-256 фактического APK, Web Client ID, настройки OAuth и доступность сети. Если Google использует режим тестирования, проверьте список разрешённых тестовых аккаунтов. |
| Нет сохранённого пароля | Проверьте активного поставщика учётных данных, аккаунт, в котором был сохранён пароль, и совпадение подписи приложения. Повторите регистрацию и подтвердите сохранение. |
| `NoCredentialException` | На устройстве нет подходящих учётных данных или они недоступны выбранному поставщику. Используйте ручной вход либо добавьте Google-аккаунт и проверьте поставщика паролей. |
| `PERMISSION_DENIED` | Сверьте Firebase-проект, опубликованные правила, UID, поле владельца и условие `whereEqualTo("ownerId", uid)`. Прогоните локальные тесты правил отдельно. |
| Google Play Services отсутствуют | Используйте эмулятор с образом Google Play или физическое устройство с Google Play Services. |
| Ошибка Gradle, JDK или SDK | Проверьте `gradlew.bat --version`, JDK 17, SDK Platform 34, путь к SDK и запуск из корня `v2`. |

## 7. Архитектура

- `AuthRemoteDataSource` и `AuthRepository` используют Firebase для операций входа и потока сессии. `AuthStateViewModel` координирует загрузку, вход, регистрацию и выход.
- `CredentialManagerService` работает с системным UI. Пароли в полях Compose хранятся только в памяти и освобождаются при отправке. Пароль, выбранный системным диалогом, передаётся непосредственно в Firebase Authentication. Токены и необработанные исключения аутентификации не отправляются в журналы.
- `MainActivity` создаёт гостевой или защищённый граф по состоянию Firebase. Защищённый граф привязан к UID, его ViewModel очищаются при уничтожении графа. Запрос задач ограничен UID, подписка закрывается при выходе, а граф для нового пользователя начинает с пустого списка.
- `ProfileViewModel` использует `FirebaseAuth.currentUser`, `providerData` и `signInProvider` из результата чтения ID Token.
- Операции сохранения, удаления, изменения приоритета, флага и статуса выполнения задач остаются в существующих экранах TODO.

## 8. План Passkeys

1. Выбрать HTTPS-домен и согласовать RP ID. Опубликовать на домене `/.well-known/assetlinks.json` с package name и SHA-256 каждого разрешённого сертификата подписи.
2. Реализовать серверные операции регистрации и входа на проверенной библиотеке WebAuthn. Сервер выдаёт одноразовый challenge с ограниченным сроком действия. Для регистрации сервер проверяет challenge, origin, RP ID, пользовательскую проверку и результат регистрации, затем хранит публичный ключ и идентификатор credential рядом с Firebase UID.
3. В Android вызвать Credential Manager с `CreatePublicKeyCredentialRequest` при регистрации и `GetPublicKeyCredentialOption` при входе. При входе сервер проверяет challenge, origin, RP ID hash, подпись, флаги проверки пользователя и при необходимости счётчик. Для выпуска сессии сервер сопоставляет credential с UID.
4. После успешной проверки сервер выдаёт Firebase Custom Token для найденного UID. Android передаёт его в `signInWithCustomToken()`. Для добавления и отзыва Passkey использовать подтверждённую сессию владельца.
5. Для локальной разработки подойдёт Node.js с библиотекой WebAuthn. Для сквозного запуска нужны доступный HTTPS-домен, хостинг сервера и база публичных ключей. Стоимость зависит от выбранного домена, провайдера и квот. Реализация и подключение хостинга требуют отдельного согласования.

[Passkeys на Android](https://developer.android.com/identity/passkeys) · [Firebase Custom Authentication](https://firebase.google.com/docs/auth/android/custom-auth)
