# OSMTracker — REA Pass 2 (deep pass) for Sovereign Atlas Engine

- **Date checked:** 7 Dec 2026
- **App:** OSMTracker for Android — `labexp/osmtracker-android`, `net.osmtracker`
- **HEAD checked:** `cd7ab13d30a2d8e706731a312dfa4aa3f0c860df` — "Merge version 2026.11 from labexp/develop", 2026-11-29 12:13:52 -0600; tags `v2026.11` and `nightly` point at HEAD (per the clone output).
- **Clone:** `~/workspace/atlas-rea/src/osmtracker-android` (read-only, depth-1 clone).
- **Atlas reference:** GhostMan612/Sovereign-Atlas-Engine, main `a937bd2`. Lens: adversarial audit 4 Dec 2026 + `~/workspace/atlas-reconciliation/PROGRESS.md`.
- **Method:** read-only research. No builds, commits, pushes, PRs, merges. No code copied into any repo; patterns described in own words only.
- **Procedural note (read first):** the `git clone` exec tripped an execution-risk flag. The clone had already completed before the flag fired, so the checkout above is the real one — but per the standing hard-stop rule I ran **no further exec/git/grep/build commands** on it. Everything below was verified by plain file reads only. Consequence: citations are **file-level, not file:line** (the read tool emits no line numbers and repo-wide grep was not run), and any claim marked "repo-wide" below is **untested**, not verified. No HTTP 429 was hit (no API calls were needed after the clone).

## 1. License verdict — GPL-3.0, verified live in the tree

- **Verdict: GPL-3.0 (GPLv3). Ideas/generic patterns may be reimplemented; code must NOT be pasted into Atlas. Atlas has no LICENSE file (all rights reserved by default), so any OSMTracker-derived structure needs a clean-room rewrite from the idea, not the code — same posture as OsmAnd/Meshtastic in pass 1.**
- Evidence (read, not API SPDX):
  - `COPYING` at repo root is the full verbatim GNU GPL v3 text ("Version 3, 29 June 2007", FSF). There is **no** file named `LICENSE` at root; `COPYING` is the license file.
  - `LICENSES` (repo root) is a third-party-notices file, not the app license: reused osmdroid code under LGPL-3.0, slf4j under MIT, OSM map tiles CC-BY-SA 2.0, two beep sounds under CC Sampling+ 1.0.
  - Release process (`docs/RELEASING.md`) confirms F-Droid builds from the tagged source — consistent with a GPL app.
- Atlas implication: the GPL posture matters twice — (a) OSMTracker patterns are ideas-only for Atlas, (b) its osmdroid dependency is LGPL, so Atlas (MapLibre, not osmdroid) gains nothing licensable here; there is no permissive-licensed track-recording library to lift.

## 2. Track recording model (verified)

Source: `app/src/main/java/net/osmtracker/service/gps/GPSLogger.java`, `app/src/main/java/net/osmtracker/db/DataHelper.java`, `app/src/main/java/net/osmtracker/db/DatabaseHelper.java`, `app/src/main/java/net/osmtracker/db/TrackContentProvider.java`, `app/src/main/java/net/osmtracker/db/model/{Point,TrackPoint,WayPoint,Track}.java`.

- **Storage is SQLite via a ContentProvider, not files.** Four tables, DB version 20 (`DatabaseHelper.java`): `trackpoint`, `waypoint`, `track`, `note` (notes added v18, segments v19). Trackpoints carry: lat/lon (not null), speed, elevation, accuracy, timestamp (long, not null), compass, compass accuracy, atmospheric pressure, `seg_id` (not null, default 0). Indexes exist on `trackpoint(track_id)` and `waypoint(track_id)` only.
- **Track/segment model:** a track is a row with name/description/tags (comma-joined string, not a table), OSM visibility (`Trackable`/`Identifiable`, default `Identifiable`), start date, active flag, export date, OSM upload date. **Segments:** each `startTracking()` sets `currentSegmentId = max(seg_id for track) + 1`; every trackpoint stores its segment id. A resumed/restarted recording therefore starts a new `<trkseg>` on export rather than appending to the old one — the pause/resume boundary is data, not just UI.
- **Fix source is `LocationManager.GPS_PROVIDER` only.** No `NETWORK_PROVIDER`, no Fused Location Provider, no GNSS-measurements API in the files read. `requestLocationUpdates(GPS_PROVIDER, interval, minDistance, listener)` is registered once in `GPSLogger.onCreate()` and never re-registered. Upside for Atlas: recording is fully offline-capable (no network needed for fixes). Downside: no fallback when GPS is unavailable; first-fix wait is unbounded except for the accuracy gate below.
- **Throttling is three-stage, all preference-driven** (`OSMTracker.java` defaults):
  1. `LocationManager` min-time/min-distance (`gps.logging.interval`, default `"0"` s; `gps.logging.min_distance`, default `"0"` m).
  2. `GPSLogger.onLocationChanged()` re-checks wall-clock elapsed time against the interval (`lastGPSTimestamp + interval < now`) — a second gate, because the OS may deliver faster.
  3. Optional distance-vs-accuracy drop: if `gps.logging.dist_gt_accuracy` (default false), a fix whose distance from the last fix is ≤ its own accuracy is discarded.
