# Сервер общей косметики

1. Зарегистрируйся на dash.cloudflare.com (бесплатный тариф).
2. Storage & Databases → D1 → Create database, имя `nightvisual`.
   В Console этой базы выполни команду из `schema.sql`.
3. Workers & Pages → Create → Worker, имя `nightvisual-sync` → Deploy.
4. Edit code → вставь весь `worker.js` → Deploy.
5. Settings воркера → Bindings → Add → D1 database: имя переменной `DB`, база `nightvisual`.
6. Скопируй адрес воркера, добавь `/sync` и впиши в `URL` в файле
   `src/main/java/com/nightvisual/CosmeticSync.java`. Залей на GitHub и скачай новый jar.

Сервер получает: UUID игрока, настройки косметики, случайный ключ и UUID игроков из таба.
В базе хранятся UUID, настройки, хеш ключа и время последнего сигнала.
