# DengueWatch Dhaka

![Java 17](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Java Swing](https://img.shields.io/badge/UI-Java%20Swing-007396)
![Zero Dependencies](https://img.shields.io/badge/Dependencies-None%20(JDK%20Only)-2E7D32)
![Tests Verified](https://img.shields.io/badge/Tests-68%20Verified%20(31%20Rules%20%2B%2037%20Map)-1565C0)

A pure Java 17 and Java Swing desktop prototype built for a university Object-Oriented Programming (OOP) lab course. It connects Dhaka residents, guests, City Corporation officers, and cleaning crews around neighborhood dengue reporting, manual area/zone risk status control, City Corporation zone notices, and verified cleanup tracking.

> [!NOTE]
> **Prototype Disclaimer & Attribution:** All accounts, reports, cleaning records, and risk colors are demonstration data covering **Dhaka, Bangladesh** (`8` zones, `48` neighborhoods) and are **not medical advice**. Basemap tiles and static map imagery credit **© OpenStreetMap contributors** (and **© CARTO** when an optional CARTO key is configured).

## Table of Contents

- [Role Overview](#role-overview)
- [Getting Started (Eclipse IDE & Terminal)](#getting-started-eclipse-ide--terminal)
- [Repository Architecture](#repository-architecture)
- [OOP Design & `ArrayList` Usage](#oop-design--arraylist-usage)
- [Persistence, Security & Operational Rules](#persistence-security--operational-rules)
- [Interactive Map & Basemap Pipeline](#interactive-map--basemap-pipeline)
- [Demo Logins & 5-Minute Walkthrough](#demo-logins--5-minute-walkthrough)
- [Viva Notes (10 Questions & Honest Limits)](#viva-notes-10-questions--honest-limits)
- [Automated Verification Summary](#automated-verification-summary)

---

## Role Overview

| Role | Access | What This Role Can Do |
| --- | --- | --- |
| **Guest** | Read-only | Pick a starting area, view map markers, read active `City Corporation Notice` banners, search neighborhoods live, check honest recent report counts, and jump to nearest high-risk areas. |
| **Resident** | Account required | Everything in Guest view, plus set `My area`, submit dengue case or standing-water breeding reports (with `My current location` listed first), and track submission status in `My reports`. |
| **Officer** | `City Corporation Officer` | Verify or reject pending reports, inspect 14-day scores, change any **Area** or **Whole Zone** color (`RED`/`YELLOW`/`GREEN`) anytime from Dashboard or Map, send/clear zone notices, assign/approve/return cleaning tasks, advance the demo clock, or reset demo data. |
| **Cleaner** | Assigned crew | View assigned neighborhood cleanups, save progress on the 3-item sanitation checklist (`Mark Task Done` requires `3/3`), and view the map. |

---

## Getting Started (Eclipse IDE & Terminal)

### Option A: Eclipse IDE (Windows PC / Laptop & macOS)

1. Download or clone `https://github.com/labib-0/DengueWatch` to your PC (for example, `DengueWatch`).
2. Open **Eclipse IDE** (`Java 17` or newer JDK):
   - **Windows & macOS:** Go to **File → New → Java Project**, uncheck **Use default location**, browse to the `DengueWatch` folder, ensure **Execution Environment JRE** is **JavaSE-17** (or compatible JDK 17+), and click **Finish**.
   - Alternatively, use **File → Open Projects from File System…**, pick `DengueWatch`, and finish import.
3. Verify source folders (**important on Windows so map images load cleanly**):
   - Right-click the project → **Build Path → Configure Build Path… → Source** tab.
   - Ensure both `src` and `resources` appear as source folders (if `resources` is missing, click **Add Folder…**, check `resources`, and apply).
4. Confirm compiler compliance is `17` (**Project → Properties → Java Compiler**).
5. Right-click `src/com/denguewatch/Main.java` → **Run As → Java Application**.

> [!TIP]
> Cross-platform paths use relative `Paths.get(...)` calls (`/`-safe on Windows and macOS). On first launch, `data/denguewatch.dat` is created automatically; if upgrading from an older build, delete `data/denguewatch.dat` first so fresh demo data seeds cleanly.

### Option B: Terminal (macOS / Linux)

```bash
# 1. Create output folder and compile Java 17 bytecode to bin/
mkdir -p bin
javac --release 17 -d bin $(find src -name '*.java')

# 2. Run DengueWatch Dhaka desktop application
java -cp "bin:resources" com.denguewatch.Main

# 3. Run standalone automated tests (no JUnit required)
java -Djava.awt.headless=true -cp "bin:resources" com.denguewatch.test.BusinessRulesTest
java -cp "bin:resources" com.denguewatch.test.MapSelfTest
```

*(If `/usr/bin/javac` reports no system JDK on macOS, invoke the JDK bundled inside `Eclipse.app/Contents/Eclipse/plugins/org.eclipse.justj.../jre/bin/`.)*

<details>
<summary>Windows Command Prompt / PowerShell commands (uses <code>;</code> classpath separator)</summary>

**Windows PowerShell:**
```powershell
New-Item -ItemType Directory -Force -Path bin | Out-Null
javac --release 17 -d bin (Get-ChildItem -Path src -Recurse -Filter *.java).FullName
java -cp "bin;resources" com.denguewatch.Main
java -Djava.awt.headless=true -cp "bin;resources" com.denguewatch.test.BusinessRulesTest
java -cp "bin;resources" com.denguewatch.test.MapSelfTest
```

**Windows Command Prompt (CMD):**
```bat
if not exist bin mkdir bin
dir /s /B src\*.java > sources.txt
javac --release 17 -d bin @sources.txt
del sources.txt
java -cp "bin;resources" com.denguewatch.Main
```

</details>

### Optional CARTO Basemap Key

Copy `map.properties.example` to `map.properties` in the project root (ignored by `.gitignore`) and set `carto.apiKey=<token>`. If `map.properties` is omitted, blank, rejected, or offline, `OsmTileClient` falls back automatically to faded OpenStreetMap tiles or bundled offline PNGs.

---

## Repository Architecture

Built with pure JDK 17 (`43` Java files, `9,457` lines total across `7` packages + `4` resource assets), zero Maven/Gradle, zero external libraries, zero database engines, no `module-info.java`, and Swing layout managers only. Business logic lives strictly inside `model` and `service`, separated cleanly from `ui`.

```text
DengueWatch/
├── .gitignore                   # Ignores bin/, data/, build/, map.properties, .DS_Store
├── README.md                    # Project documentation, setup, rules, demo & viva guide
├── map.properties.example       # Optional template for carto.apiKey=
├── resources/
│   ├── map_positions.properties # Normalized (0.0-1.0) coordinates for offline PNG fallback
│   └── images/                  # bangladesh.png, dhaka.png, mirpur.png
└── src/com/denguewatch/
    ├── Main.java                # 1 file: Entry point launching MainFrame via SwingUtilities.invokeLater
    ├── model/                   # 19 files: Place hierarchy, User hierarchy, Report hierarchy, CleaningTask + 5 enums
    ├── service/                 # 4 files: AuthService, BlockService, ReportService, TaskService
    ├── storage/                 # 4 files: DataStore, SeedData, MapPositionStore, OsmTileClient
    ├── ui/                      # 11 files: MainFrame, LoginPanel, RegisterPanel, AreaPickerPanel, MapPanel,
    │                            #   BlockDetailsPanel, ReportFormPanel, OfficerPanel, CleanerPanel, UiStyle, TableHelper
    ├── util/                    # 2 files: AppClock, Validator
    └── test/                    # 2 files: BusinessRulesTest, MapSelfTest (plain main, no JUnit)
```

---

## OOP Design & `ArrayList` Usage

```mermaid
classDiagram
    class Place {
        <<abstract>>
        -String id
        -String name
        +getStatus()* BlockStatus
        +collectBlocks() ArrayList~Block~
    }
    class CompositePlace {
        <<abstract>>
        -ArrayList~Place~ children
        +addChild(Place)
        +getChildren() ArrayList~Place~
        +getStatus() BlockStatus
    }
    class Block {
        -BlockStatus status
        -LocalDateTime lastCleaningDoneCutoff
        -LocalDateTime statusUpdatedAt
        +setStatusByOfficer(BlockStatus, LocalDateTime)
        +recordCleaningCutoff(LocalDateTime)
        +getStatus() BlockStatus
    }
    class Country
    class City
    class Zone {
        -String officerMessage
        -LocalDateTime officerMessageAt
        +setOfficerMessage(String, LocalDateTime)
    }

    class User {
        <<abstract>>
        -String passwordSalt
        -String passwordHash
        +checkPassword(String) boolean
        +getDashboardTitle()* String
        +getRole()* Role
    }
    class Resident
    class Officer
    class Cleaner

    class Report {
        <<abstract>>
        -ReportState state
        +getRiskPoints()* int
        +getReportType()* ReportType
    }
    class CaseReport
    class BreedingSiteReport

    Place <|-- CompositePlace
    Place <|-- Block
    CompositePlace <|-- Country
    CompositePlace <|-- City
    CompositePlace <|-- Zone
    User <|-- Resident
    User <|-- Officer
    User <|-- Cleaner
    Report <|-- CaseReport
    Report <|-- BreedingSiteReport
```

| OOP Pillar / Structure | Classes & Methods | Exact Evidence & Code Line |
| --- | --- | --- |
| **Encapsulation** | `Block`, `Zone`, `CleaningTask`, `User`, `Report`, `AppClock` | Fields stay `private`; `Block` exposes no open `setStatus(...)` (`setStatusByOfficer(...)` and `recordCleaningCutoff(...)` validate inputs); `CleaningTask.markDone(...)` requires `3/3` checked steps; `User` hides hashed credentials behind `checkPassword(String)`.<br>`private BlockStatus status;` (`Block.java`) |
| **Abstraction** | `abstract class Place`, `CompositePlace`, `User`, `Report` | Contracts define behavior without exposing implementation details (`Place.getStatus()`, `Place.collectBlocksInto(...)`, `User.getDashboardTitle()`, `User.getRole()`, `Report.getRiskPoints()`, `Report.getReportType()`).<br>`public abstract int getRiskPoints();` (`Report.java`) |
| **Inheritance** | `CompositePlace extends Place` (`Country`, `City`, `Zone`) vs leaf `Block extends Place`; `User` and `Report` trees | Moving `children` and `addChild(Place)` into `CompositePlace` ensures leaf `Block` never inherits an `addChild` method that throws.<br>`public abstract class CompositePlace extends Place` (`CompositePlace.java`) |
| **Polymorphism** | `CompositePlace.getStatus()`, `BlockService.calculateScore(Block)`, `MainFrame.updateNavigationForRole()` | Parent places compute worst status across `ArrayList<Place>` by calling `child.getStatus()`; `BlockService` sums risk weights across `ArrayList<Report>` dynamically.<br>`score += report.getRiskPoints();` (`BlockService.java`) |
| **`ArrayList`** | `CompositePlace.children`, `DataStore` collections (`users`, `reports`, `blocks`, `tasks`), `BlockService`, `MapPanel` | Primary ordered collection powering hierarchy traversal, serialization, search ranking, table population, and map label collision boxes.<br>`private final ArrayList<Place> children = new ArrayList<>();` (`CompositePlace.java`) |

---

## Persistence, Security & Operational Rules

### Storage & Serialization (`DataStore`)
- **Single-Computer Repository (`data/denguewatch.dat`):** `DataStore` (`serialVersionUID = 4L`) holds `Country rootCountry`, `ArrayList<User> users`, `ArrayList<Report> reports`, `ArrayList<Block> blocks`, `ArrayList<CleaningTask> tasks`, `AppClock clock`, and sequence counters (`nextUserSeq`, `nextReportSeq`, `nextTaskSeq`). Other serialized model IDs: `Block` (`4L`), `Zone` (`3L`), `Place`/`Country`/`City`/`User` (`2L`), and remaining model/util classes (`1L`).
- **Atomic Writes:** `DataStore.save(Path)` writes to a sibling temporary file (`Files.createTempFile(..., ".tmp")`), flushes/closes `ObjectOutputStream`, moves over `data/denguewatch.dat` (`Files.move` with `ATOMIC_MOVE` + `REPLACE_EXISTING`, falling back to `REPLACE_EXISTING`), and deletes temp leftovers in `finally`.
- **Prototype-Level Password Security (`User`):** Never stores plain-text passwords. Generates a per-user 16-byte random salt via `java.security.SecureRandom`, hashes `salt || UTF-8 password` with SHA-256 (`java.security.MessageDigest`), stores Base64 `passwordSalt` and `passwordHash`, and verifies logins in constant time via `MessageDigest.isEqual(...)`. *(Prototype-level security only — production apps would use bcrypt/Argon2id with TLS and server-side storage.)*

### Domain Rules (`BlockService`, `ReportService`, `TaskService`, `AppClock`)
1. **Manual Color Control (No Automatic Transitions):** `BlockStatus` (`GREEN`, `YELLOW`, `RED`) changes **only** when an Officer calls `BlockService.setBlockStatus(Officer, String, BlockStatus)` for an Area or `BlockService.setZoneStatus(Officer, String, BlockStatus)` for a Whole Zone (available in `OfficerPanel` and inline on `BlockDetailsPanel`). Neither report verification, cleaning approval, nor clock advance changes colors automatically, and there is **no 7-day wait** after cleaning. Parent `Zone`, `City`, and `Country` statuses still reflect their worst child block (`RED > YELLOW > GREEN`).
2. **Decision Score vs. Honest 14-Day Resident Counts:**
   - `CaseReport` carries `3` risk points; `BreedingSiteReport` carries `1` point. `PENDING` and `REJECTED` reports add `0`.
   - `BlockService.calculateScore(Block)` sums `getActiveVerifiedReports(Block)` (`VERIFIED` reports within `14` days strictly after `block.getLastCleaningDoneCutoff()`), shown in `OfficerPanel` as decision support.
   - `BlockService.getRecentVerifiedReports(Block)` includes **all** `VERIFIED` reports within the last `14` days (even before cleanup) for `countRecentVerifiedCases` / `countRecentVerifiedBreedingSites`, tooltips, and card status text (`"A few reports, stay alert"` when `count > 0` on `GREEN`, or `"No major reports"` when `0`).
3. **24-Hour Report Limit & Step 2 Location Ordering:** Logged-in residents can submit at most `1` `ReportType.CASE` and `1` `ReportType.BREEDING_SITE` per area per `24` hours (`ReportService.canResidentSubmit`). **`REJECTED` submissions do not count** toward the 24-hour cooldown. In `ReportFormPanel` Step 2 (*"Where is the problem?"*), the resident's `My current location (<AreaName>)` appears at index `0` above all other areas, and risk points are never displayed to residents or guests.
4. **Custom Zone Announcements:** Officers send or clear custom notices on any `Zone` or all zones (`BlockService.sendZoneMessage`, `sendMessageToAllZones`, `clearZoneMessage`), displayed in a `City Corporation Notice (<ZoneName>)` banner on `BlockDetailsPanel` and hinted in `MapPanel` zone tooltips.
5. **Cleaning Task Gate:** At most `1` open (`ASSIGNED` or `DONE`) `CleaningTask` may exist per block (`TaskService.assignTask`). Cleaners must complete all `3/3` steps before `markTaskDone(...)`; Officers can approve (`DONE → APPROVED`, recording `lastCleaningDoneCutoff`) or send back (`DONE → ASSIGNED`, resetting checkboxes).
6. **Privacy & Time:** Public panels never show names, phone numbers, street landmarks, or risk points. `AppClock` is the only class calling `LocalDateTime.now()`, formatting timestamps as `"d MMM, h:mm a"`.

---

## Interactive Map & Basemap Pipeline

- **Tile Sources (`OsmTileClient`):** Uses CARTO `light_nolabels` (`@2x` on Retina `> 1.1` scales) if `carto.apiKey` is valid, otherwise falls back to OpenStreetMap tiles faded in Java (`fadeCalmBasemap`: ITU luminance + `42%` white wash). Offline mode switches automatically to pre-faded `resources/images/bangladesh.png`, `dhaka.png`, and `mirpur.png` via `MapPositionStore`.
- **Performance & Non-Blocking Swing Rendering:**
  - Offline PNGs (`offline-map-loader`), disk cache reads (2-thread `basemap-disk-loader`), and network fetches (6-thread `basemap-net-loader`, `4 s` connect / `6 s` read timeout, center-first ordering) run off the Swing EDT; error tiles are never cached.
  - `fadeCalmBasemap` uses batched `int[]` array integer math (`74 ms` across `16` tiles; `79 ms` async disk load + fade for `20` cached `z=14` Rampura tiles).
  - Unloaded tiles render bilinear-scaled cached ancestor (`z-1..z-4`) or child (`z+1`) memory tiles immediately instead of blank gray squares, coalescing repaints with a `20 ms` `Timer`.
- **Viewport & Collision Avoidance (`MapPanel`):** Zoom clamped to `[7, 15]` (country `7–9`, Dhaka 8-zone `10–13`, areas `14–15`); pan bounded around Bangladesh; markers render `Green 14 px dot` → `Yellow 32 px (~)` → `Red 40 px (!)` → royal-blue `"You are here"` teardrop pin with priority non-overlapping labels (`nudgeCollidingMarkers`) and clear tooltips (`getToolTipLocation`).

---

## Demo Logins & 5-Minute Walkthrough

Initial seed (`SeedData`, timestamped relative to creation) creates **`48` Dhaka areas**, **`11` users** (password `1234`), **`40` reports** (`4` pending, `35` verified, `1` rejected), **`5` cleaning tasks** (`Rampura` `ASSIGNED`, `Dhanmondi-27` `DONE`, `3` `APPROVED`), and `2` sample zone notices (`Mirpur`, `Dhanmondi`):

| Role | Username | Password | Pre-Set Area / Team |
| --- | --- | --- | --- |
| **Guest** | *(Continue as guest)* | — | Chooses area at start |
| **Resident (Main)** | `resident` | `1234` | `Mirpur-10` (`Nadia Rahman`, `RED` awaiting cleaner) |
| **Residents (Extra)** | `arif`, `farhana`, `mahmud`, `sadia`, `tanvir`, `nusrat`, `imran` | `1234` | `Dhanmondi-27`, `Uttara Sector 7`, `Banani`, `North Badda`, `Mohammadpur`, `Farmgate`, `Motijheel` |
| **Officer** | `officer` | `1234` | `Tariq Mahmud` (`City Corporation Officer`) |
| **Cleaner** | `cleaner` / `cleaner2` | `1234` | `Kamal Hossain` (`Team Alpha`) / `Rafiqul Islam` (`Team Beta`) |

### Presentation Script
1. **Resident (`resident` / `1234`):** Open `Mirpur-10` (`! HIGH RISK`, `City Corporation Notice (Mirpur)`, `"Cleaning: Waiting for a cleaner."`), test live search, click **REPORT A PROBLEM** → choose problem type → confirm **`My current location (Mirpur-10)`** appears first in Step 2 → send description → inspect `My reports`.
2. **Officer (`officer` / `1234`):** Verify a pending report to see the updated 14-day score, switch any **Area** or **Whole Zone** color and send a custom zone notice from **Officer Dashboard** or inline **`Officer Controls`** on **Map**, approve `Dhanmondi-27` (`DONE`) and set it `GREEN` directly without waiting 7 days, and assign `Kamal Hossain` to `Mirpur-10`.
3. **Cleaner (`cleaner` / `1234`) & Reset:** Tick all `3/3` steps for `Mirpur-10`, click **Mark Task Done**, log back in as `officer`, approve the cleanup, change status directly, and click **Reset demo data** to restore initial state (`+0` clock).

---

## Viva Notes (10 Questions & Honest Limits)

<details>
<summary>Expand all 10 Viva Questions &amp; Honest Answers</summary>

1. **How could someone send a fake report?**
   *Honest limit:* Any logged-in resident can submit text without national ID, lab proof, or CAPTCHA. That is why every report stays `PENDING` (`0` points) until an Officer verifies it, backed by the 24-hour per-type per-area limit.
2. **How are dengue cases actually verified?**
   *Honest limit:* Verification is manual: the Officer inspects reporter details and descriptions in `OfficerPanel`. A production health system would integrate hospital NS1/IgM lab records or field inspection.
3. **Why single-computer serialized storage (`data/denguewatch.dat`)?**
   No external database is permitted for this coursework, so `DataStore` serializes `ArrayList` collections atomically. *Honest limit:* Only one machine runs at a time, and serialized class changes require deleting older `.dat` files.
4. **Is this real Dhaka health data?**
   No; all `40` seeded reports are demo data relative to startup time, and the UI warns *"Prototype: demo data, not medical advice."*
5. **Why create `CompositePlace` instead of keeping `addChild` on `Place`?**
   So `Country`, `City`, and `Zone` share `children` and status aggregation while leaf `Block` never inherits a throwing `addChild` method.
6. **Can colors flip automatically from reports or after 7 days?**
   No. Automatic transitions are disabled (`no 7-day wait after cleaning`); verifying reports updates scores and approving cleaning sets the cut-off, while Officers set Area or Whole Zone colors anytime.
7. **Why do residents still see pre-cleaning verified cases after cleanup?**
   Honesty: cleanup sets the score cut-off (`calculateScore`), whereas `getRecentVerifiedReports` counts all verified reports in the last `14` days so residents still see `"A few reports, stay alert"` when recent cases exist.
8. **Why don't rejected reports trigger the 24-hour cooldown?**
   `ReportService.canResidentSubmit` skips `REJECTED` reports so a resident can correct a mistake and resubmit immediately.
9. **How are passwords stored safely without external libraries?**
   `User` salts passwords with `16`-byte `SecureRandom` salts and SHA-256 (`MessageDigest.isEqual`), noted honestly as prototype-level security.
10. **What happens to the map when offline or without a CARTO key?**
    `OsmTileClient` falls back to faded OpenStreetMap tiles when unconfigured/rejected and uses pre-faded offline PNGs (`bangladesh.png`, `dhaka.png`, `mirpur.png`) when disconnected.

</details>

---

## Automated Verification Summary

- **`BusinessRulesTest` (`src/com/denguewatch/test/BusinessRulesTest.java`):** `31 / 31` checks `PASS` (`ALL BUSINESS RULES PASSED`) using isolated temporary `DataStore` files — covering zero automatic color transitions, manual Area and Whole Zone color changes, no 7-day wait after cleaning, custom zone notices + persistence, 24h limits (excluding `REJECTED`), honest 14-day counts, `CompositePlace` vs leaf `Block`, salted SHA-256 auth, atomic `.tmp` saves, and demo reset.
- **`MapSelfTest` (`src/com/denguewatch/test/MapSelfTest.java`):** `37 / 37` checks `PASS` (`ALL MAP SELF-TESTS PASSED`) — covering missing/blank keys, `HTTP 403` mock rejection & zero error caching, `fadeCalmBasemap` contrast (`tone=173`), projection round-trips, non-overlapping labels, `12 px` control margins at `1100×720` & `1440×900`, zoom `15` cap, pan bounds, and `"A few reports, stay alert"` / `"No major reports"` consistency.
