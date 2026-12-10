# Stage 1: sidebar tweaks (`chore/ui-tweaks1`)

Fills gaps in [stage-1.md](stage-1.md). Written against `UI` @ `1d1e68c`.

## How it works now

- `LeftSidebarLayout` (`activity_main.xml`) holds five icon buttons with the same style: editor/terminal switch, Termux, Files, Git, Settings. It takes 10 % of the screen width (about 256 px on a 2560 px tablet).
- The file tree (`ExplorerLayout`) has no button. The four panels (`TermuxBar`, `FileBar`, `GithubBar`, `SettingsBar`) are drawn on top of it at the same position, and the tree is what shows when none of them is open.
- In `MainActivity.onCreate` each panel has its own copy of the same show/hide listener; `openTermuxConnection()` is a fifth copy.
- `CodeTextLayout` is constrained to `ExplorerLayout`, so the editor never gets the space back.
- The editor/terminal switch (`terminal_toggle`) looks like a panel button but swaps the right-hand side instead. That's the problem [stage-1.md](stage-1.md) describes.
- The Files icon is `ic_menu_sort_by_size`, which looks like a hamburger menu.
- Nothing shows which file is open ([NoCurrentFileIndicator](../problems/closed/no-current-file-indicator.md)).

## Recommended tweaks

1. **One panel container.** Wrap `ExplorerLayout` and the four bars in one `FrameLayout` (`SidePanel`), and constrain `CodeTextLayout` to it. One method `showPanel(View panel)` replaces the five listeners:
   - Tapping a panel's icon shows only that panel.
   - Tapping the icon of the panel already shown sets `SidePanel` to `GONE`, so the editor takes the full width. This matters on phones.
2. **An Explorer button** at the top of the sidebar, using the existing `ic_folder`. The Explorer becomes a panel like the others, and the default one when the app starts.
3. **Mark the active panel.** Call `setSelected(true)` on its icon, with a selector background (a tinted pill or a bar on the left edge), the way VS Code's activity bar does.
4. **Move the editor/terminal switch out of the sidebar.** Put a tab strip at the top of the right-hand panel: `[ main.cpp ] [ Terminal ]`. The first tab shows the open file's name (or "No file"), which also fixes the missing current-file indicator. `git-diff3` later adds a diff tab to the same strip ([../git-integration/stage-3-agent.md](../git-integration/stage-3-agent.md)).
   - Implement it as a horizontal `LinearLayout` with two `TextView`s above the `FrameLayout`. `showEditor()` and `showTerminal()` stay as they are; only the button that calls them moves.
5. **Fixed sidebar width** of `56dp` instead of 10 %.
6. **A proper Files icon** (a document icon), and `android:tooltipText` on every sidebar icon, so a long press shows its name.

## Your call

- **Files panel vs Explorer.** The Files panel is a list of text buttons (new file, open file, open folder, save, close file, close folder). One option is to move them into an icon row in the Explorer's header (new file, open folder, save) and an overflow menu (open file, close file, close folder), which removes one sidebar icon. Suggested: keep them separate in this PR, since it's the smaller change, and decide after trying it.
- **[HiddenHamburgerMenu](../problems/closed/hidden-hamburger-menu.md).** Suggested: remove it in this PR, because otherwise `git-gui2` would have to keep it in sync.

## Out of scope

Restyling the panels' contents (Git is redone in `git-gui2`), the tree's overlapping touch areas ([TreeRowsOverlap](../problems/open/tree-rows-overlap.md)), and opening files with a double tap.

## Checks (manual; `test/strategy` automates the first three)

- Each icon opens exactly its own panel, and tapping it again collapses the side panel so the editor gets the full width.
- Switching between the tabs keeps Monaco's undo history (the `WebView` is only hidden).
- The file tab follows open, close and switching between files.
- Recreating the activity keeps the chosen panel and tab. Test it with a theme switch: rotation doesn't recreate `MainActivity` (it's `sensorLandscape` and handles `orientation` in `configChanges`).

## Outcome (`chore/ui-tweaks1`, built on `UI` @ `1d1e68c`)

- Both "Your call" items follow the suggestions: Files stays a separate panel, and the hamburger menu is removed.
- Panel visibility is owned by `MainActivity.showPanel` alone: `DirectoryTreeController` no longer shows or hides the tree. So opening a folder from the Files panel keeps the Files panel shown; switching to the Explorer then would be a small follow-up.
- All checks above passed on the emulator, except the undo-history one, which wasn't run (`showEditor`/`showTerminal` are unchanged).
- The `CustomPopupMenu` style (only in `values-night/themes.xml`) is now unused.
