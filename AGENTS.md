# Receiptify (Android): guide for AI agents

Read this first. It explains what the app does, where everything is, and what must not break. It is written for any AI agent. If the code and this file disagree, the code is right: fix this file in the same change.

## In short

- **What:** point the camera at a shelf price tag, and the name and price go onto a running receipt, so shoppers know the total before the counter. 48 countries, promos, budgets, spending history.
- **Stack:** Kotlin, Jetpack Compose, CameraX, Google ML Kit (text and barcodes), Tesseract (Thai, Arabic, Cyrillic). One Gradle module, `:app`. Data is JSON files, with no database.
- **Id and version:** `com.receiptify.app`; `versionCode` and `versionName` are in `app/build.gradle.kts`.
- **Look:** shares its style with Barya (`../barya-main`). Some interface code is adapted from it.
- **License:** GPL-3.0. Keep the "Adapted from" comments.

## Find code fast

This project is mapped by CodeGraph (`.codegraph/`). Use it before searching or reading whole files:

- As a tool: `codegraph_explore` with a symbol or a question.
- In a shell: `~/.local/bin/codegraph explore "TagReader.read"`.

If neither works, use the tables below and normal search.

## Commands

Needs JDK 21 and the Android SDK. `local.properties` says where the SDK is.

```bash
./gradlew testDebugUnitTest     # rules and real screens, run on the computer (Robolectric)
./gradlew assembleDebug
./gradlew assembleRelease       # the real app, shrunk by R8
./gradlew assembleReplay        # developer tool: reads saved photos with the scanner's own code
```

One test class: `./gradlew testDebugUnitTest --tests '*TagReaderTest'`. Use the **class** name, not the file name: some test files hold several classes.

The debug build installs beside the real app as `com.receiptify.app.debug`, with its own receipts. Never uninstall the real app: that erases the user's receipts.

Release signing reads `keystore.properties` (not in Git). Never print, copy or commit it or the key.

## How it fits together

```
Screens (Compose)  ->  AppViewModel  ->  Store  ->  JSON files and JPEGs in the app's private folder
                            ^
Camera -> TagAnalyzer -> FrameReader -> TagReader -> ReadingTracker -> ScannerScreen
```

**How one tag is read:**

1. `CameraRig` runs the camera, and `TagAnalyzer` takes the frames it can keep up with.
2. `FrameReader` turns one picture into a result. It straightens a leaning tag, turns one that's on its side or upside down, and brightens a dark one. On a long tag with small print (clothes) it enlarges just the tag and reads the name again.
3. `TextReader` finds the text: ML Kit on every frame, slow Tesseract only for names it can't read.
4. `TagText` (in `TagParser.kt`) decides what each number is: price, unit price, savings, old price or promo.
5. `TagReader` picks the one tag being aimed at, its price and its name. `TagShape` finds the tag's edges by colour, whatever its shape: first near the price, then as far as the paper goes. `PriceInk` finds small raised centavos.
6. `ReadingTracker` votes over several frames, so one bad frame can't put a wrong price on screen.

Steps 2 to 5 don't need the camera, so a saved photo reads just as it would live.

## Where things are

Paths are under `app/src/main/java/com/receiptify/app/`.

| To work on | Open |
| --- | --- |
| Pages, moving between them, adding a scan to the receipt | `MainActivity.kt` |
| Actions and app state | `AppViewModel.kt` |
| Receipts, items, promos and all totals | `data/Models.kt` |
| Countries, currency, amounts, weights | `data/Country.kt` |
| Saving, settings, photos | `data/Store.kt` |
| Backup and spreadsheet export | `data/Backup.kt` |
| Shortened tag words ("LNCHN MT") | `data/Names.kt` |
| The scanner's screen and buttons | `scan/ScannerScreen.kt` |
| A wrong price, name or promo | `scan/TagParser.kt`, then `scan/TagReader.kt` |
| Captured too early or too late | `scan/ReadingTracker.kt` |
| Smudged-lens note | `scan/LensCheck.kt` |
| "Buy Me a Coffee": when it asks (only in the Philippines), what it says | `data/CoffeeReminder.kt`, `data/CoffeeStore.kt`, `ui/CoffeeSheet.kt` |
| Themes / receipt designs | `ui/Theme.kt` / `ui/ReceiptStyle.kt` |
| Shared controls, sheets, animation | `ui/Components.kt`, `ui/Motion.kt`, `ui/PopoverMenu.kt` |

## Screens and features

