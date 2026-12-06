# File tree rows have overlapping touch areas

**Severity:** minor. A tap near the boundary between two rows may open the wrong item.

**Found:** `monaco-editor` @ `47f8a05`. In the Compose tree; layout dump: `longline.js` y 268–364 overlaps `sub` y 324–420, and `montest` 48–140 overlaps `Big.java` 100–156.
Right after picking the folder, `notes.txt` showed up in the editor without being tapped; it's unclear whether this is related.
**Status @ `UI` `1d1e68c`:** needs re-verification. The tree is now built from plain `Button`s by `DirectoryTreeController`, and files open on a double tap.
