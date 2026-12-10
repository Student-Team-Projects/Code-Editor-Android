# The hidden hamburger menu still duplicates every panel action

**Severity:** code quality. Any change to an action has to be made twice, or the copies drift apart.

**Found:** `UI` @ `1d1e68c`, while planning Stage 1 (by reading the code).
**Resolution:** fixed in `chore/ui-tweaks1` ("chore: sidebar with one panel container and editor/terminal tabs"): the button, its listener, `menu_main.xml`, and the unused `FileButton`/`GitButton` with their menus are removed. Every removed action is still in a panel. Checked by building it. No regression test: there is no code left to regress.

## Where
`hamburger_menu` in `activity_main.xml` is `gone`, but `MainActivity.onCreate` still wires its ~80-line `PopupMenu` listener (`menu_main.xml`).

## Fix idea
Remove the button, its listener and `menu_main.xml`. Suggested for `chore/ui-tweaks1` ([../../gui/stage-1-agent.md](../../gui/stage-1-agent.md)).
