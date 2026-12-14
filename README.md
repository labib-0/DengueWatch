# DengueWatch Dhaka

A pure **Java 17 + Java Swing** desktop prototype built for a university Object-Oriented Programming (OOP) lab course. It connects residents, public guests, City Corporation officers, and cleaning crews around neighborhood dengue reporting, manual risk status advisories, City Corporation zone notices, and verified cleanup tracking across Dhaka.

> **Prototype Disclaimer:** All data in this application is **demonstration data** focused on **Dhaka, Bangladesh** (`8` zones, `48` neighborhoods) and is **not medical advice**. Map imagery uses **© OpenStreetMap contributors** (and optionally **© CARTO** when a key is configured).

---

## 1. Repository Structure & Tech Stack

- **Language & UI:** Java 17 (`--release 17`), Java Swing (`javax.swing`, `java.awt`), launched via `SwingUtilities.invokeLater`, layout managers only (no absolute positioning).
- **Zero External Dependencies:** Standard JDK 17 only (no Maven, no Gradle, no external JARs, no SQL database, no `module-info.java`).
- **Primary Collection:** `java.util.ArrayList` across the place tree, serialized store, ranked search, table models, and map collision avoidance.
- **Scale:** `43` Java source files (`9,457` lines total) across `7` packages + `4` map assets.

```text
DengueWatch/
├── .gitignore                   # Ignores bin/, data/, build/, map.properties, .DS_Store
├── README.md                    # Complete project documentation, demo script, schema & viva notes
├── map.properties.example       # Optional template for carto.apiKey=
├── resources/
│   ├── map_positions.properties # Normalized (0.0-1.0) coordinates for offline static map images
│   └── images/                  # Offline fallback maps: bangladesh.png, dhaka.png, mirpur.png
└── src/com/denguewatch/
    ├── Main.java                # Entry point (SwingUtilities.invokeLater)
    ├── model/                   # 19 files: Place, CompositePlace, Country, City, Zone, Block,
    │                            #   User, Resident, Officer, Cleaner, Report, CaseReport,
    │                            #   BreedingSiteReport, CleaningTask + 5 enums
    ├── service/                 # 4 files: AuthService, BlockService, ReportService, TaskService
    ├── storage/                 # 4 files: DataStore, SeedData, MapPositionStore, OsmTileClient
    ├── ui/                      # 11 files: MainFrame, LoginPanel, RegisterPanel, AreaPickerPanel,
    │                            #   MapPanel, BlockDetailsPanel, ReportFormPanel, OfficerPanel,
    │                            #   CleanerPanel, UiStyle, TableHelper
    ├── util/                    # 2 files: AppClock, Validator
    └── test/                    # 2 files: BusinessRulesTest, MapSelfTest (plain main, no JUnit)
```

---

## 2. How to Run (Terminal & Eclipse IDE on macOS)

### Command-Line Compile & Run
```bash
# 1. Compile Java 17 bytecode to bin/
javac --release 17 -d bin $(find src -name '*.java')

# 2. Run DengueWatch Dhaka desktop app
java -cp "bin:resources" com.denguewatch.Main

# 3. Run standalone automated test suites (no JUnit needed)
java -Djava.awt.headless=true -cp "bin:resources" com.denguewatch.test.BusinessRulesTest
java -cp "bin:resources" com.denguewatch.test.MapSelfTest
```
*(If `/usr/bin/javac` reports no system JDK on macOS, invoke the Eclipse-bundled JDK binaries inside `Eclipse.app/Contents/Eclipse/plugins/org.eclipse.justj.../jre/bin/`.)*

### Eclipse IDE on macOS
1. Open Eclipse → **File → Open Projects from File System…** (or create a Java 17 project and add `src/` and `resources/` as source folders).
2. Choose this `DengueWatch` folder and click **Finish**.
3. Ensure Java compiler compliance is set to **17**.
4. Right-click [Main.java](src/com/denguewatch/Main.java) → **Run As → Java Application**.
*(If upgrading from an older local build, delete `data/denguewatch.dat` before running so `SeedData` creates fresh demo data.)*

