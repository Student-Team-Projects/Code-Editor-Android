# After the terminal or a side panel, typing navigates the GUI instead of the editor

**Severity:** major. With a hardware keyboard, the editor needs a double tap after every visit to the terminal or a sidebar icon.

**Found:** `feat/git-diff3` @ `3b7e6dd`, by the user on the emulator, and reproduced there.
**Resolution:** fixed in `fix/editor-focus` @ `f419b00`. Checked on the emulator with `adb shell input keyboard text`: after Terminal → editor tab, the Settings and Explorer icons, and a panel's text field followed by one tap in the editor, every key reached Monaco. No regression test yet: the E2E tests type through the soft keyboard, which hides this.

## Cause
- Showing the terminal sets the WebView to `GONE`, which takes its Android focus; `showEditor()` never asked for it back. The sidebar icons left the editor without focus as well.
- Monaco's own `editor.focus()` (in `index.html`) only moves the DOM focus inside the page, and one tap didn't refocus the WebView itself.
- With nothing focused, the first hardware key leaves touch mode and Android puts focus on a default view, often a sidebar icon. That key is lost, and the next ones move focus around the GUI.

## Fix
`CodeWebView.onTouchEvent` asks for focus on every touch. `showEditor()`, `selectDiff()` and `showPanel()` (unless the terminal is shown) give the editor its focus back.
