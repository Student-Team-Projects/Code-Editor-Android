# Double-tap selects the wrong word, or nothing

**Severity:** major.

**Found:** `monaco-editor` @ `47f8a05`.
**Status @ `UI` `1d1e68c`:** needs re-verification. Since `4c5921c` the custom multi-click logic runs only for mouse and pen, so touch double-tap is Monaco's own. The mouse path still has the timers.

## Reproduction (touch, `mobile_double_tap_on_screen`)
1. Tap on line 6 (`method5`), wait ~1 s.
2. Double-tap on line 10.
   → `method5` on **line 6** gets selected (the word at the *previous* tap position).
3. Another try: tap far away, wait, double-tap on line 6 → no selection, only the cursor moves.
4. A long-press shortly (<350 ms) after a double-tap counts as a triple click → the whole line is selected.

Mouse double-click was not tested separately (see [../testing/still-to-test.md](../../testing/still-to-test.md)).

## Likely cause
`index.html` `pointerdown`: its own click counter (350 ms window) plus `setSelection` re-applied via `setTimeout(…, 50)` and `(…, 150)`.
Monaco also handles the same touch (its Gesture/TouchHandler: tap, double-tap) and sets its own position/selection.
The two race, and the timers re-apply a selection computed from a stale `targetPos`.

## Fix idea
Remove the custom multi-click logic and let Monaco handle `detail`-based double/triple click.
If touch double-tap is wanted, implement it only for `pointerType === 'touch'`, on pointerup, without timers.
