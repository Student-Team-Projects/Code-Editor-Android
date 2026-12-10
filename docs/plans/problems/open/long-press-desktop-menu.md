# Long-press opens Monaco's desktop context menu; no touch selection

**Severity:** major (touch-only users can't select a range, can't paste from the system clipboard menu).

**Found:** `monaco-editor` @ `47f8a05`.
**Status @ `UI` `1d1e68c`:** still applies (`contextmenu` is on, and `selectstart` is still prevented).

## Reproduction
Long-press (800 ms) on a word in `Big.java`.
→ Monaco's small desktop context menu appears (Change All Occurrences, Cut, Copy, Paste, Command Palette).
No word gets selected and no Android selection handles or action mode appear.
Since `4c5921c` a touch drag only scrolls, so touch-only users have no way to select a range at all. (`6c8996d` briefly let a drag select again, as the data-loss bug [../closed/touch-scroll-selects.md](../closed/touch-scroll-selects.md).)

## Likely cause
Monaco (desktop component) maps the long-press `contextmenu` event to its menu.
`selectstart` preventDefault in `index.html` explicitly disables the WebView's native selection (`SelectionPopupController`).

## Fix ideas
- `contextmenu: false` in the options, and implement long-press = select word + a small custom copy/cut/paste bar (`editorCopy`/`editorPaste` already exist; the paste bridge goes via Android's ClipboardManager).
- Show selection-extend handles, or offer "select line" / "expand selection" buttons (`editor.action.smartSelect.expand`).
- Check whether the menu's Paste works at all in the WebView (the clipboard read permission is likely missing).
