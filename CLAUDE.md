# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

FakeTraveler v3 — Kotlin + Jetpack Compose Android app that mocks the device GPS system-wide
(MapLibre map, manual coordinates, tapped routes, GPX playback). The mock survives recents-swipe,
process death, app updates and, if opted in, reboots. `applicationId cl.coders.faketraveler`, GPL-3,
F-Droid target. Greenfield rewrite of the Java v2 app (git history + docs/archive/SPEC-v2-java.md).

## Hard constraints (SPEC §C — do not violate)

- **Kotlin only. Compose only — zero XML layouts.**
- **FOSS dependencies only**: AndroidX, Material3, MapLibre, GeographicLib-Java, Hilt, Room,
  DataStore, coroutines. No Play Services.
- minSdk 26 → target/compileSdk 36. JVM 21.
- Class ≤300 LOC, function ≤40 — detekt-enforced.
- **Zero-warning gate**: detekt (+ktlint) and lint with `warningsAsErrors`.
- Geodesy through GeographicLib only — never hand-roll great-circle math.
- **The app never reads the real location and must not hold a location permission.** That is why
  the service type is `specialUse`; see SPEC V2 before touching it.

## Commands

```bash
./gradlew :app:assembleDebug                       # debug APK
./gradlew :app:testDebugUnitTest                   # all JVM tests (Robolectric + compose-ui-test)
./gradlew :app:testDebugUnitTest --tests '*MockEngineTest'   # one class
./gradlew detekt :app:lintDebug                    # static gates, must be zero findings
./gradlew detekt --auto-correct                    # fix formatting; do not run alongside lint
```

On-device checks: `.claude/skills/run-faketraveler/drive.sh`. Do not run it during a Gradle build;
a starved emulator raises "System UI isn't responding".

## SPEC-driven workflow

`SPEC.md` (repo root) is the source of truth, caveman-encoded. **Before changing service, provider,
persistence or map code, check the matching §V invariant** — most encode an Android trap that was
hit for real. Use /spec, /build, /check, /backprop to change it and to trace bugs into invariants.

## Architecture

- `engine/` — no UI imports. `MockEngineService` is a thin foreground shell that turns intents into
  one coroutine at a time. `MockEngine` (one per process, from Hilt) is the mocking loop: its `run*`
  functions suspend while mocking, so cancelling stops it. `TestProviderManager` talks to
  LocationManager. `RoutePlayer` is clock-free playback. `engine/geo/` is pure maths and parsing.
- `ui/` — single activity, `AppNavHost`. `ui/main/` is the map plus the sheet; `MainViewModel` holds
  the form and starts the service. `Library.kt` holds bookmarks and routes. Elements carry
  `testTag`s, exposed as resource ids for the driver.
- `data/` — Room (`library.db`: bookmarks, routes, points; schemas in `app/schemas/`), DataStore
  (`SettingsStore`, `MockStateStore` = the mock to resume).
- State flows one way: service drives `MockEngine.state`; UI and notification observe it.

## Testing traps

- DataStore is one instance per process: values leak between tests, so set what you rely on.
- Robolectric ignores test-provider calls. Use `@Config(shadows = [FakeLocationManager::class])`.
- `dumpsys location` keeps the last mock location after a stop; it does not prove mocking is on.

## Repo conventions

- **Never read, edit, search, or pass to agents** the `Advanced_Engins_used/` directory.
- `docs/` is gitignored. `SPEC.md` and `CLAUDE.md` are listed in `.gitignore` too, but tracked.