### Optional CARTO Basemap Key
Copy `map.properties.example` to `map.properties` (ignored by Git) and set `carto.apiKey=<token>`. Without `map.properties` (or if blank/rejected/offline), DengueWatch automatically uses faded OpenStreetMap tiles or offline PNGs without error caching.

---

## 3. OOP Design, Architecture & Schema

```mermaid
flowchart TD
    Main["Main (EDT)"] --> UI["ui (11 Swing classes)"]
    UI --> Svc["service (Auth, Block, Report, Task)"]
    Svc --> Model["model (19 entities & enums)"]
    Svc --> Storage["storage (DataStore, SeedData, MapPositionStore, OsmTileClient)"]
    UI --> MapStorage["OsmTileClient & MapPositionStore"]
    Model -.-> Util["util (AppClock, Validator)"]
    Svc -.-> Util
```

### OOP Pillars & `ArrayList` Summary

| Concept | Exact Classes & Methods | How It Works & Code Line |
| --- | --- | --- |
| **Encapsulation** | `Block`, `Zone`, `CleaningTask`, `User`, `Report` | Private fields with guarded domain mutations (`setStatusByOfficer`, `recordCleaningCutoff`, `markDone` 3/3 checklist check, `checkPassword`).<br>`private BlockStatus status;` *(Block.java)* |
| **Abstraction** | `abstract class Place`, `CompositePlace`, `User`, `Report` | Defines shared contracts (`getStatus()`, `getDashboardTitle()`, `getRole()`, `getRiskPoints()`, `getReportType()`).<br>`public abstract int getRiskPoints();` *(Report.java)* |
| **Inheritance** | `CompositePlace extends Place` (`Country`, `City`, `Zone`) vs leaf `Block extends Place`; `User` & `Report` hierarchies | `CompositePlace` shares child aggregation cleanly so `Block` stays a true leaf without inheriting an invalid `addChild`.<br>`public abstract class CompositePlace extends Place` *(CompositePlace.java)* |
| **Polymorphism** | `CompositePlace.getStatus()`, `BlockService.calculateScore()`, `MainFrame` role titles | Parent nodes call `child.getStatus()` on `ArrayList<Place>`; score calculation calls `report.getRiskPoints()` dynamically.<br>`score += report.getRiskPoints();` *(BlockService.java)* |
| **`ArrayList`** | `CompositePlace.children`, `DataStore` (`users`, `reports`, `blocks`, `tasks`), `BlockService`, `MapPanel` | Primary dynamic collection for tree traversal, serialized storage, ranked search, and map collision boxes.<br>`private final ArrayList<Place> children = new ArrayList<>();` *(CompositePlace.java)* |

### Persistence Schema (`data/denguewatch.dat`) & Prototype Security

- **Atomic Binary Serialization:** `DataStore` (`serialVersionUID = 4L`) serializes `rootCountry`, `users`, `reports`, `blocks`, `tasks`, `clock` (`AppClock.offsetDays`), and monotonic ID sequences (`nextUserSeq`, `nextReportSeq`, `nextTaskSeq`) into a sibling `.tmp` file first and moves it over `data/denguewatch.dat` (`ATOMIC_MOVE` + `REPLACE_EXISTING`).
- **Prototype-Level Password Security:** `User` never stores plain-text passwords. Each user gets a random 16-byte salt via `java.security.SecureRandom` and stores Base64 `passwordSalt` + `passwordHash` computed with SHA-256 (`MessageDigest`), verified in constant time using `MessageDigest.isEqual(...)`. *(This is prototype-level security for a standalone lab project with no external libraries; production deployments should use bcrypt/Argon2id and TLS/database storage.)*

---

## 4. Operational Rules & Interactive Map Engine

