# Problems

- [strategy.md](strategy.md): how this directory is organised.
- [strategy-agent.md](strategy-agent.md): the file format, and how to close a problem.
- [priorities.md](priorities.md): the open problems by area and priority.
- `open/`, `closed/`: one file per problem.

## Shared root causes (editor)

- **The custom pointer handler** in `index.html` (`pointerdown`/`pointermove` on `#container`, `touch-action: none`, `selectstart` preventDefault) fights Monaco's own mouse and touch handling.
  - `4c5921c` made it ignore touch; `6c8996d` (`feat/git-log`) rewrote it to handle touch again ([TouchScrollSelects](open/touch-scroll-selects.md)), added auto-scroll while dragging, and added a window-wide `wheel` handler ([WheelInDiffScrollsHiddenEditor](open/wheel-in-diff-scrolls-hidden-editor.md)). `selectstart` is still prevented.
  - It causes [LongPressDesktopMenu](open/long-press-desktop-menu.md) and [DragSelectNoAutoscroll](open/drag-select-no-autoscroll.md), and possibly the mouse side of [DoubleTapWrongWord](open/double-tap-wrong-word.md).
  - Fix idea: remove it and rely on Monaco, adding only what's missing.
- **One Monaco model for every file.** `setEditorValueFromAndroid` calls `setValue` on the same model and carries the view state over ([StateCarriedToNextFile](open/state-carried-to-next-file.md)).
  - Fix idea: one model per file, plus `saveViewState`/`restoreViewState`.

## The first editor test session (`monaco-editor` @ `47f8a05`)

A Pixel Tablet emulator (Android 16, 2560x1600, landscape), with the fixtures and scripts in [../testing/setup.md](../testing/setup.md).

What worked:
- touch scroll and fling through a 5000-line file;
- mouse wheel, and mouse drag selection inside the viewport;
- Shift+arrows, Ctrl+A/C/X/V/End;
- fast key bursts (no dropped characters);
- nested folders;
- syntax highlighting, and the JS/TS worker's suggestions.

"Scrolling breaks with a lot of text" didn't reproduce as broken scrolling. The real causes were [TouchScrollSelects](open/touch-scroll-selects.md) and [StateCarriedToNextFile](open/state-carried-to-next-file.md).
