# Monaco was loaded from the CDN first when online

**Severity:** minor. The editor's version and behaviour depended on the network, and workers were stubbed only for the local copy.

**Found:** `monaco-editor` @ `47f8a05`.
**Resolution:** fixed in `278ac35` ("UI: changed visuals"): `index.html` loads only the bundled Monaco 0.44.0. No regression test needed.
