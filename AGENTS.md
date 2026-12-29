# Правила проекта «Планер»

## Язык и ограничения

- Отвечай пользователю по-русски.
- Только Java и XML Views: без Kotlin, Compose и Flutter.
- Не коммитить `keystore/`, `keystore.properties`, `local.properties`, `artifacts/*.apk` и сборочные каталоги.
- База шифруется SQLCipher; при изменении сущностей Room поднимай версию и пиши миграцию, сохраняющую данные.

## Публикация версии

После каждого завершённого исправления, которое меняет приложение, версия публикуется, а не только коммитится.

1. Подними `versionCode` и `versionName` в `app/build.gradle`.
2. Собери `assembleRelease`.
3. Положи SHA-256 release APK в `update.json`; поля `versionCode`, `versionName`, `apkUrl` и `tag` должны указывать на новый GitHub Release.
4. Сделай коммит и запушь `main`. Тег `v<versionName>` тоже пушь.
5. Создай GitHub Release с тегом `v<versionName>` и прикрепи asset `Planer-release.apk`.
6. Проверь, что `update.json` в `main` читается, а release asset доступен по ссылке.

Репозиторий: `https://github.com/Artem389/Planer`. Ветка: `main`. GitHub-логин и доступ к API берутся из сохранённых git-учётных данных; токен в файлы и сообщения не записывать.

Не пушить, если в индекс попали ключи, пароли или локальные пути. Перед коммитом смотреть `git status`.
