# User guide plans

This document tracks user-facing examples and explanations to add to `guide.md` once the relevant APIs have settled.

## Flow values versus rendered content

Explain the choice in terms of user intent rather than implementation details: use `bindValues` to update an existing element, and `bindContent` when each emission declares child content. Avoid requiring users to understand regions or scopes; the library should simplify HTML programming without adding unnecessary library concepts or mental ballast.

Possible example pair:

```kotlin
status.bindValues(statusText) { value ->
    element.textContent = value
}

root.bindContent(messages) { currentMessages ->
    currentMessages.forEach { message ->
        div(id = "message-${message.id}") { +message.text }
    }
}
```

Describe that content bindings reconcile only their own output, so independently updating content and static siblings remain intact, without requiring an extra HTML wrapper. Keep the `bindValuesInRegion` deprecation/migration note brief; do not make region terminology part of the user's mental model.

Suggested test coverage to accompany the guide update and API stabilization:

- A `bindContent` flow that starts empty, adds children, updates/reorders them, and later removes them.
- Two sibling content bindings updating independently, including equal child IDs, while static siblings and DOM identity remain stable.
- Nested content bindings refresh without duplicate collectors, and content removal/disposal cleans up only its own resources.
- A value-only `bindValues` example updates an existing element without taking ownership of its child content.
- The deprecated `bindValuesInRegion` alias continues to render the same content during migration.