| Screen | File in `ui/` | Purpose |
| --- | --- | --- |
| Receipts | `HomeScreen.kt` | Every receipt as paper on a table; start a new one; search and filter by date |
| One receipt | `ReceiptScreen.kt` | Items, total against budget, tax, delete with undo |
| Item | `ItemSheet.kt` | Check or type an item: price, pieces, weight, promo, photo |
| Budget | `BudgetSheet.kt` | A trip's limit, with quick amounts |
| Spending | `SpendingScreen.kt` | Totals, savings and top stores by week, month, year |
| Settings | `SettingsScreen.kt` | Country, theme, design, backup, export, erase, tips |
| Welcome | `WelcomeScreen.kt`, `LookPages.kt`, `Samples.kt` | First launch, with two sample receipts |

## Rules that must stay true

- **Money is whole hundredths in a `Long`** (`unitCents`), even in countries without cents. Never use `Double` for money.
- **Weight is grams**, and prices of loose goods are per kilo. Pounds are only for showing.
- **Totals come from `Trip` and `CartItem`.** Don't add them up again in a screen.
- **`Region.country` is shared.** It follows the open receipt, and reading and showing prices both depend on it. Tests must set it.
- **Don't add up different currencies** (`sameMoney`). "$" is many currencies; only the euro is shared.
- **Two readings possible?** Offer both (`alt`). Never guess silently.
- **Sample receipts** (`sample = true`) never count as spending.
- **Never lose data.** Files are written safely in one step, and unreadable ones are put aside, not overwritten.
- **Photos never leave the phone.** Don't add uploads or tracking.

## Recipes

**Fix a tag that reads wrong:** write a failing test with the tag's text lines in `ReadingBugsTest.kt` (or `ParserAndPromoTest.kt`) → fix `TagText` or `TagReader` → run **all** scanner tests, because a fix for one country often breaks another.

**Add a country:** a line in `Countries.all` → its price style (`comma`, `decimals`, `after`, `small`) → tests in `CountryTest` → a sample tag in `world-tags/`. A new alphabet also needs a `Script` and a reader in `TextReader`.

**Add a promo type:** `Promo` in `Models.kt` → `label`, `promoDiscount`, `piecesToUnlock` → saving and loading in `Store.kt` → finding it in `TagParser.kt` → `ItemSheet.kt` → tests.

**Add a saved field:** write and read it in `Store.kt` with a default, so older files still open.

**Release:** raise both version values → tests → `assembleRelease` → scan a real tag with that build → update the README's file name.

## Traps

- ML Kit, Tesseract and CameraX find parts of themselves by name. Keep the rules in `proguard-rules.pro` and `android.r8.strictFullModeForKeepRules=false` in `gradle.properties`, or the **release** build crashes while debug works.
- Limits measured in heights of the price suit shelf tags only. On a clothes tag the price is tiny and the name can be 20 heights away.
- A 13-digit barcode starting with 2 is a weighed-goods sticker only if its price agrees with the tag (`Scan.weighed`). Clothes shops number their goods from 2 as well.
- `world-tags/` looks like loose pictures, but tests read them. Don't delete it.
- `fake-tags/` holds made-up tags of many shapes to point the phone at. No test reads them.
- Screen tests run one process per class on purpose (`setForkEvery(1)`).
- Only 64-bit and 32-bit ARM phones are supported, so a normal PC emulator won't run it.
- The app is about 53 MB because the readers are inside it, so scanning works offline.

## Tests

Files in `app/src/test/` (`.kt`):

- `ParserAndPromoTest`: reading tags, promos and totals. Classes include `TagReaderTest`, `PromoTest`, `TotalsTest`, `WorldTagTest`.
- `ReadingBugsTest`: one test for each tag that was once read wrong.
- `LongTagTest`: tall clothes tags, tags on their side or upside down, small print, and barcodes that only look like weighed goods.
- `StabilityTest`: when to capture. Classes `CaptureTest`, `KeepingTest`, `StrayMarksTest`.
- `CountryTest`, `LensCheckTest`, `DataBugsTest` (never losing data).
- `CoffeeReminderTest`, `CoffeeSheetTest`: when the coffee pop-up asks, and its two pages.
- `ScreensTest`, `ScreenBugsTest`, `LooksTest`, `SampleReceiptsTest`: the real screens.

## Before saying it's done

1. The tests pass. If they could not run (no JDK), say so plainly.
2. Camera changes were tried on a real phone, or the user was told they weren't.
3. This file still matches the code.
4. Commit or push only when the user asks.
