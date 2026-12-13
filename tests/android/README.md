# Проверки Android-компонентов

`TransferInstrumentation` — отдельный тестовый APK с `targetPackage=com.ramora.browser`, подписываемый тем же debug-ключом, что и приложение. Запускайте только на тестовом эмуляторе: тест останавливает приложение, создаёт тестовые загрузки/PDF и изменяет разрешение для домена `permission.test`.

Сборка тестового APK: Java 17 → D8 (`min-api 26`), `aapt2 link` с манифестом из этой папки и Android SDK `android.jar`, затем добавить `classes.dex` в APK и подписать через `apksigner`.

После установки приложения и тестового APK:

```sh
adb shell am force-stop com.ramora.browser
adb shell am instrument -w -r com.ramora.browser.check/com.ramora.check.TransferInstrumentation
```

Успех: четыре строки `PASS` и `INSTRUMENTATION_CODE: -1`.

Проверяются:

- foreground service, точные байты файла, чтение/MIME через content provider и запрет записи;
- отмена и очистка частичного файла, затем немедленный запуск следующего переноса;
- сохранение PDF-потока и отрисовка PDF в нативном просмотрщике;
- отдельные origin, сохранение обычных правил и отсутствие сохранения приватных правил разрешений.

PDF в тесте — небольшой синтетический документ. Тест **не проверяет** `GeckoSession.saveAsPdf()`, получение загрузки через `onExternalResponse`, настоящий доступ к камере/микрофону, системный экспорт в DocumentsUI или весь интерфейс браузера.
