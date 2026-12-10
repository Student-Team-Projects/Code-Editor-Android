# Mouse drag selection doesn't auto-scroll past the editor edge

**Severity:** minor (you can't drag-select more than one screen).

**Found:** `monaco-editor` @ `47f8a05`.
**Status @ `UI` `1d1e68c`:** still applies (the custom `pointermove` handler is still active for the mouse).
**Status @ `feat/git-log` `6c8996d`:** needs re-verification. `6c8996d` scrolls while the pointer is within 40 px of the editor's top or bottom edge.

## Reproduction
`adb shell input mouse swipe 1000 500 1700 1500 2500`: drag from line 12 to below the editor's bottom edge (into the bottom toolbar).
→ The selection stops at the last visible line (≈35) and the editor doesn't scroll.
A drag that stays inside the viewport works fine.

## Likely cause
The custom `pointermove` handler calls `getTargetAtClientPoint`, which returns null outside the editor, so nothing updates.
It also overrides Monaco's own drag selection, which normally auto-scrolls.
`selectstart` preventDefault may also stop Monaco's mouse-drag machinery.

## Fix idea
Remove the mouse part of the custom handler; Monaco already handles mouse selection on a WebView with a mouse.
