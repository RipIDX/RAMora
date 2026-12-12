# Проверка загрузчика новостей

`NewsServiceTest` запускается на JDK 17+ с модулем `jdk.httpserver`.
В classpath нужны Android SDK `android.jar` и `net.sf.kxml:kxml2:2.3.0`.
При запуске kxml2 должен находиться раньше android.jar: методы android.jar являются заглушками для компиляции.

Компилируйте `tests/news/BrowserEngine.java`, `tests/news/AppLanguage.java`, `tests/news/NewsServiceTest.java` и `app/src/main/java/com/ramora/browser/NewsService.java` в отдельный каталог.
Тестовый `BrowserEngine` проверяет HTTP/HTTPS через `java.net.URI`, поскольку Android `Uri` на обычной JVM не выполняется.

Основной класс: `com.ramora.browser.NewsServiceTest`.
Без аргументов выполняются локальные проверки RSS/Atom, кодировки, пробелов в URL, запрещённых ссылок, невалидного документа и маршрутизации RU/FR/мировых источников.
Аргумент `--live` дополнительно загружает настоящие ленты RU и FR и требует хотя бы одну статью для каждой страны.

Эти проверки не проверяют Android-разрешения, получение геолокации или интерфейс приложения.
