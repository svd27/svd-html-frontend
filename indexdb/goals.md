# Goals — svd-indexeddb

An idiomatic Kotlin Multiplatform wrapper over browser IndexedDB:
suspend/Flow API, versioned schema migrations, object stores, transactions,
indexes, and cursors. Targets JS and WasmJs (JVM `commonMain` stays
platform-neutral per the repo's module-boundary rules); no dependency on
`svd-html-core`.

## Design philosophy

**Thin and explicit over opinionated.** Every API maps to a recognizable
IndexedDB concept; no object mapping, no DAO generation, no query DSL beyond
key ranges. Consumers (e.g. RP's `AssetStore`) do their own
(de)serialization. The wrapper must expose the full index model, including
**compound indexes and `multiEntry` indexes** — the existing juul-labs
wrapper hides these, and they are a hard requirement.

## Requirements driving the design

- **Tagged collections.** RP stores images with tag arrays
  (`animal`/`cat`/`cute`); a `multiEntry` index over the tags array makes
  single-tag lookup native (`IndexSchema("tags", Field("tags"),
  multiEntry = true)` + `KeyRange.Only(tag)`). AND-semantics across tags =
  client-side primary-key intersection via the cheap `IndexScope.keys()`.
- **Cursor pagination.** RP's chat history loads ~50-message chunks via a
  sentinel; cursor scans over a compound index (e.g.
  `[ownerId, createdAt]`, `Direction.PREV`) are the primitive.
- **Typed errors.** DOMExceptions never escape; consumers get a sealed
  `IndexedDbException` (constraint, quota, not-found, aborted).

## API shape

The commonMain skeleton (`src/commonMain/kotlin/svd/indexeddb/`) is the
agreed starting point:

- `DatabaseSchema` / `ObjectStoreSchema` / `IndexSchema` / `KeyPath` —
  schema as data.
- `IndexedDb.open(schema, migrations)` → `Database`; `Migration` steps run
  in the upgrade transaction.
- `Database.readOnly/readWrite { store(...) }` — suspend transaction scopes.
- `StoreScope` / `IndexScope` — get/put/delete/count, `keys()`, Flow-based
  `cursor()`/`entries()`.
- `Key` / `KeyRange` / `Direction` / `CursorEntry` — the query vocabulary.

Values are `JsonObject` in common code (index key paths need addressable
fields). Binary payloads (image blobs) go into a separate key→blob store via
a platform-level API in `webMain` — metadata stays fully queryable, blobs
stay dumb. (Open detail, decide at implementation time.)

## Known risks — validate first

1. **Two-compiler parity.** Identical IndexedDB behavior under Kotlin/JS
   and Kotlin/WasmJs is the foundational assumption; write the first tests
   against real browser runs on both targets before building on the API.
2. **Transaction auto-commit.** An IndexedDB transaction commits when
   control returns to the event loop with no pending request. Store calls
   must issue their request synchronously before suspending; suspending on
   unrelated work mid-transaction kills it. Consider enforcing with a
   restricted-suspension marker, not just documentation.

## Publication ambition

No good maintained Kotlin IndexedDB wrapper exists (kotlinx-browser ships
only raw external declarations). The module is designed standalone-quality —
own coordinates (`svd.indexeddb`), own README, no `core` dependency — so it
can be extracted from this repo and published separately once it matures.

## Deliberately out of scope

- Object/entity mapping and query DSLs
- Live/reactive queries (IndexedDB has no change notification; RP's Ballast
  layer owns state observation)
- Cross-index query algebra beyond exposing cheap `keys()` for set
  operations
