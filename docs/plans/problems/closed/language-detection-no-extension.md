# Language detection used the URI's last path segment

**Severity:** minor. Content URIs from the "Open" picker (e.g. `msf:123` from Downloads) have no extension, so such files would open as plain text.

**Found:** `monaco-editor` @ `47f8a05`.
**Resolution:** no longer applies. The Compose `CodeArea` is unused, and `CodeEditorController.setCode` takes the extension from the display name (`OpenableColumns.DISPLAY_NAME`). Not tested with a Downloads file. No regression test.