1. **Manual Officer Color Control (Zero Automatic Transitions):**
   - Risk colors (`GREEN`, `YELLOW`, `RED`) change **only when an Officer changes them** via `BlockService.setBlockStatus(...)` (single Area) or `BlockService.setZoneStatus(...)` (whole Zone).
   - Verifying reports updates the 14-day score (`CaseReport = 3`, `BreedingSiteReport = 1`) as decision support without auto-changing map colors; approving cleaning records `lastCleaningDoneCutoff` without auto-turning Yellow or requiring a **7-day wait**.
   - Parent `Zone`, `City`, and `Country` statuses reflect the worst area inside them (`RED > YELLOW > GREEN`).
2. **Custom City Corporation Zone Notices:** Officers send or clear custom notices on any `Zone` (or all zones) from **Officer Dashboard** (`OfficerPanel`) or directly inside **`Map`** (`Officer Controls`). All users viewing areas inside that zone see a **`City Corporation Notice (<ZoneName>)`** banner on the Area Card and preview tooltips on the map.
3. **Honest 14-Day Resident Counts:** `BlockService.getRecentVerifiedReports` returns all `VERIFIED` reports in the last `14` days (including pre-cleaning reports) for resident counts, tooltips, and `"A few reports, stay alert"` / `"No major reports"` wording, while `lastCleaningDoneCutoff` affects only the Officer's risk score (`calculateScore`).
4. **Submission Rate Limit & Guidance:** Residents can submit at most 1 `ReportType.CASE` and 1 `ReportType.BREEDING_SITE` per area every 24 hours; **`REJECTED` reports do not count** toward that cooldown. Step 2 (*"Where is the problem?"*) lists **`My current location (<AreaName>)`** first in the dropdown before all other areas, and never displays risk points to residents or guests.
5. **Cleaning Checklist Gate:** At most `1` open task (`ASSIGNED` or `DONE`) is allowed per area; cleaners must tick all `3/3` steps before marking `DONE`; officers can approve (`DONE → APPROVED`) or return (`DONE → ASSIGNED`).
6. **Fast, Calm Map (`OsmTileClient` + `MapPanel`):**
   - Loads static PNGs (`offline-map-loader`), cached disk tiles (2-thread `basemap-disk-loader`), and network tiles (6-thread `basemap-net-loader`, center-first) completely off the Swing EDT.
   - Applies fast integer-array grayscale + 42% white wash fading (`fadeCalmBasemap`) to fallback OSM tiles, scales already-cached parent (`z-1..z-4`) or child (`z+1`) memory tiles immediately instead of showing blank gray squares, coalesces repaints with a 20 ms `Timer`, clamps zoom `[7, 15]` and Bangladesh pan bounds, and avoids overlapping labels/tooltips.

---

## 5. Demo Logins & 5-Minute Walkthrough

Initial seed (`SeedData`, timestamped relative to creation) includes **`48` Dhaka areas**, **`11` users** (password `1234`), **`40` reports** (`4` pending, `35` verified, `1` rejected), **`5` tasks**, and `2` sample custom zone notices (`Mirpur`, `Dhanmondi`):

| Role | Username | Password | Notes |
| --- | --- | --- | --- |
| **Guest** | *(Continue as guest)* | — | Read-only map, live search, notices, tips, 5 nearest High-risk areas |
| **Resident (Main)** | `resident` | `1234` | Nadia Rahman — "My Area" set to `Mirpur-10` (`RED`, awaiting cleaner) |
| **Residents (Extra)** | `arif`, `farhana`, `mahmud`, `sadia`, `tanvir`, `nusrat`, `imran` | `1234` | Community residents across Dhaka zones |
| **Officer** | `officer` | `1234` | Tariq Mahmud (`City Corporation Officer`) — verifies/rejects, changes Area/Zone colors & sends notices anywhere, manages cleanups, advances clock / resets demo |
| **Cleaner** | `cleaner` / `cleaner2` | `1234` | Kamal Hossain (`Team Alpha`, `ASSIGNED` task on `Rampura`) / Rafiqul Islam (`Team Beta`) |