- **Start-accuracy gate:** fixes are discarded until one satisfies `gps.start.accuracy` (default `"0"` = gate open). If the device reports no accuracy at all, the gate opens anyway (explicit never-stuck guard). The gate is a latch — once satisfied it stays open for the session.
- **Timestamps — GPS clock by default.** `DataHelper.track()/wayPoint()/trackNote()` store `location.getTime()` unless pref `gps.ignoreclock` (default false) is set, in which case `System.currentTimeMillis()`. This is a deliberate design choice (GPS time survives a wrong device clock) and the exact opposite default from most apps. Atlas note: if Atlas ever imports OSMTracker GPX, its timestamps are GPS-clock; if Atlas records with the OS clock, the two are not directly comparable at sub-second level — and see §3 on export precision loss.
- **Per-fix enrichment captured at write time:** elevation only `if (location.hasAltitude())`, accuracy only `if (location.hasAccuracy())`, speed only `if (location.hasSpeed())` — nulls are preserved as nulls, not zero-filled. Compass heading stored only if azimuth in [0, 360); invalid azimuth (`-1`) stores nothing. Barometric pressure stored only if non-zero. **This null-preserving discipline is the single best pattern in the file for Atlas's track module: never invent a 0 elevation/accuracy.**
- **Counts are derived, not stored per-point:** trackpoint/waypoint/note counts and max segment id are computed by subqueries in `TrackContentProvider`'s track projection — no counter-maintenance bugs possible.
- **Fragility noted (verified in code, untested at runtime):** `DataHelper.wayPoint()` logs `location.getExtras().getInt("satellites")` with no null check on `getExtras()` — as read, a fix with null extras would throw before the waypoint insert. `DataHelper.getTrackById()` calls `moveToFirst()` with no empty-cursor guard. Both are worth Atlas *avoiding*, not copying.
- **No dedup / no smoothing / no outlier rejection** in the recording path as read: every fix passing the three gates is stored verbatim. Atlas's track module should not cite OSMTracker as precedent for filtering — it does none.

## 3. GPX export — what it writes (verified)

Source: `app/src/main/java/net/osmtracker/gpx/ExportTrackTask.java` (base writer), `ExportToStorageTask.java`, `ExportToTempFileTask.java`, `ZipHelper.java`.

