# Geo/MapLibre Master Handbook (Dec 2026)

Reference set handed over by Glenn, 4 Dec 2026. Keep in repo so any agent working the atlas can read the same source.

- `geo_maplibre_master_handbook_3_qzxe.pdf` — Geo/MapLibre master set, all 4 packs (coordinates/projections/GeoJSON/KML/GPX, offline tiles MBTiles/PMTiles/MVT/GDAL, MapLibre style/layers/offline, capstone)

Fit: this repo is the only one using both halves of the load-bearing split — MBTiles basemap layer vs KML overlay layer (rendered as GeoJSON at runtime). Keep that distinction exact.

Two corrections that override the handbook: its strict KML "no spaces after commas" rule contradicts the shipped parser — KmlStreamingParserV5.kt:632–638 splits on whitespace, splits on ',', trims each part — more lenient, correctly; do not regress it. And its "zero API-key lock-in / open-source" MapLibre claims must not be read as "ready to ship" — Meshtastic licensing is still the distribution blocker (issue #16).

Working notes (tuned to this repo): `~/workspace/research_notes/geo-maplibre-master-handbook-notes.md` on Phoenix's side.