### Presentation Demo Flow
1. **Resident Experience (`resident` / `1234`):** View `Mirpur-10` (`! HIGH RISK`, `City Corporation Notice (Mirpur)`, `"Waiting for a cleaner"`), test live `Search your area`, click **REPORT A PROBLEM** → pick type → Step 2 shows **`My current location (Mirpur-10)`** first → send description → check **My reports**.
2. **Officer Control (`officer` / `1234`):** Verify pending reports (check updated score), test **Zone / Area Color Control** (`Area (Block)` or `Whole Zone`) and **Custom Message Zone** directly in Dashboard **or** on the **Map** card (`Officer Controls`), approve `Dhanmondi-27` (`DONE` task) and immediately turn it `GREEN` with no 7-day wait, and assign `Kamal Hossain` to `Mirpur-10`.
3. **Cleaner (`cleaner` / `1234`) & Reset:** Tick `3/3` checklist items, **Mark Task Done**, log back in as `officer`, approve, update color directly, and click **Reset demo data** to restore initial state (`+0` clock).

---

## 6. Viva Notes: 10 Questions & Honest Answers

1. **How could someone send a fake report?**
   *Honest limit:* Any logged-in resident can submit text (no NID check, photo upload, or CAPTCHA), so new submissions stay `PENDING` until an Officer verifies them, backed by a 24h per-type per-area limit.
2. **How are dengue cases actually verified?**
   *Honest limit:* Verification is manual by the Officer reading caller details and descriptions; production public-health apps would integrate hospital NS1/IgM lab systems or field inspectors.
3. **Why single-computer serialized storage (`data/denguewatch.dat`)?**
   No external database is allowed in this lab assignment, so `DataStore` serializes `ArrayList` collections atomically. *Honest limit:* Runs on one PC at a time, and schema changes require deleting old `.dat` files.
4. **Is this real Dhaka outbreak data?**
   No; all `40` seeded reports are demo data relative to startup time, and every screen displays *"Prototype: demo data, not medical advice."*
5. **Why create `CompositePlace` instead of keeping `addChild` on `Place`?**
   So `Country`, `City`, and `Zone` share child management and rollup while leaf `Block` never inherits a throwing `addChild` method.
6. **Can colors flip automatically after 7 days or from reports?**
   No. There are zero automatic color changes and no 7-day wait after cleaning; only Officers change Area or Whole Zone colors anytime.
7. **Why show pre-cleaning verified cases after cleanup?**
   Honesty: cleanup sets the cut-off for the Officer's risk score, while `getRecentVerifiedReports` continues counting all verified 14-day reports (`"A few reports, stay alert"` when `> 0`).
8. **Why don't rejected reports trigger the 24-hour cooldown?**
   `ReportService.canResidentSubmit` skips `REJECTED` items so honest residents can fix mistakes and resubmit immediately.
9. **How are passwords stored safely without external libraries?**
   `User` salts passwords with 16-byte `SecureRandom` and hashes with SHA-256 (`MessageDigest.isEqual`), noted honestly as prototype-level security.
10. **What happens to the map when offline or without a CARTO key?**
    `OsmTileClient` automatically uses faded OpenStreetMap tiles without a CARTO key and switches to pre-faded offline PNGs (`bangladesh.png`, `dhaka.png`, `mirpur.png`) when disconnected.

---

## 7. Automated Verification Summary

- **`BusinessRulesTest`:** `31 / 31` checks `PASS` (`ALL BUSINESS RULES PASSED`) against isolated temp `DataStore` files (manual colors, zero auto transitions, no 7-day wait, zone notices, honest counts, 24h cooldowns, `CompositePlace` vs `Block`, salted SHA-256, atomic `.tmp` save, reset demo data).
- **`MapSelfTest`:** `37 / 37` checks `PASS` (`ALL MAP SELF-TESTS PASSED`) covering fallback keys, `HTTP 403` mock rejection, grayscale contrast fading (`tone=173`), projection accuracy, non-overlapping labels, margins at `1100×720` & `1440×900`, zoom `15` cap, pan clamping, and rendered PNG checks.
