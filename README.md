# DengueWatch Dhaka

![Java 17](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Java Swing](https://img.shields.io/badge/UI-Java%20Swing-007396)
![Zero Dependencies](https://img.shields.io/badge/Dependencies-None%20(JDK%20Only)-2E7D32)

DengueWatch Dhaka is a pure Java 17 and Swing desktop application built for an Object-Oriented Programming course. It lets Dhaka residents report dengue cases and mosquito breeding sites, view neighborhood risk levels and city notices, and coordinate cleanup workflows between City Corporation officers and cleaning teams.

> [!NOTE]
> **Prototype Disclaimer:** All accounts, reports, cleaning tasks, and risk colors are demonstration data for **Dhaka, Bangladesh** and are **not medical advice**. Live map tiles and bundled offline map images are credited to **© OpenStreetMap contributors**.

---

## Overview

DengueWatch Dhaka tracks neighborhood-level dengue risk and sanitation work across Dhaka's 48 neighborhoods in 8 city zones. Residents and guests explore the interactive map to see risk colors, recent report counts, and City Corporation notices, and logged-in residents can submit dengue case or standing-water breeding reports. City Corporation officers review incoming reports, update area or whole-zone risk colors, send custom announcements to any zone, and assign municipal cleaners to problem areas. Assigned cleaners then complete a 3-step sanitation checklist (`area cleaned`, `anti-mosquito spray`, `standing water removed`) and submit their work for officer approval.

## Role Overview

| Role | Access | Capabilities |
| --- | --- | --- |
| **Guest** | Read-only | Choose a neighborhood, browse the interactive map, search areas, view risk levels, recent counts, and City Corporation zone notices. |
| **Resident** | Login / Register | Everything in Guest view, set `My area`, submit 3-step dengue case or breeding-site reports, and track report review status. |
| **Officer** | Staff login | Verify or reject reports, manually set any Area or Whole Zone color (`RED` / `YELLOW` / `GREEN`) anytime, send custom zone notices, assign/approve/return cleanups, and reset or advance demo data. |
| **Cleaner** | Crew login | View assigned cleanups, tick the 3-step sanitation checklist, and mark completed tasks ready for officer review. |

---

## Quick Start

Requires **Java 17 or newer**. Zero external libraries or manual classpath configuration needed.

### Fastest Way (One-Step Launch)
- **Windows:** Double-click `run.bat` (or run `run.bat` in Command Prompt).
- **macOS / Linux:** Run `./run.sh` in Terminal.

### Eclipse IDE (Windows & macOS)
1. Open **Eclipse IDE** → **File → Import… → General → Existing Projects into Workspace** (or **File → Open Projects from File System…**) and select this folder.
2. Java 17 and the `src` / `resources` source folders are pre-configured via `.project` and `.classpath` (press **F5** to refresh if opened earlier).
3. Open `src/com/denguewatch/Main.java` and click **Run → Run As → Java Application**.

<details>
<summary>Manual command-line compile and launch</summary>

**macOS / Linux:**
```bash
mkdir -p bin
javac --release 17 -d bin $(find src -name '*.java')
java -cp "bin:resources" com.denguewatch.Main
```

*(If macOS shows a missing `/usr/bin/javac` prompt, use the JDK inside `Eclipse.app/Contents/Eclipse/plugins/org.eclipse.justj.../jre/bin/`.)*

**Windows PowerShell:**
```powershell
New-Item -ItemType Directory -Force -Path bin | Out-Null
javac --release 17 -d bin (Get-ChildItem -Path src -Recurse -Filter *.java).FullName
java -cp "bin;resources" com.denguewatch.Main
```

</details>

---

## Demo Accounts & Quick Test Flow

All demo passwords are **`1234`**. Initial data seeds `48` Dhaka areas across `8` zones automatically into `data/denguewatch.dat`.

| Role | Username | Password | Starting Highlight |
| --- | --- | --- | --- |
| **Guest** | *(Click "Continue as guest")* | — | Pick any Dhaka area at startup |
| **Resident** | `resident` | `1234` | `My area` set to `Mirpur-10` (`High risk`) |
| **Officer** | `officer` | `1234` | Verifies reports, sets Area/Zone colors, sends zone notices |
| **Cleaner** | `cleaner` | `1234` | Assigned task ready on `Rampura` |

### 2-Minute Test Flow
1. **Try as Resident (`resident` / `1234`):** Inspect `Mirpur-10` and its City Corporation Notice banner, test **Search your area**, and open **REPORT A PROBLEM** to see `My current location (Mirpur-10)` listed first in Step 2 and submit a report.
2. **Try as Officer (`officer` / `1234`):** Verify or reject pending reports, change any Area or Whole Zone color (`RED` / `YELLOW` / `GREEN`) directly from Dashboard or Map (`Officer Controls`), send a custom notice to a zone, and approve `Dhanmondi-27` or assign `Mirpur-10` cleanly without a 7-day wait.
3. **Try as Cleaner (`cleaner` / `1234`):** Select the assigned task, tick all `3/3` sanitation checklist steps, mark it `Done`, and reset demo data anytime from the Officer screen.

---

## Key Features & Architecture

- **Manual Risk Status Control:** Area and zone colors (`GREEN`, `YELLOW`, `RED`) change only when a City Corporation Officer updates them—with no automatic transitions and no 7-day waiting period after cleaning.
- **Honest 14-Day Counts & Zone Notices:** Residents see all verified reports from the last 14 days (even pre-cleaning reports) alongside custom `City Corporation Notice` announcements per zone; rejected reports never penalize the 24-hour per-type report limit.
- **3-Step Sanitation Workflow:** One open task per area (`ASSIGNED → DONE → APPROVED`), requiring all 3 checklist items before completion and supporting officer return (`DONE → ASSIGNED`).
- **Offline-Ready Interactive Map:** Loads live OpenStreetMap tiles off the Swing event thread (or CARTO tiles if an optional `map.properties` key is added), and falls back seamlessly to bundled PNG maps in `resources/` when offline or unconfigured.
- **Local Persistence & Prototype Security:** Saves state atomically via temporary files into `data/denguewatch.dat`, using per-user salted SHA-256 password hashes (`SecureRandom` and `MessageDigest`) appropriate for a standalone local lab prototype.

```text
DengueWatch/
├── run.bat / run.sh       # One-step compile & run scripts (Windows / macOS & Linux)
├── map.properties.example # Optional CARTO basemap key template
├── resources/             # Bundled offline PNG maps & normalized coordinates
└── src/com/denguewatch/
    ├── Main.java          # Swing EDT entry point
    ├── model/             # Place, CompositePlace, User & Report hierarchies, CleaningTask, enums
    ├── service/           # Business rules (AuthService, BlockService, ReportService, TaskService)
    ├── storage/           # DataStore, SeedData, MapPositionStore, OsmTileClient
    ├── ui/                # Swing panels & custom MapPanel canvas
    ├── util/              # AppClock demo clock & input Validator
    └── test/              # BusinessRulesTest & MapSelfTest
```

### OOP Summary

```mermaid
classDiagram
    class Place {
        <<abstract>>
        +getStatus()* BlockStatus
    }
    class CompositePlace {
        <<abstract>>
        +addChild(Place)
        +getStatus() BlockStatus
    }
    class Block
    class Country
    class City
    class Zone
    class User {
        <<abstract>>
        +checkPassword(String) boolean
        +getDashboardTitle()* String
        +getRole()* Role
    }
    class Resident
    class Officer
    class Cleaner
    class Report {
        <<abstract>>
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

| OOP Concept | Where It Is Applied |
| --- | --- |
| **Encapsulation** | Private fields with guarded domain methods on `Block`, `Zone`, `CleaningTask`, `User`, and `AppClock`. |
| **Abstraction** | Abstract base classes `Place`, `CompositePlace`, `User`, and `Report`. |
| **Inheritance** | `CompositePlace` (`Country`, `City`, `Zone`) vs. leaf `Block`; `User` (`Resident`, `Officer`, `Cleaner`); `Report` (`CaseReport`, `BreedingSiteReport`). |
| **Polymorphism** | Dynamic status aggregation via `Place.getStatus()`, weighted scoring via `Report.getRiskPoints()`, and role titles via `User.getDashboardTitle()`. |
| **`ArrayList`** | Core collection for `CompositePlace` child nodes, `DataStore` entity lists, ranked area search, and map marker layout. |

---

## Running Tests

```bash
mkdir -p bin
javac --release 17 -d bin $(find src -name '*.java')
java -Djava.awt.headless=true -cp bin com.denguewatch.test.BusinessRulesTest
java -cp bin com.denguewatch.test.MapSelfTest
```

- `BusinessRulesTest`: Verifies scoring, manual Officer area/zone colors, custom zone notices, 24-hour limits, checklist validation, salted SHA-256 auth, and atomic saves against temporary test files.
- `MapSelfTest`: Verifies fallback map loading, grayscale contrast, coordinate projection math, non-overlapping labels, control bounds across window sizes and 150% HiDPI scaling, zoom limits, and pan bounds.
