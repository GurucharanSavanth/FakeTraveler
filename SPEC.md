# SPEC — FakeTraveler v3 (caveman encoding)

§G goal
mock GPS system-wide. fixed point | tapped route | GPX playback. map UI (MapLibre dark). survive recents-swipe, process kill, app update, reboot (opt-in). F-Droid clean. GPL-3. appId cl.coders.faketraveler. v3.0.0 = greenfield Kotlin rewrite; v2 Java spec: docs/archive/SPEC-v2-java.md + git history.

§C constraints
C1 Kotlin only (K2). zero Java. UI = Compose only, zero XML layouts.
C2 deps = FOSS only: AndroidX, Material3, MapLibre (BSD), GeographicLib-Java (MIT), Hilt, Room, DataStore, coroutines. no Play Services. no proprietary. new dep needs a reason a few lines of code cannot meet.
C3 minSdk 26, target/compile 36. JVM 21.
C4 class ≤300 LOC, fn ≤40 — detekt. zero-warning gate: detekt (+ktlint) + lint, warningsAsErrors.
C5 geodesy via GeographicLib ONLY. ! hand-rolled great-circle math.
C6 app never reads real location, holds NO location permission. MapLibre's manifest asks for it → tools:node=remove.

§V invariants (each cites enforcing code)
V1 startForeground = first act of onStartCommand (<5 s window) — MockEngineService.onStartCommand.
V2 service type = specialUse. ! location: since API 34 a location-type service started at boot throws SecurityException without ACCESS_BACKGROUND_LOCATION. proven by real reboot on API 36, B1 — AndroidManifest, MockEngineService.
V3 providers = GPS+NETWORK, +FUSED ≥31 — TestProviderManager.targets.
V4 addTestProvider SDK branch: ProviderProperties ≥31, 10-arg 26–30 — TestProviderManager.addProvider.
V5 install idempotent + all-or-nothing. moving target ! reinstall (real location would leak through the gap) — TestProviderManager.install.
V6 uninstall covers every target, installed by this process or not (killed process leaves orphans, phone stuck on fake) — TestProviderManager.uninstall, MainViewModel.recoverMock.
V7 push refused → reinstall once → fail-stop PROVIDER_REJECTED — MockEngine.push.
V8 commands run strictly one after another; the last one wins — MockEngineService.onStartCommand (cancelAndJoin).
V9 mocking ends (stop | arrived | failed) → saved mock forgotten. system kill → kept — MockEngine.forget, MockEngineService.onDestroy.
V10 START_STICKY; null intent → resume — MockEngineService.execute.
V11 saved mock carries BOOT_COUNT. other boot → resume only if opted in, route restarts (elapsedRealtime reset) — MockStateStore.isFromEarlierBoot, BootReceiver, MockEngine.resume.
V12 boot/update resume starts the service straight from the receiver (exempt from the background-start ban). ! WorkManager (not exempt) — BootReceiver.
V13 service unexported; notification STOP = PendingIntent.getService, immutable. no receiver to poke — MockNotification.
V14 geo: link fills the form only. ! start mocking — MainViewModel.openLink.
V15 every fix carries elapsedRealtimeNanos + wall time — MockEngine.toFix.
V16 jitter Gaussian σ; σ=0 ⇒ exact; accuracy ≥ 2σ — FixJitter.
V17 coords validated at GeoPoint init; untrusted input through GeoPoint.orNull.
V18 GPX: no exception escapes, errors carry line, ≤50 000 points, truncated file rejected — GpxParser.
V19 route = WGS84 geodesic, bearing = geodesic azimuth at the point — RoutePlayer.locate.
V20 DB file = library.db. ! faketraveler.db (v2 left it at schema 3 → downgrade crash) — AppModule.provideDatabase.
V21 Room schema exported; version bump needs a migration — AppDatabase, app/schemas.
V22 overlays touched only on a fully loaded map style — MockMap.show.
V23 no connection → MapLibre stays silent; offline badge = style not loaded after 5 s, clears itself — MockMap.
V24 MapLibre only on OpenGL ES ≥3, else native crash at launch — MainScreen.canDrawMap.
V25 map attribution never under the sheet (ODbL) — MockMap.placeOrnaments.

§B bugs
| # | cause | fix |
|---|-------|-----|
| B1 | design had foregroundServiceType=location → boot resume crashed on API 34+ | V2 |
| B2 | v3 opened v2.4's faketraveler.db at a lower schema version → crash on upgrade | V20 |
| B3 | force stop leaves test providers behind; UI said "Start" while phone stayed on fake location | V6 |
| B4 | GPX with undeclared xmlns prefix → bare RuntimeException from KXmlParser → crash | V18, parser not namespace-aware |
| B5 | "geo:0,0?q=lat,lon(label)" read as null island | CoordinateParser pattern order |
| B6 | undo after swipe restored the row as dismissed → deleted again | BookmarkRow state not saveable |
| B8 | MapLibre on an ES 2-only device (budget Android 8) → SIGSEGV at launch | V24 |
| B7 | style replaced while live tick wrote to the old one → IllegalStateException | V22 |
