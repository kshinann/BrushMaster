# BrushMaster 书法 — Chinese brush calligraphy trainer (Android)

Kotlin + Jetpack Compose. Min Android 8.0 (API 26), target API 35.

## Features
- **4 levels, 23 lessons**: 8 basic strokes (永字八法 movements) → 一 二 三 十 人 大 → 口 日 中 山 木 小 → 王 天 永.
  Each level needs 50% of the previous level's stars to unlock.
- **3 practice modes**: 描红 Trace (faded model + numbered start/arrow hints), 临摹 Copy (model beside the grid), 默写 Memory (4-second preview).
- **Pressure sensitivity**
  - Stylus (S Pen / active pen): real hardware pressure, including high-rate historical samples.
  - Finger: estimated from contact size, the device's touch pressure and stroke speed (slow = heavy).
  - Auto-detect with palm rejection: once a stylus touches, finger touches are ignored.
  - Calibration screen (light vs firm) and a sensitivity curve slider.
  - Ink width follows pressure live; a 力 meter shows your pressure vs the ideal target at that point in the stroke ("Press harder ↓ / Lighter ↑").
- **Scoring per stroke**: shape accuracy, pressure control (vs each stroke type's ideal profile — 起笔/行笔/收笔), stroke order & direction, flow. 0–3 stars.
  After checking, a pressure map colours your ink (blue = too light, red = too heavy) and each stroke gets a pressure chart and written tips.
- **Progress history**: stars, attempts, practice days, score/pressure trend chart, recent attempts.

## Build the APK
**Option A — GitHub (no setup):** push this folder to a GitHub repo. The included workflow
(`.github/workflows/build-apk.yml`) runs the unit tests and builds the APK. Open the **Actions** tab → latest run →
download **BrushMaster-apk** → install `app-release.apk` (or `app-debug.apk`) on your phone (allow "install unknown apps").

**Option B — Android Studio:** File → Open → this folder → let Gradle sync → Run ▶ (or Build → Build APK(s)).

**Option C — command line** (Android SDK + JDK 17 installed): `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`.

The release APK is signed with the debug key for easy installing. Use your own signing key before publishing to Google Play.

## Code map
- `engine/Geometry.kt` resampling, distance, progress along a stroke
- `engine/PressureModel.kt` stylus/finger pressure, calibration, sensitivity curve
- `engine/Scorer.kt` per-stroke scoring + feedback, practice modes and star cut-offs
- `data/Lessons.kt` stroke types with ideal pressure profiles, characters, levels (add more lessons here)
- `data/ProgressStore.kt` scores, history, settings (SharedPreferences)
- `ui/` Compose screens: home, level, practice canvas, results, progress, settings, calibration
- `app/src/test/.../ScorerTest.kt` scoring unit tests

### Adding a character
Add a `Lesson` in `Curriculum.levels`: list its strokes in the correct order, each with a `StrokeType` and its path
points in a 0..1 box (x right, y down). The pressure profile for turns and hooks follows the real corner positions automatically.
