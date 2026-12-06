# Autosave turns itself back on while the switch shows OFF

**Severity:** data loss (the user believes nothing gets written, and it is).
Not Monaco-specific, but it amplifies every other bug here.

**Found:** `monaco-editor` @ `47f8a05`.
**Resolution:** no longer applies: the autosave toggle lived in the unused Compose `MainScreen`. No regression test.

## Reproduction
1. Menu → Autosave → off. The switch shows off.
2. Switch to another file (no save happens, as expected).
3. Make a destructive edit (for example #5 or #4), then switch to another file again.
   → The destroyed content is written to disk (Big.java became 13 bytes). The menu still shows Autosave off.

## Likely cause
`MainScreen.kt`: `var autosaveState = true` is a plain local, not `remember { mutableStateOf(...) }`.
`MainScreen` reads `mainActivity.fileVM.fileUri.value`, so opening a file recomposes it and resets `autosaveState` to `true`.
The switch UI keeps its own state (`defaultAutosave` is only the initial value), so the two drift apart.

## Fix idea
Hoist it into remembered (or persisted, like `ThemeManager`) state and pass the same state to the switch.
