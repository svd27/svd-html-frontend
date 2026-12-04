# Goals — svd-html-frontend

This document records architectural direction and suggested future
integrations for the standalone typed-HTML library.

## Suggested integrations

### Optional Lyricist adapter

Consider adding an optional `svd-html-lyricist` module to connect
[Lyricist](https://github.com/adrielcafe/lyricist) string resources to typed
HTML containers. Lyricist's guidance for supporting other UI toolkits uses
its state flow to refresh the UI; the adapter could provide the same behavior
through the library's lifecycle-managed container bindings, rerendering when
the strings or `languageTag` change.

Keep this integration separate from `core`, consistent with the existing
optional adapters. It should depend on Lyricist's runtime API rather than its
Compose APIs or code-generation processor; consumers can configure string
generation in their own modules. Confirm supported targets and dependency
compatibility with the library's Kotlin version when implementation is
considered.