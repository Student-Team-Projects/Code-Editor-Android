# Nothing shows which file is open

**Severity:** minor. It hides data-loss bugs where one file's content ends up in another (e.g. [../closed/cross-file-overwrite.md](../closed/cross-file-overwrite.md)).

**Found:** `monaco-editor` @ `47f8a05`.
**Resolution:** fixed in `chore/ui-tweaks1` ("chore: sidebar with one panel container and editor/terminal tabs"): the first tab above the editor shows the open file's name, or "No file". Checked on the emulator (open, switch, close). The regression test is the tab check in `test/strategy`'s UI smoke tests.
