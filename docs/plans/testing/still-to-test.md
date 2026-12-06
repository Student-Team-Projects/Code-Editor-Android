# Not covered yet

As of branch `monaco-editor`, commit `47f8a05`.

## Testing
- Physical device: the original "scroll breaks with lots of text" report didn't reproduce as a broken scroll on the emulator. Try on a real phone: slower CPU, real fling velocity, the keyboard open while scrolling, a file with 20k+ lines, the scrollbar thumb drag.
- Real soft-keyboard typing (Gboard): only `adb input` was used, and it bypasses most IME composition.
- Mouse: double/triple click, shift+click, scrollbar drag, right-click menu actions (does Paste work?).
- Long-press menu Copy/Paste actually reaching the Android clipboard.
- "Open" (single file picker), "Save as", "Create file", then edit and save; language detection for `msf:`/`document:` URIs.
- Theme switch, rotation and app backgrounding while there are unsaved edits.
- Termux screen interplay (none expected).

Answered since by reading the code: undo ([../problems/closed/undo-corrupts.md](../problems/closed/undo-corrupts.md)), git after editing ([../problems/closed/git-ignores-unsaved-edits.md](../problems/closed/git-ignores-unsaved-edits.md)), CDN vs local ([../problems/closed/cdn-tried-first.md](../problems/closed/cdn-tried-first.md)).

The fixing order is in [../problems/priorities.md](../problems/priorities.md).
