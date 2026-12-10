# Fast typing: Enter accepts the autocomplete instead of inserting a newline

**Severity:** major (silently joins lines or changes words).

**Found:** `monaco-editor` @ `47f8a05`.
**Status @ `UI` `1d1e68c`:** still applies (`acceptSuggestionOnEnter` isn't set).

## Reproduction
1. In `Big.java`, at the end of a line: Enter, type `met`, wait 0.6 s, Enter, type `X`.
   → The result is `method1X` on one line: Enter accepted the suggestion `method1`.
2. Key burst: `burst.sh 5` (5 × "a…z" + Enter, one `input keyevent` call each).
   → One Enter was swallowed: line 13 = `abcdefghijklmnopqrstuvwxyzabcdefghijklmnopqrstuvwxyz`.
   The suggestion was the identical word from the line above. Accepting it changes nothing, but the newline is lost.
   No characters were dropped.

## Likely cause
`index.html` editor options: `quickSuggestions` on everywhere (including comments and strings), `wordBasedSuggestions`, `suggest.minWordLength: 1`, and the default `acceptSuggestionOnEnter: 'on'`.
Whether it happens depends on timing (whether the widget is already open), so fast typists hit it randomly.

## Fix ideas
`acceptSuggestionOnEnter: 'off'` (Tab accepts), or `'smart'`. Consider `quickSuggestions` off in comments/strings and a delay (`quickSuggestionsDelay`).
