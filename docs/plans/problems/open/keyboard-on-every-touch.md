# The soft keyboard opens on every touch in the editor, scrolling included

**Severity:** minor. The keyboard covers half of the screen whenever the user only wants to scroll.

**Found:** `monaco-editor` @ `47f8a05`.
**Status @ `UI` `1d1e68c`:** still applies. `4c5921c` stopped the custom `pointerdown` handler from handling touch, but a separate `touchstart` listener on `#container` (`index.html`) still calls `editor.focus()`.

## Fix idea
Remove the `touchstart` listener and let Monaco focus on a tap. Alternatively, focus only on a tap that doesn't move (on `pointerup`).
