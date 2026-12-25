# Skyline Builder

A cozy isometric city-builder idle tycoon app for Android (Kotlin). Place buildings on your floating island, connect cobblestone roads with tiny cars and pedestrians, trigger Festivals and Rush ×5 bursts, invest in permanent City Perks, swap themed islands, unlock 13 architectural tiers, expand your land physically from `5×5` up to `8×8`, and grow from a Hamlet to a golden Metropolis.

## Features (v1.2.0)

- **13 Unlockable Isometric Buildings**:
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
  11. **Floating Observatory** (`$9.5M`, `$280K/s`, 28s)
  12. **Orbital Lift** (`$42M`, `$1.1M/s`, 32s)
  13. **Crystal Citadel** (`$190M`, `$4.5M/s`, 36s)
- **Research / City Perks Tree**: 6 permanent city-wide upgrades kept across prestige resets (**Faster Builders**, **Express Lanes**, **Golden Magnet**, **Bigger Synergy**, **Tap Mastery**, **Festival Host**).
- **Special Weather & Festival Boom Events**: Ambient **Clear / Rain / Autumn Breeze** weather cycling plus random **Festival Boom** events that fill the sky with glowing lanterns and multiply a specific building type by **×3.0–×5.0**.
- **Themed Islands**: Switch between **Green Meadow**, **Coastal Sand** (`$1K`), **Cherry Blossom** (`$10K`, falling sakura petals), and **Winter Snow** (`$50K`, drifting snowflakes).
- **Daily Streak & Stats Hub**: 3-tab City Hub with **Goals & Prestige**, a **7-Day Login Streak Calendar**, and **Lifetime Stats** (Biggest Rush ×5 Haul, top-earning building breakdown bars, Festival & Delivery counters).
- **Bigger, Living World**: Physically expanding island (`5×5 → 6×6 → 7×7 → 8×8`), cobblestone roads with cars & pedestrians, **Move / Swap** tool, **Golden Deliveries**, **Buy ×1 / ×5 / Max** upgrades, **Rush Hour (×5 for 15s)**, and visual City Tiers (*Hamlet → Town → City → Metropolis*).
- **Release Readiness**: Env-var-driven release signing in `app/build.gradle` + automated GitHub Actions build, release publishing, and optional SSH VPS auto-deploy ([`DEPLOY.md`](DEPLOY.md)).

## Build & Test

```bash
./gradlew testDebugUnitTest assembleDebug
```
