# Touch scrolling also selects text; typing afterwards replaces it

**Severity:** data loss. This is probably what "scrolling breaks with a lot of text" feels like.

**Found:** `monaco-editor` @ `47f8a05`.
**Status @ `feat/git-log` `6c8996d`:** applies again (regression). `4c5921c` fixed it by ignoring touch in the custom pointer handler; `6c8996d` rewrote the handler without that check. Reproduced on the emulator: two swipes in `Big.java` selected lines 43–45, and `input text Q` replaced them, which autosave then wrote to disk. No regression test yet: a candidate for the input-level E2E tests ([../../testing/e2e-recommendations.md](../../testing/e2e-recommendations.md)). The keyboard also opens on every touch: [keyboard-on-every-touch.md](keyboard-on-every-touch.md).

## Reproduction
1. Open `Big.java` and swipe up in the editor with a finger.
   → It scrolls 1:1, but the lines under the starting point end up selected (e.g. lines 26–28).
   Every swipe makes a new selection from where the finger went down.
2. Open `longline.js` (one 229 KB line, wrapped) and swipe down 3 times (`fling.sh 3 down`).
   → A huge range is selected.
3. Type one character (`input text Q`).
   → **The entire file content is replaced by `Q`.** On the next file switch, autosave writes it (longline.js became 2 bytes).

Every touch in the editor also focuses it and opens the soft keyboard, even when the user only wants to scroll.

## Likely cause
`index.html` custom pointer engine:
- `pointerdown` accepts `pointerType === 'touch'` and calls `setPosition` + `focus`;
- `pointermove` calls `setSelection(Range.fromPositions(startPos, target.position))` while the pointer is down.
  During a scroll the content moves under the finger, so the selection keeps growing.
- `touch-action: none` on html/body/#container, and `selectstart` preventDefault.

## Fix ideas
- Ignore `pointerType === 'touch'` in the custom handler; let Monaco's own touch gestures (tap = cursor, drag = scroll) work.
- Touch selection then needs a deliberate gesture (long-press + handles; see [../open/long-press-desktop-menu.md](../open/long-press-desktop-menu.md)).
- Don't `focus()` (which opens the IME) on touch-down, only on tap-up without movement.
