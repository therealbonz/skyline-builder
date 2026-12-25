# Skyline Builder

A cozy isometric city-builder idle tycoon app for Android (Kotlin). Place buildings on your floating island, connect cobblestone roads with tiny cars and pedestrians, earn passive cash and Golden Deliveries, unlock 10 progressively grander architectural tiers, expand your island from `5×5` up to `8×8`, and grow from a Hamlet to a golden Metropolis.

## Features (v1.1.0)

- **10 Unlockable Isometric Buildings**:
  1. **Cottage** (`$15`, `$1/s`, Instant)
  2. **Bakery** (`$60`, `$4/s`, 3s)
  3. **Corner Cafe** (`$220`, `$14/s`, 5s)
  4. **Windmill** (`$750`, `$45/s`, 7s)
  5. **Townhouse** (`$2.4K`, `$135/s`, 9s)
  6. **Market Hall** (`$8.5K`, `$420/s`, 12s)
  7. **Grand Hotel** (`$30K`, `$1.4K/s`, 15s)
  8. **Tech Hub** (`$115K`, `$4.8K/s`, 18s)
  9. **Skyline Spire** (`$480K`, `$18K/s`, 22s)
  10. **Solar Arcology** (`$2.2M`, `$75K/s`, 25s)
- **Bigger, Living City World**:
  - **Expandable Island Grid**: Unlock **6×6** (`$2.5K`) → **7×7** (`$35K`) → **8×8** (`$450K`) while keeping every building in place.
  - **Cobblestone Roads & Traffic**: Auto-tiled stone roads link adjacent buildings with tiny animated cars (with headlights at night!) and strolling pedestrians.
  - **Move / Swap Tool**: Toggle **Move** from the bottom dock or inspector to relocate or swap buildings freely and maximize **District Diversity** synergy bonuses (+10% per unique adjacent type, up to +40%).
- **Deeper Progression**:
  - **Golden Deliveries**: Random floating golden gift crates appear over your buildings with countdown rings — tap them for big cash bursts.
  - **Buy ×1 / ×5 / Max Upgrades**: Exact bulk upgrade toggles in the building inspector with **×2 milestone multipliers** at Lv 5, 10, 25, and 50.
  - **Visual City Tiers**: Your island evolves through **Hamlet → Town → City → Metropolis**, bringing parting clouds, animated marble fountains, arched sky bridges, and golden skyline trim.
  - **Day / Sunset / Night Lighting**, **Rush Hour (×2 for 15s)**, **12 City Goals**, **Offline Earnings** (up to 8h), and **Golden Permits** prestige resets.
- **Release Readiness**:
  - Environment-driven release signing config in `app/build.gradle`.
  - Automated GitHub Actions build, release publishing, and optional SSH VPS auto-deploy — see [`DEPLOY.md`](DEPLOY.md).

## Project Structure

```text
skyline-builder/
├── app/src/main/java/com/skylinebuilder/game/
│   ├── model/      # BuildingType, PlotState, CityState, CityTier, GoldenDelivery, GoalDefinition, TimeOfDay
│   ├── game/       # CityEconomy, CityGoals, GameEngine, NumberFormatter
│   ├── storage/    # CityStorage (SharedPreferences + JSON persistence)
│   └── ui/         # IsometricRenderer, CityCanvasView, BuildingIconView, BuildingShopAdapter, MainActivity
├── app/src/main/res/
└── app/src/test/java/com/skylinebuilder/game/CityEconomyTest.kt
```

## Build & Install

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is generated at:
`app/build/outputs/apk/debug/app-debug.apk`
