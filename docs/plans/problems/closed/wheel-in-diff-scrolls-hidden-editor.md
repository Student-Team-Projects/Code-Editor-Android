# The mouse wheel can't scroll the diff

**Severity:** minor (mouse users).

**Found:** `feat/git-log` @ `6c8996d`, by reading the code.
**Resolution:** doesn't apply. Once the diff showed again (`53ec7d4`), an injected mouse wheel scrolled it: Monaco handles the event on its own element before it reaches the `window` listener. `EditorInputTest.theMouseWheelScrollsTheDiff` keeps it that way.

## Suspected cause
`6c8996d` added a `wheel` listener on `window` in `index.html` that cancels the event and scrolls `window.editor`, even while the diff replaces it.

