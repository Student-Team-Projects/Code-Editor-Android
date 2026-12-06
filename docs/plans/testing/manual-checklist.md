# Manual checklist for editor changes

These depend on real fingers, a real IME (Gboard, Samsung keyboard), feel or timing, so they're poorly covered by e2e. Run them on a **physical device** too, not only the emulator.

`(agent)`: an agent can check it with adb ([setup.md](setup.md)). `(human)`: needs real fingers, a real IME or a judgement of feel.

## Touch
- [ ] (human) Swipe/fling scroll in a 5000-line file: smooth, no selection appears, the keyboard doesn't pop up.
- [ ] (agent) Scroll, then type: only the cursor position changes, no text replaced.
- [ ] (agent) Tap places the cursor where the finger is (also after scrolling, and with the keyboard open → resized viewport).
- [ ] (agent) Double-tap selects the word under the finger; long-press gives a usable selection + copy/paste UI.
- [ ] (human) Pinch zoom / `mouseWheelZoom` doesn't break layout.

## Soft keyboard (IME)
- [ ] (human) Gboard autocorrect / suggestion strip / swipe typing don't duplicate or eat characters.
- [ ] (human) Composition (e.g. Polish diacritics via long-press, CJK if anyone cares) commits correctly.
- [ ] (human) Backspace held down in a large file; Enter with the suggestion widget open.
- [ ] (agent) The editor resizes correctly when the keyboard opens/closes; the cursor stays visible.

## Hardware keyboard + mouse (DeX / tablet)
- [ ] (human) Fast typing (real fingers, ~10 keys/s): nothing lost, Enter always inserts a newline.
- [ ] (agent) Ctrl+Z / Ctrl+Shift+Z undo word groups correctly, also after a paste and after a file switch.
- [ ] (human) Shift+click extends the selection; double/triple click; drag past the edge auto-scrolls.
- [ ] (human) Mouse wheel and scrollbar dragging.

## Files
- [ ] (agent) Type → immediately switch file / Save / Exit: everything is on disk (`adb shell cat`).
- [ ] (agent) Rapidly tap between two files while typing: no file ever gets the other's content.
- [ ] (agent) Autosave off really means off, through several file switches and a theme change.
- [ ] (agent) A newly opened file starts at the top with no selection; going back to a file is acceptable either way.
- [ ] (agent) Open via the "Open" picker from Downloads/Drive: language detection, saving back.
- [ ] (agent) Rotate / background the app / low-memory kill: text not lost (WebView recreated?).

## Offline
- [ ] (agent) Airplane mode at start: the local Monaco loads, suggestions work, no CDN wait.
