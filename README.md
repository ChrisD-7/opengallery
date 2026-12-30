# OpenGallery

Open-access museum & library wallpaper curator for Android.

OpenGallery curates public-domain (CC0) artworks based on your personal taste—across **The Metropolitan Museum of Art**, **Cleveland Museum of Art**, **Library of Congress**, and **Smithsonian Open Access**—and rotates your phone's Home and Lock screen wallpaper automatically.

**Website & APK Download:** https://chrisd-7.github.io/opengallery/  
**Latest Release APK:** https://github.com/ChrisD-7/opengallery/releases/latest/download/opengallery.apk

---

## Repository Structure

- `pipeline/` — Python curation CLI (`curate.py`) that queries all 4 open-access APIs and outputs normalized metadata (`catalog.json`) with direct museum CDN URLs. **No artwork binaries are committed to Git.**
- `android/` — Kotlin + Jetpack Compose + WorkManager Android app (`com.chris.opengallery`) with live multi-source Taste Curation, center-crop display fitting, and scheduled wallpaper rotation.
- `docs/` — Static product website (GitHub Pages) featuring an interactive collection filter and direct APK download.

## Python Curation Pipeline

```bash
pip install -r pipeline/requirements.txt
python pipeline/curate.py \
  --query "Raphael,Botticelli,Titian,Rembrandt,El Greco" \
  --sources met,cma,loc,smithsonian \
  --orientation portrait \
  --limit 28 \
  --out android/app/src/main/res/raw/catalog.json
```

## Build Android APK

```bash
cd android
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Install on a connected device:

```bash
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

## License

MIT License — see [LICENSE](LICENSE). All curated artworks are verified CC0 / Public Domain via their respective museum open-access APIs.
