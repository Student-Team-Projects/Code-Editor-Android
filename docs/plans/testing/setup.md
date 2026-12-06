# Test setup

Used to test branch `monaco-editor`, commit `47f8a05`.

## Fixtures (`/sdcard/Documents/montest/`, pushed with `adb push montest /sdcard/Documents/`)
```
Big.java        5002 lines, ~356 KB  ("public int methodN(int x) { return x * N + N%97; } // line N")
longline.js     one 229 KB line (array 0..39999), wraps into thousands of visual lines
Small.kt, notes.txt     a few lines, distinct content (spotting cross-file leaks)
sub/Inner.py, sub/deeper/deep.json     nesting
```
Generator: Python, 6 lines; see the session or just recreate it. **Re-push after every destructive test**: autosave writes broken editor content to disk.

## Scripts (`/data/local/tmp/`, run as `adb shell sh /data/local/tmp/X.sh`)
Coordinates are for Pixel Tablet landscape 2560x1600: editor ≈ x 791–2545, y 64–1408; 💾 = (2496,1480); tree rows at x≈105, y = 142 Big, 198 Small, 254 notes, 316 longline.
- `fling.sh N up|down`: N fast swipes (`input swipe … 60`).
- `typefast.sh N`: N × (`input text` + Enter).
- `burst.sh N`: N × one `input keyevent 29..54 66` call (fastest typing available).
- `racesave.sh`: type a marker, then tap 💾 immediately.
- `racewin.sh MARKER DELAY X Y`: focus editor, type, sleep DELAY, tap tree item, tap 💾. Sweep DELAY 0.0–0.5.
Verify on disk with `adb shell grep -c MARKER /sdcard/Documents/montest/FILE`.

## Gotchas
- Each `input` invocation has ~100–200 ms startup, so two `input tap` calls are *not* a double tap for the editor; send a real double-tap gesture instead. The file tree's 400 ms double-click does accept `adb shell "input tap X Y; input tap X Y"`.
- Hardware keys: `input keycombination 113 <key>` (Ctrl+…), `59 <key>` (Shift+…). Mouse: `input mouse swipe|scroll`.
- An APK installed from Android Studio may be signed differently from a command-line build: uninstall it first.
- WebView DevTools (`chrome://inspect`) allow `editor.getValue()` checks.
