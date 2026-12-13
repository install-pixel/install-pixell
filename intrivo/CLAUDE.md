# Intrivo (папка `intrivo`, тестова назва) — правила для роботи в будь-якому чаті

- Нова окрема програма приймання з набору Black Glass. Гілка `claude/intrivo` (робоча копія `D:\Kalc`). Основа —
  доставка з тегу `tally-delivery-0.3`; далі — новий продукт і 3D з INTAKE, коди з EdgeGlyph (`ScanForm`). Окремі
  програми (Tally, INTAKE, EdgeGlyph) лишаються самостійними. **План, рішення й порядок збірок — `docs/receiving/PLAN.md`.**
- Спілкування з користувачем — українською (загальні правила — `~/.claude/CLAUDE.md`).
- **Мови інтерфейсу: українська, польська, англійська.** Кожен текст — у `res/values*/strings.xml`. Складські слова
  не перекладаємо (Pre-advice, Delivery note, SKU, PA, HU ID, REC, VSH, Pack-config, ONEWAY, CRTN).
- **Теми — як в EdgeGlyph, один в один** (Midnight, Northern, Noir, Ivory). Файли оформлення (`Sheet`, `theme/Theme`,
  `Components`, `Switches`, `Haptics`, `SoftCaret`, `TypewriterPlate`, `Bounce`, `StatusBar`, `FrameRate`, `Glyphs`) —
  спільні; міняти лише так, щоб програми лишалися однаковими. Свої компоненти — в окремих файлах. Спільні правила —
  `THEMES.md` у гілці лаунчера.
- **Синя дія — одна на екран**: у Доставці — «Нова доставка» / «Додати преадвайс», на екрані PA — «Приймати», на екрані SKU — «Далі», на
  екрані кодів — «SKU прийнято» (обидві — в `ActionBar` поруч із «Назад»). Червона — лише незворотне.
- **Написи на кнопках** — повні, без «…» і скорочень. Перевіряти польську.
- Логіка — чистий Kotlin з тестами (`app/src/test`): `calc/` (Pallets, DeliveryStats, Shifts), `scan/AdviceParser`,
  `codes/Terminal` (коди PA / SKU / форма, групи палет).
- **Коди для термінала** (`codes/Terminal`, `ui/CodesScreen`): PA + Enter; SKU + Enter Enter (Enter — `TermSettings.enter`:
  типово CR `\r`; LF з Гліфа сканер не натискав; «Перевірка сканера» в Налаштуваннях — `ui/ScannerTest.kt`); форма
  `qty e ↓ Locn ↓ Type ↓ ↓ ↓ день ↓ "MM " ↓ рік ↓ SKU+P` — хвостові порожні поля зі стрілками відкидаються.
  Стрілка `ESC [ B` або `ESC O B` (Налаштування). Лічильник — дотик / свайп / гучність (`VolumeKeys`, MainActivity).
- **Приймання на екрані SKU**: «Розкласти» (контейнер) або «Уже на палетах» (групи «палет × по скільки»);
  кожен прийом — запис `Receipt` (час, шт, палет, `cart` = вузик CRTN); `AdviceLine.received` накопичується, рядок
  `done`, коли прийнято все. Підсумок доставки й зміни (`Deliveries.summary` / `shiftFact`) рахуються з `Receipt`.
- **Головний екран** — список доставок (`ui/HomePage.kt`); вибрана — `DeliveryViewModel.select(id)`. Фото, де не
  знайдено таблицю преадвайсу, — `Advice.kind = 1` («Інші фото»); що з них прочитано (наклейки палет, деліверки,
  TAG — `scan/DocParser`) — `DocLine`, звірка — `calc/Docs`. PA з документів — `Advice.fromDocs`, рядки з фото документа. Звірка рядка з
  усіма джерелами — `Docs.check` (деліверка головна, «скоріш за все», «Нема в деліверці»), схожий PA — `Docs.resolve`
  (лише якщо збігаються SKU); екран PA — `ui/AdviceScreen.kt`; «Не приїхало» — `AdviceLine.skipped` (+ `done`).
  Помічниця — `ui/Helper.kt` за HELPER.md (гілка лаунчера). Смужка внизу — `ActionBar` (`ui/Common.kt`).
- База — Room, версія 6 (`data/AppDatabase.kt`, `data/Delivery.kt`; 1→2 … 5→6 — AutoMigration). Кожна зміна схеми — нова версія з явною
  міграцією; схема — у `app/schemas`.
- Без мережі: дозволу INTERNET немає (ML Kit — вбудовані моделі).
- Збірка — GitHub Actions (`.github/workflows/intrivo.yml`), тестовий APK — реліз `intrivo-latest`
  (`https://github.com/install-pixel/install-pixell/releases/download/intrivo-latest/Intrivo.apk`). Підпис — той самий
  ключ із секретів. Локально: `JAVA_HOME=D:\AndroStudio\jbr`, `ANDROID_HOME=C:\Users\asust\AppData\Local\Android\Sdk`,
  `gradlew testDebugUnitTest lintDebug assembleDebug`; OnePlus 6 — adb `d7f50f8a`. Користувач тестує на OnePlus 13.
- Поведінку Android перевіряє користувач на телефоні; не позначати такі пункти виконаними без його звіту.
