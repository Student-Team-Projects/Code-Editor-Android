# Saving mangles special characters (main's Java editor path)

**Severity:** data loss. Found on main after merging `monaco-editor` @ `47f8a05` into main @ `dce6966`. It already existed on main; the merge didn't touch this code.

**Found:** `monaco-editor` @ `47f8a05`.
**Resolution:** fixed in `ac274d9` ("fix: saving a file"): `getCode` decodes the value with `JSONArray`. No regression test yet; a JVM or instrumented round-trip of `special.txt` is cheap.

## Reproduction
1. Push `special.txt`:
   ```
   quote " single ' back \ slash\n literal
   <TAB>tab <tag> & ${x} `tick`
   zażółć gęślą jaźń ✓ 😀
   ```
2. Open it (double-tap in the tree): it displays correctly.
3. Type anything, then open another file (autosave).
4. On disk: the literal `\n` became a real line break, the tab became the two characters `\t`, and `<` became the six-character escape sequence: a backslash, then `u003C`.

## Cause
`CodeEditorController.getCode` takes the JSON string returned by `evaluateJavascript` and unescapes it by hand. It handles only `\n`, `\"`, `\'` and `\\`, in the wrong order, and not `\t`, `\r` or unicode escapes (a backslash, `u` and four hex digits).
WebView JSON-encodes `<` as a unicode escape (a backslash, then `u003C`), and the hand-written unescape doesn't decode it.

## Fix idea
Decode the returned value as JSON (`new JSONArray("[" + value + "]").getString(0)`, or `org.json.JSONTokener`). Alternatively, return base64 from JS.
