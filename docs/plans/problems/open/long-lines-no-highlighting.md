# Lines longer than 20k characters lose syntax highlighting

**Severity:** minor. This is expected Monaco behaviour (the `maxTokenizationLineLength` default), but the user isn't told why.

**Found:** `monaco-editor` @ `47f8a05`.
**Status @ `UI` `1d1e68c`:** still applies.

## Fix idea
Show a hint the first time it happens, or raise the limit and check the effect on performance.