- **Format:** hand-built string writer (`BufferedWriter` + `FileWriter`), GPX 1.1, `creator="OSMTracker for Android™ - https://github.com/labexp/osmtracker-android"`. No XML serializer, no schema validation on write. Metadata: `<name>` (if non-empty), `<keywords>` one per comma-split tag, `<desc>`. Waypoints first, then one `<trk>` with `<trkseg>` split on segment-id change.
- **Altitude kept, null-aware (contrast with Atlas A1):** `<ele>` written only when the column is non-null, for both `<trkpt>` and `<wpt>`. OSMTracker never drops altitude at export; Atlas's A1 fix (carry `elevation_m`) is the same shape.
- **Accuracy handling — three user-selectable shapes, all opt-in, default OFF:** pref `gpx.accuracy` defaults to `none`. Options: append `" (<accuracy> m)"` to the waypoint `<name>`, or put it in `<cmt>`. Trackpoints never get accuracy in `<name>`/`<cmt>`; accuracy goes to `<extensions>` (see below) when present.
- **HDOP is a known-false approximation — do NOT copy.** If `gpx.hdop.approximation` (default false) is on, `<hdop>` = `accuracy / 4`, with `OSMTracker.HDOP_APPROXIMATION_FACTOR = 4` and an in-code comment stating "The value is totally false (!)". If Atlas imports `<hdop>`, it must treat OSMTracker-originated values as accuracy/4, not as real DOP. If Atlas exports `<hdop>`, it should not imitate this.
- **Compass/pressure/speed live in un-namespaced `<extensions>`:** `<accuracy>`, `<speed>`, `<compass>`, `<compass_accuracy>`, `<baro>` (pressure formatted to 1 decimal, hPa) are emitted as bare children of `<extensions>` with **no extension namespace declared** — a strict GPX parser that requires namespaced extensions would reject or ignore them. Compass output mode is a pref (`none` default; `comment` puts heading+accuracy in `<cmt>`; `extension` puts them in `<extensions>`). **Atlas import note:** Atlas's GPX import should tolerate un-namespaced extension children (ignore unknown, keep known) — OSMTracker files are a live example of this in the wild.
- **Waypoints:** `<wpt>` with lat/lon, `<ele>` if present, `<time>`, `<name>` in CDATA, `<link href="...">` (URL-encoded) + `<text>` when a media file is attached, `<sat>` (satellite count) if present, optional `<hdop>`, compass/baro extensions as above. Waypoint media files are renamed to the fix timestamp (`yyyy-MM-dd_HH-mm-ss` + original extension, up to 20 collision retries with numeric suffix) and **copied into the export directory** alongside the GPX.
- **Notes are NOT exported.** The `note` table has no writer in `ExportTrackTask` — text notes recorded in the field silently vanish from the GPX. (Whether notes upload separately to OSM is a different path, `UploadToOpenStreetMapNotesTask`, not traced.) Atlas should not treat OSMTracker GPX as a complete record of a field session.
- **Timestamps lose sub-second precision on export:** point times are formatted `yyyy-MM-dd'T'HH:mm:ss'Z'` (UTC, no fractional seconds) although the DB stores epoch millis. Two fixes in the same second become indistinguishable in the file. Atlas's exporter should keep fractional seconds if it wants round-trip fidelity.
- **No escaping of `<name>`/`<desc>`/tags in metadata** (written raw, unlike `<name>` in track/waypoint bodies which use CDATA): a track name containing `<` or `&` would produce malformed XML. Atlas's exporter must escape or CDATA-wrap metadata text — OSMTracker is the negative example.
- **Export destinations:** `ExportToStorageTask` writes to `Documents/<storage-dir>` (`/osmtracker` default), one directory per track by default (`gpx.directory_per_track`, default true), filename from pref (`name_date` default) with a blacklist sanitizer (`[ '" / \ * ? ~ @ <>]` → `_`, `:` → `;`) plus unique-name de-duping; export date is stamped back into the track row. `ExportToTempFileTask` writes a media-less GPX to the app cache dir for upload/share flows and does **not** stamp the export date. `ZipHelper.zipCacheFiles()` bundles GPX + all track media into a cache-dir ZIP (skips subdirectories and existing `.zip` files; returns null on IO error).
- **Progress/errors:** export runs on `AsyncTask` with a spinner-then-horizontal progress dialog (1% updates); failure shows an alert dialog with the exception message and a toast on success. No checksum, hash, or integrity manifest is written alongside the GPX (cf. Atlas B7/P8 — OSMTracker offers no precedent; Atlas's manifest-hash idea remains an addition).
- **No GPX import exists** in the files read (export-only app). Atlas's import side has no OSMTracker model to compare against.

## 4. Waypoint / note handling (verified)

- **Waypoints are UUID-keyed, media-linked POIs.** Created by broadcast intents (`INTENT_TRACK_WP` etc.) from `TrackLogger`; the service re-reads `getLastKnownLocation(GPS_PROVIDER)` at tap time rather than using the last logged fix (comment in code: the logging interval may make the last fix very old). Each waypoint insert **also inserts a trackpoint at the same location** (same fix, same segment) — so the track line always passes through its waypoints.
- **Waypoint fields:** lat/lon, elevation/accuracy/compass/pressure (same null-preserving rules as trackpoints), name, link (media filename), UUID, satellite count. Update is by UUID (`updateWayPoint`); delete by UUID **also deletes the linked media file** from the track directory.
- **Notes are a separate, thinner record:** `note` table holds lat/lon, timestamp, name (text), UUID, OSM upload date — **no elevation, no accuracy, no speed, no link**. Notes are text-only by design (voice notes become audio-file waypoints instead). Update/delete by UUID, same as waypoints.
- **Waypoint creation surfaces:** text note dialog, voice recording (`.3gpp`, duration pref default 2 — units not verified), still photo (camera or gallery, `.jpg`), and user-defined button layouts (custom XML layouts with tag buttons; layout names are auto-added as track tags plus a literal `osmtracker` tag on stop). The button-layout system is the app's signature feature and has no Atlas analogue — noted, not mapped.
- **Media storage:** per-track directory under `getExternalFilesDir(null) + "/osmtracker/track<id>"`. No per-file hashing or integrity check on read.

## 5. Background / battery behaviour while recording (verified in the two files that decide it)

Source: `GPSLogger.java` (full read), `AndroidManifest.xml` (full read), `TrackLogger.java` (full read).

- **Foreground service, location type, START_STICKY.** `GPSLogger` is declared `android:foregroundServiceType="location"`, calls `startForeground(NOTIFICATION_ID, notification)` in `onStartCommand()`, returns `START_STICKY`. Notification is `IMPORTANCE_LOW`, shows the track id, taps back into `TrackLogger`. Manifest declares `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `POST_NOTIFICATIONS`.
- **No WakeLock. No Doze/battery-opt handling in the files read.** `GPSLogger.java` contains no `PowerManager`/`WakeLock` reference; the manifest contains no `WAKE_LOCK` permission and no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`. The app relies entirely on the foreground-service + `LocationManager` updates to survive backgrounding. (Repo-wide grep was not run after the flag stop, so this is "not found in the service or manifest", not a proven repo-wide absence — but those are the two places such handling would have to live to matter.)
- **Service lifecycle is decoupled from the activity (the C8-relevant split):** `TrackLogger.onResume()` starts + binds the service (bind with flags `0`, deliberately *not* `BIND_AUTO_CREATE`, so unbinding does not kill it); `onPause()` unbinds always, and stops the service only if not tracking — if tracking, the service keeps running with only the notification. `GPSLogger.onDestroy()` saves (marks track inactive) if still tracking. `onUnbind()` self-stops only when not tracking. Recording state therefore lives in the service + DB, not in the activity.
- **Sensors are registered twice, independently:** `GPSLogger.onCreate()` registers its own `SensorListener` + `PressureListener` (barometer only if pref `gpx.use_barometer`, default false); `TrackLogger` registers *separate instances* of the same listeners for the on-screen heading display, and unregisters them in `onPause()`. The service's instances survive rotation/background; the activity's do not. Heading is therefore recorded even with the screen off / activity dead, as long as the service lives.
- **Keep-screen-on is a user pref, not a recording requirement:** `VAL_UI_DISPLAY_KEEP_ON = true` default; `TrackLogger` and `DisplayTrackMap` set `setKeepScreenOn()` from it. Recording does not depend on the screen staying on.
- **No background-location rationale / no Play policy justification in-tree** for `ACCESS_BACKGROUND_LOCATION` (verified: manifest has no comment; no justification doc found in files read). Atlas D14 is the parallel finding (Atlas *does* declare `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`); OSMTracker shows the lighter posture — foreground-service location + background-location permission, no battery-opt request — which is the shape Atlas's D14 fix could cite if it drops the permission.
- **Untested (no device run):** actual Doze behaviour, whether fixes keep arriving in Doze with only a foreground service on current Android, battery drain of the default 0 s/0 m interval, and behaviour when the user revokes background location mid-track.

## 6. Sensors — heading and barometer (verified)

Source: `listener/SensorListener.java`, `listener/PressureListener.java`.

- **Heading:** deprecated `Sensor.TYPE_ORIENTATION` is the default path (`USE_ORIENTATION_AS_DEFAULT = true`); the accelerometer+magnetometer fallback (`getRotationMatrix` + `remapCoordinateSystem` + `getOrientation`) exists but is only used when `use_orientation` is false. All listeners use `SENSOR_DELAY_NORMAL`. **No deadband, no smoothing, no throttle:** every sensor event recomputes azimuth and the latest value is sampled verbatim at fix-write time (`sensorListener.getAzimuth()`). Contrast with OsmAnd/Organic Maps/Meshtastic (all ~1° deadband / throttling, pass 1 §2.4): OSMTracker is the outlier — raw heading, no filtering. Atlas C15 (1° deadband) should *not* cite OSMTracker as support; it is a counter-example of unfiltered heading.
- **Heading validity:** azimuth is only stored if `valid` and in [0, 360); otherwise `-1` and nothing stored. Accuracy stored is the `SENSOR_STATUS_*` enum value, not degrees — a consumer must not interpret it as an angular error.
- **Barometer:** `TYPE_PRESSURE`, `SENSOR_DELAY_NORMAL`, last value held (`last_atmospheric_pressure_hPa`, initial 0 = "no reading" sentinel, hence the `pressure != 0` store guard). No altitude-from-pressure computation anywhere in the files read — pressure is recorded raw for later use.
- **GNSS status UI:** `GpsStatusRecord` (layout) listens to `GnssStatus` for the satellite-bars display; satellite count per waypoint comes from `Location.getExtras().getInt("satellites")` (see fragility note in §2).

## 7. Offline behaviour and tile/map handling (verified)

Source: `activity/DisplayTrackMap.java`, `activity/DisplayTrack.java` (existence), `app/build.gradle`.

- **Recording, storage, export, and GPX writing are fully offline** — no network call exists in `GPSLogger`, `DataHelper`, or `ExportTrackTask` as read. The only network paths are OSM/GitHub upload tasks (not traced) and tile fetching.
- **Map is online-only osmdroid; there is no offline pack system.** Dependency: `org.osmdroid:osmdroid-android:6.1.20`. `DisplayTrackMap` picks a tile source by pref (`MAPNIK` default; CyclOSM added as a custom `XYTileSource`, zoom 0–18, `.png`, three subdomains) via `TileSourceFactory`, with fallback to the default source on an invalid name. `Configuration.getInstance().load(this, prefs)` gives osmdroid its default on-disk tile cache — that cache is the *only* offline map behaviour, and it is incidental (previously-viewed tiles), not a pack/download manager. **No MBTiles, no PMTiles, no tile-download UI, no pack manifest, no quota, no integrity check** in the app code read. Atlas B2/B7/B9 have no OSMTracker analogue; OsmAnd/Meshtastic remain the references.
- **Offline fallback exists at the UI level:** `DisplayTrack` (track-only, no map background) is used unless pref `ui.displaytrack.osm` is set; the map view is opt-in, not the default. That "render the data with no basemap at all" fallback is a small, copyable posture for Atlas's no-pack state.
- **Live track rendering is incremental and cheap:** `DisplayTrackMap` registers a `ContentObserver` on the trackpoints URI and fetches only rows with `id > lastTrackPointIdProcessed`, appending to a polyline (segments split on `seg_id` change); the map recentres on the last point when `centerToGpsPos` is set, and a touch-drag clears it. Worth noting for Atlas's live-track overlay: the "last-id watermark" is a simpler incremental-load shape than re-querying the whole track.

## 8. Lifecycle / rotation during recording — C8 (verified)

Source: `AndroidManifest.xml`, `activity/TrackLogger.java`, `activity/DisplayTrackMap.java`, `service/gps/GPSLogger.java`.

- **TrackLogger survives rotation by *not* being recreated:** manifest declares `android:configChanges="orientation|screenSize|screenLayout|keyboardHidden|smallestScreenSize"` for `TrackLogger` (the only activity with a `configChanges` attribute in the manifest as read). Rotation therefore does not destroy the activity at all.
- **What little state is saved is minimal:** `onSaveInstanceState()` stores only two booleans (`isTracking`, `buttonsEnabled`); `currentTrackId` is *not* saved — it comes from the launch intent, and `onNewIntent()` updates it. The recording itself is service-owned (§5), so rotation cannot interrupt a track even in principle.
- **DisplayTrackMap does the opposite, and does it properly:** no `configChanges`; it saves zoom, scroll X/Y, centre-to-GPS flag, and zoomed-to-track flag in the Bundle, and persists the last zoom level to `SharedPreferences` in `onStop()` for cross-restart restore. Two patterns in one app: config-change suppression for the recording screen, Bundle+prefs for the map screen.
- **Atlas C8 mapping:** Atlas's P21 fix (forward `onSaveInstanceState`/`onCreate(Bundle)` into the `MapView`, persist camera+selection) matches the DisplayTrackMap half. The TrackLogger half is the stronger precedent for Atlas's *track-recording* surface: make recording continuity independent of the activity entirely (service + DB), so rotation survival is structural, not saved-state luck. Note Atlas already has a `track/` module and a foreground-service manifest footprint (audit "Verified correct" manifest note) — the OSMTracker split is a confirmation, not a new gap.

## 9. Release / packaging — D-track (verified)

Source: `app/build.gradle`, `docs/RELEASING.md`, `gradle.properties`.

- **D1 — targetSdk 36, compileSdk 36, minSdk 25** (`app/build.gradle`). OSMTracker already clears the API-36 bar Atlas's D1/P3 is chasing. Java 17, Kotlin stdlib, `multiDexEnabled true`.
- **D2 — no minified release ever built:** `release { minifyEnabled false; proguardFiles ... }` — the ProGuard file is listed but shrinking is off. Same gap as Atlas D2; OSMTracker is a negative example, not a precedent.
- **D3 — no 16 KB evidence:** no `ndkVersion`, no `max-page-size`, no `packagingOptions.jniLibs`, no zipalign check in `app/build.gradle` or `gradle.properties` as read (and the app ships no native code of its own — only the osmdroid AAR). Same gap as Atlas D3; no precedent.
- **D4 — versioning is date-derived, semi-single-source:** `versionName` = `new Date().format('yyyy.MM.dd')` at build time; `versionCode 75` is a hand-bumped literal ("should be increased after each release"). Release flow (`docs/RELEASING.md`): PR `develop` → `master`, manual changelog, signed AAB built in Android Studio (keystore explicitly *not* in repo), Internal-testing track first, ≥1 week soak, promote to Production, then tag `yyyy.MM` on `master` and attach a signed APK to the GitHub release; F-Droid picks up the tag. The date-derived `versionName` is the precedent worth citing for Atlas D4/P25 (one computed version, not four literals); the hand-bumped `versionCode` and Studio-built AAB are the parts Atlas should *not* imitate (no CI-built release artifact, no hash manifest — cf. Atlas D5/D7).
- **No CI release evidence was verified:** the `.github` workflows were not read (directory listing via the read tool did not surface them and exec was stopped); CI/release-evidence claims are **untested** here.

## 10. Mapping to Atlas audit findings

| Atlas finding | OSMTracker pattern | Value to Atlas |
|---|---|---|
| A1 altitude discarded at parse (fixed on Atlas main per pass 1) | Altitude kept end-to-end, null-preserving, `<ele>` iff non-null | Confirmation only. Atlas already matches. |
| A2 styles / G1 style model | GPX export has no styles at all; no style model to copy | None. OM remains the G1 reference. |
| A3 SchemaData / A4 NetworkLink | Nothing equivalent — export-only, no KML, no extensions schema | None. |
| A5 vertex cap (silent truncation) | No cap anywhere in recording or export as read | Negative confirmation: OSMTracker also has no cap/signal; Atlas P15's truncation accounting is ahead. |
| A-track GPX export side (Atlas imports GPX; OSMTracker is the clean-exporter reference) | Null-preserving fields, segment-split `<trkseg>`, UTC `ss`-precision times, un-namespaced `<extensions>`, known-false HDOP/4, metadata not escaped, notes not exported | **Highest-value section.** Atlas import should tolerate un-namespaced extensions + HDOP/4; Atlas export should keep fractional seconds, escape metadata, and not imitate HDOP/4. |
| C8 rotation drops map state (P21) | Recording screen: `configChanges` + service-owned state. Map screen: Bundle (zoom/scroll/flags) + zoom in prefs | Confirmation + the structural point: recording continuity belongs in the service/DB, not saved state. |
| C15 heading throttle | No deadband, no smoothing, `SENSOR_DELAY_NORMAL`, raw sample at fix time | Counter-example. Three other apps agree on ~1°; OSMTracker does not. Do not cite it for C15. |
| D1 targetSdk 36 | Already 36 / compile 36 | Precedent that 36 is shippable in this app class. |
| D2 minified release | `minifyEnabled false` | Negative example; same gap as Atlas. |
| D3 16 KB alignment | No NDK/flag/check | No precedent. |
| D4 single version source | Date-derived `versionName`, hand-bumped `versionCode` | Half-precedent: computed name good, manual code bad. |
| D5/D7 release graphs + evidence | Manual Studio AAB, no CI artifact/hash manifest verified | No precedent; untested (workflows not read). |
| D14 battery-opt permission | No `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, no `WAKE_LOCK`; foreground-service-only | Supports the "drop the permission" side of Atlas D14/P29. |
| B2/B7/B9 tile packs | No pack system; online osmdroid + incidental tile cache; track-only view as offline fallback | None for packs; the no-basemap fallback posture is copyable. |
| Issue #16 Meshtastic licensing | No mesh code at all | None. |
| Track module (Atlas `track/`, not an audit finding) | SQLite+ContentProvider model, segment-per-resume, three-stage fix gating, start-accuracy latch, GPS-clock timestamps, null-preserving enrichment | The main transferable design: segment-on-resume and null-preserving fields are directly adoptable shapes. |

## 11. What remains unverifiable

- **Repo-wide negatives** (no WakeLock/Doze handling, no GPX import, no tile-download manager, no 16 KB flag anywhere): verified only in the files read in full (`GPSLogger.java`, `AndroidManifest.xml`, `app/build.gradle`, `ExportTrackTask.java`, `DisplayTrackMap.java`); a repo-wide grep was not run because exec stopped after the flag. Treat as *not found in the decisive files*, not proven absent.
- **Runtime behaviour:** Doze survival, battery drain at default 0 s/0 m interval, first-fix latency, `getExtras()`-null crash (§2), malformed-XML export with `<` in a track name, sub-second timestamp collision — none run on device; all untested.
- **CI/release evidence:** `.github` workflows not read; whether CI builds, signs, or hashes anything is untested.
- **Upload paths** (OSM trace/note upload, GitHub upload) and the custom button-layout XML format were not traced; the notes-export gap (§3) is export-only.
- **Line numbers:** citations are file-level by necessity (see procedural note). A follow-up with exec restored could re-verify headline claims as file:line in minutes.

## 12. Verified / assumed / untested

**Verified (read in the cloned source at `cd7ab13`, 7 Dec 2026):**
- License is GPLv3 (`COPYING` full text; no root `LICENSE` file; `LICENSES` = third-party notices incl. osmdroid LGPL, slf4j MIT, OSM tiles CC-BY-SA).
- HEAD `cd7ab13`, 2026-11-29, tags `v2026.11` + `nightly`; `targetSdk 36` / `compileSdk 36` / `minSdk 25`; `versionCode 75`; `minifyEnabled false`; date-derived `versionName`.
- SQLite 4-table model, DB v20, segment-per-resume, GPS-provider-only fixes, three-stage gating, start-accuracy latch, GPS-clock timestamps by default, null-preserving elevation/accuracy/speed/compass/pressure.
- GPX 1.1 hand-written export: `<ele>` iff non-null, HDOP = accuracy/4 (commented "totally false"), un-namespaced `<extensions>` (`accuracy/speed/compass/compass_accuracy/baro`), UTC times without fractional seconds, raw (unescaped) metadata name/desc/tags, notes not exported, media copied to export dir, per-track dirs, filename sanitizer, export-date stamp (storage path only).
- Waypoints UUID-keyed with media link + satellite count; waypoint insert also inserts a trackpoint; delete removes the linked file; notes are text-only with no elevation/accuracy.
- Foreground location service, `START_STICKY`, `IMPORTANCE_LOW` notification, no WakeLock and no battery-opt permission in service/manifest; service-owned recording state; activity binds with flags `0`; sensors registered separately in service and activity.
- Heading from deprecated `TYPE_ORIENTATION` by default, `SENSOR_DELAY_NORMAL`, no deadband/smoothing; barometer last-value-held, pressure recorded raw.
- Map is online osmdroid (MAPNIK default + CyclOSM), no MBTiles/pack system; track-only `DisplayTrack` fallback when the map pref is off; incremental polyline via last-id watermark + `ContentObserver`.
- Rotation: `TrackLogger` via `configChanges` (no recreation); `DisplayTrackMap` via Bundle + persisted zoom.

**Assumed (reasonable, not directly verified):**
- The `v2026.11` tag on HEAD is the release named in the task (29 Nov 2026); the clone output named both tags at HEAD, and `RELEASING.md`'s tag format (`yyyy.MM`) matches.
- `getLastKnownLocation()` at waypoint-tap time returns a usable fix often enough for the feature to work as designed (code assumes it; no runtime check).
- The F-Droid/Play listings match this source (README badges only; listings not opened).

**Untested:**
- Everything in §11: repo-wide negatives, all runtime/device behaviour, CI workflows, upload paths, button-layout XML format.
