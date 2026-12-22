# Night Visual — Fabric 1.21.11

## Сборка на своём ПК (Windows)
1. Установи JDK 25 (adoptium.net), при установке включи "Set JAVA_HOME".
2. Распакуй архив, открой папку, в адресной строке напиши cmd и нажми Enter.
3. Выполни: gradlew.bat build   (первый раз долго: скачивается Minecraft).
4. Возьми build/libs/nightvisual-1.0.0.jar.
(Linux/macOS: chmod +x gradlew && ./gradlew build)

## Установка
Fabric Loader для 1.21.11 + Fabric API + nightvisual-1.0.0.jar в папку mods.

## Управление
Правый Shift — ClickGUI (ЛКМ вкл/выкл, ПКМ настройки). F5 — увидеть шляпу. Название ватермарки ("name"),
цвет и все настройки — в config/nightvisual.json
(меняй при закрытой игре).

## Где что в коде (src/main/java/com/nightvisual)
Hud.java — HUD и прицел; Effects.java — частицы, прыжки, трейл;
WorldVisuals.java — шляпа, круги, обводка; ClickGui.java — меню;
mixin/ — положение рук.
