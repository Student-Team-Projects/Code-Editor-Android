# The mouse wheel can't scroll the diff

**Severity:** minor (mouse users).

**Found:** `feat/git-log` @ `6c8996d`, by reading the code. Not reproduced: the diff itself is broken ([DiffTabShowsNoDiff](diff-tab-shows-no-diff.md)).

## Cause
`6c8996d` added a `wheel` listener on `window` in `index.html` that cancels the event and scrolls `window.editor`, even while the diff replaces it.

## Fix idea
Attach the listener to `#container` only, or drop it: Monaco handles the wheel itself.
