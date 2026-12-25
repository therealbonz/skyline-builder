# Skyline Builder

A cozy isometric city-builder idle tycoon app for Android (Kotlin). Place buildings on your floating island, earn passive cash and tap bonuses, unlock 10 progressively grander architectural tiers, and expand into new districts with permanent Golden Permits.

## Features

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
- **Upgrades & Milestones**: Upgrade any completed building for rising income and **×2 milestone multipliers** at Lv 5, 10, 25, and 50. Upgraded buildings visually grow taller with golden accents!
- **District Diversity Synergy**: Placing a building next to unique neighboring building types grants **+10% income per unique neighbor** (up to +40%).
- **Tactile Gameplay**: Tap buildings to collect instant bonuses, build combo multipliers, or speed up construction timers. Activate **Rush Hour (×2 for 15s)** once charged.
- **Day / Sunset / Night Lighting**: Switch moods anytime with glowing warm windows and twinkling stars at night.
- **City Goals & Offline Earnings**: 12 progressive milestones, automatic local saving, offline income (capped at 8 hours), and **Golden Permits** prestige resets.
- **Pan & Zoom Controls**: Drag to pan, pinch to zoom, double-tap to re-center.

## Project Structure

```text
skyline-builder/
├── app/src/main/java/com/skylinebuilder/game/
│   ├── model/      # BuildingType, PlotState, CityState, GoalDefinition, TimeOfDay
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
