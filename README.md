# Ректификация фотографий стеллажа по гомографии

Дипломная работа: автоматическое выпрямление фото полки (наклон + перспектива) так, чтобы
ценники читались внешней VLM-моделью. Математика — своя (без OpenCV), нейросетевая часть — ONNX,
целевая платформа — Android (Java).

- план работ: [docs/PLAN.md](docs/PLAN.md)
- теория: `docs/THEORY.md` (в работе), контракт ONNX: `docs/SPEC-model-io.md` (в работе)

## Что уже работает (стадия 1)

```
фото -> кромки полок (профили + RANSAC) -> точки схода -> H = A·H_∞ -> свой варп -> кадр + полосы полок
```

- детектор кромок полок и вертикалей (субпиксельные пики, RANSAC-связывание, отбраковка по покрытию);
- аффинная + метрическая ректификация по точкам схода; режимы `vp` / `directions` / `roll`;
- собственный ресемплер: обратное отображение, билинейно, префильтр против алиасинга, тайлы;
- обрезка чёрных углов (`crop=valid`), нарезка на полосы-ячейки для VLM;
- метрика качества без разметки: остаточный угол кромок (`quality.rms_deg`, `score`);
- CLI с JSON-метаданными (H, точки схода, углы), отчёт-картинка, 5 тестов;
- **1.0–1.3 с на кадр 12 Мп**, остаточный угол 0.03–0.37°.

## Быстрый старт

```bash
python -m pip install -r python/requirements.txt
cd python
python -m pytest tests -q          # 5 тестов
python tools/demo_stage1.py        # кадры + полосы + compare -> ../out/stage1
python tools/make_report.py        # отчёт-картинки (для показа) -> ../out/report
```

CLI:

```bash
cd python
python -m rectif.cli -i ../photo.jpeg -o ../out/photo_rect.jpg \
    --mode vp --crop valid --json ../out/photo_rect.json \
    --cells-dir ../out/cells --debug-dir ../out/debug
```

Ключи: `--mode vp|directions|roll`, `--crop none|valid|shelf|auto`, `--max-side`, `--cells-dir`, `--json`, `--debug-dir`.

## Ручной тест на своих фото

```bash
cd python
python tools/try_photo.py path/to/photo.jpg    # одно фото
python tools/try_photo.py ../photos      # вся папка
```

В `out/try/<имя>/` появятся: `_rectified.jpg` (результат), `_overlay.jpg` (найденные кромки, вертикали, горизонтали),
`_cells.jpg` (полосы полок), `_meta.json` (H, точки схода, углы, качество).
В консоли — таблица `rails / cells / rms / score / ok`.

Что смотреть:
1. в `_overlay` красные кромки должны лежать на полках (а не на товарах или тексте);
2. `ok = yes` и `rms < 1.5` — геометрия сошлась;
3. в `_cells` ценники читаются и стоят горизонтально.

Если кромок меньше двух — автоматически включается режим только поворота (и `ok = no`).
Опции: `--mode vp|directions|roll`, `--crop valid|none|shelf|auto`, `--max-side 2000`.

## Android-приложение (без нейросетей)

`app/` — простое приложение: фото из галереи -> разметка кромок полок (красные линии + зелёные
горизонтали) и выпрямленный кадр. Без интернета, без моделей.
Ядро (`app/src/`) — порт пайплайна на Java: те же кромки полок,
точка схода, гомография и варп (проверено на тех же фото: остаточный угол 0.07-0.33°, ~250 мс).

Сборка APK без Gradle (нужны только SDK build-tools и JDK):

```bash
cd app
./build_apk.sh proto   # прототип: чёрные углы видны  -> build/apk/ShelfRect.apk
./build_apk.sh crop    # с обрезкой пустых углов      -> build/apk/ShelfRect_crop.apk
adb install -r build/apk/ShelfRect.apk
adb install -r build/apk/ShelfRect_crop.apk
```

Две версии ставятся рядом (разные package: `com.example.shelfrect` и `com.example.shelfrect.crop`).

minSdk 24 (Android 7.0), targetSdk 34, подпись debug.

## Структура

```
photos/     тестовые фото (4 шт.)
app/        Android-приложение (Java, без Gradle)
  src/      MainActivity.java, ShelfRect.java, Geo.java, BuildFlags.java
  res/      layout, строки, иконка
  tools/    JavaRectTest.java — проверка того же кода на компьютере
  build_apk.sh
python/     прототип и эксперименты
  rectif/   imageops, lines, geometry, warp, pipeline, debug, io, cli
  tools/    demo_stage1.py, make_report.py, try_photo.py, make_logic.py
  tests/    test_geometry.py, test_pipeline.py
docs/       PLAN.md, m0/ (анализ эталонных пар)
out/        результаты прогонов (не в git)
```
