# ProGuard / R8 keep rules — P24 (audit findings D2, D3).
#
# Applied to the `release` build type in app/build.gradle, and inherited by
# `candidate` via `initWith release`, so :app:assemblePlayCandidate exercises
# the same shrunk path CI proves.
#
# What is kept here, and why:
# - MapLibre: the only native code in the app ships prebuilt inside
#   org.maplibre.gl:android-sdk:13.3.1. Its JNI entry points and style/source
#   classes are reached through the native layer; keep the whole SDK package
#   (plus the legacy com.mapbox package MapLibre 13.x still carries).
# - SQLDelight: generated database code (package com.sovereignatlas.atlas.db,
#   see sqldelight { databases { AtlasDatabase { packageName ... } } }) plus
#   the SQLDelight runtime, which the generated code calls into.
# - Wire: wire-runtime plus every generated Message subclass. Wire is used in
#   both :app and :atlas-sdk (atlas-sdk generates meshtastic.* with
#   boxOneOfsMinSize = 5000); the generated ADAPTER fields are looked up by
#   the runtime, so both the classes and the ADAPTER members are kept.
#
# Deliberately NOT kept here (covered elsewhere, verified 6 Dec 2026):
# - kotlinx-serialization-json (1.9.0 in :app, 1.7.3 in :atlas-sdk): used ONLY
#   through the tree API (Json.parseToJsonElement / JsonObject / JsonArray /
#   jsonPrimitive, ...). No @Serializable codegen anywhere — GeoJsonGeometry.kt
#   is deliberately NOT annotated — so every used class is a direct reference
#   R8 keeps as reachable. The library ships its own consumer rules.
# - Firebase (firestore/auth), Tink, DataStore/protobuf-lite, Compose,
#   lifecycle: each ships consumer ProGuard rules in its own AAR.
# - Manifest components (AtlasApplication, MainActivity, AtlasTacticalService)
#   and Intent class literals: kept by R8's default Android rules.
# - No Class.forName / ServiceLoader / getDeclaredMethod reflective loading
#   exists in :app or :atlas-sdk main sources (grep-verified 6 Dec 2026), so
#   there is no name-based reflective surface beyond the libraries above.
#
# If a release/candidate build fails at runtime with a ClassNotFoundException
# or a missing ADAPTER, the fix belongs here — name the class in the failure
# and add a targeted -keep, never a blanket -keep for the whole app.

# --- MapLibre (org.maplibre.gl:android-sdk:13.3.1) ---
-keep class org.maplibre.** { *; }
-keep class com.mapbox.** { *; }
# JNI-called methods on MapLibre classes.
-keepclasseswithmembernames class * {
    native <methods>;
}

# --- SQLDelight (app.cash.sqldelight:android-driver:2.1.0) ---
-keep class com.sovereignatlas.atlas.db.** { *; }
-keep class app.cash.sqldelight.** { *; }

# --- Wire (com.squareup.wire:wire-runtime:6.4.7) ---
-keep class com.squareup.wire.** { *; }
# Every generated message type (incl. meshtastic.* from :atlas-sdk) and the
# ADAPTER field the runtime resolves per message.
-keep class * extends com.squareup.wire.Message { *; }
-keepclassmembers class * extends com.squareup.wire.Message {
    *** ADAPTER;
}
-keep class meshtastic.** { *; }
