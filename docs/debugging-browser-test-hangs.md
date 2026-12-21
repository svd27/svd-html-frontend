# Debugging browser test hangs

Playbook and findings from the December 2026 investigation of a
`jsBrowserTest` hang in the RP consumer (svd-ai-rp), whose root cause was an
infinite loop in this library's `svd-html-commands` completion engine. Keep
this document current when a future incident teaches something new.

## Recognizing the signature

A karma browser test that fails with **no test output at all** and a log
line like

```
Disconnected (0 times) reconnect failed before timeout of 2000ms (ping timeout)
```

means the browser's main thread stopped responding — almost always an
infinite loop in app or library code. It is **not** a failing test and is
usually **not** fixable by karma configuration.

In the DEBUG log, `EXECUTING` starts and the disconnect lands exactly
`pingInterval (25 s) + pingTimeout (5 s)` later: socket.io's server-side
heartbeat goes unanswered because the page main thread never returns to the
event loop. Tell-tale comparisons:

| Observation | Interpretation |
|---|---|
| Disconnect exactly ~30 s after `CONFIGURING -> EXECUTING` | Main thread blocked; socket.io ping timeout |
| Disconnect much later / at `browserNoActivityTimeout` | Slow-but-progressing suite; raise the timeout |
| `Disconnected (N times)` with N growing | Browser crashing/restarting; look for renderer crashes |
| `wasmJsBrowserTest` passes, `jsBrowserTest` hangs | Not target health — the JS suite is longer/heavier and crosses the ~25 s silence threshold where the wasm suite stays under it |
| Same suite green on CI, hang locally | Input- or timing-dependent loop; see "Why CI passed" below |

Raising `browserNoActivityTimeout` does **not** help the 30 s disconnect:
that timeout is karma-side, while the 30 s disconnect is socket.io-level.

## Finding the loop: CDP pause sampling

karma's `ChromeHeadless` launcher already passes `--remote-debugging-port=9222`
to Chrome, so the captured page is inspectable with the Chrome DevTools
Protocol while the run is alive.

1. Start karma manually (the generated config is
   `build/js/packages/<pkg>-test/karma.conf.js` in the consumer; run it with
   the repo's `node_modules/.bin/karma`).
2. Poll `http://localhost:9222/json` until a `page` target whose URL contains
   `localhost:9876` appears.
3. Connect to its `webSocketDebuggerUrl` (any `ws` client works), send
   `Debugger.enable`, then `Debugger.pause` every couple of seconds.
4. A pause on an idle page returns a 1-frame stack (a socket `onmessage`
   handler). **Ignore it, resume, and keep sampling.** A busy main thread
   returns a deep, stable stack — repeat until the same frames show up in
   several consecutive samples; that is the loop.
5. Once caught, dump `scopeChain` locals of the top frames with
   `Runtime.getProperties`. This is what pinpointed the incident: the top
   frame was `CommandRegistry.triggerMatches` with
   `text = "[Travel Cloak · Lyra] was left behind."`, `index = 0`,
   `caret = 38`.

Pitfalls learned the hard way:

- **Zombie browsers.** Every abandoned karma run leaves a headless Chrome
  bound to port 9222. Later `/json` polls then attach to the *old, idle*
  page and every pause looks idle. Kill leftover `chrome.exe` processes
  (karma uses a `karma-*` temp profile) and confirm the port is free before
  starting; verify the target URL's `?id=` matches the current run.
- **Pauses land inside builtins.** V8 reports a stack topped by the *caller*
  when execution is inside a native function (e.g. `String.lastIndexOf`).
  A constant "current line" inside a loop body whose calls should return
  instantly is a hint that a builtin call itself is the hotspot or the
  non-terminating step — inspect its arguments in the frame locals.
- **Some spins resist `Debugger.pause`** for long stretches; if enable/pause
  get no response, the target may be a zombie (above) or the run already
  ended — check both before concluding anything.

## Module-load vs test-execution hangs

To decide whether the hang is in module evaluation or in a running test,
serve `build/js/packages/<pkg>-test/kotlin/` with a tiny static file server
that logs requests (`fetch('/mark?...')` beacons from probe pages work well),
and load candidate entry modules in a fresh headless Chrome:

- Importing a single `.mjs` module evaluates its whole transitive graph. A
  probe page per top-level import that beacons on completion bisects the
  module graph in one batch. (In the incident, every module — including the
  full test module — evaluated fine standalone, directing the search at
  test-time behavior.)
- Put probe scripts in external `.mjs` files, not inline: test data
  containing `</script>` silently terminates an inline script element.
- The kotlin-test karma runner parses `--tests`/`--exclude` filters from
  `window.__karma__.config.args`, so a minimal fake-`__karma__` harness can
  narrow a hang to a single spec. Interpret negative results cautiously: an
  incomplete harness may hang for its own reasons, as ours did — always
  confirm the stack in the *real* karma run before trusting the repro.

## Root-cause class: stdlib semantics that differ on JS

The incident loop (`CommandRegistry.triggerMatches`) scanned a string
downward with

```kotlin
index = text.lastIndexOf(trigger.prefix, index - 1)
```

correct per Kotlin/JVM semantics: `lastIndexOf(x, -1)` returns `-1`, so the
scan terminates. Kotlin/JS delegates to `String.prototype.lastIndexOf`,
which **clamps a negative `fromIndex` to 0** and returns `0` again when the
text starts with the prefix — so a match at index 0 makes `index` get stuck
and the loop spin forever. Verified directly:
`'[abc'.lastIndexOf('[', -1) === 0` in any JS engine.

Lessons:

- **Downward `lastIndexOf` scans are a JS hazard.** Never pass `index - 1`
  without guarding `index == 0`; write
  `index = if (index == 0) -1 else text.lastIndexOf(prefix, index - 1)`.
- **Suspect stdlib semantic drift whenever a loop-advance expression uses a
  defaulted or derived index.** Other candidates worth auditing on sight:
  `indexOf`/`lastIndexOf` with negative or `length`-derived arguments,
  `split`, and regex matches on empty input. When in doubt, check the
  emitted JS (`build/js/.../*.mjs`) or a JS shell rather than assuming JVM
  behavior.
- **JVM unit tests cannot catch JS-only infinite loops.** The fix ships with
  a regression test ("terminates when the trigger prefix opens the input")
  that hangs forever on JS pre-fix; that is the point — `jsBrowserTest` is
  the guard. Prefer regression tests that would *hang* (not merely fail)
  for loop bugs, placed in `commonTest` so every browser target runs them.

The Kotlin stdlib's JS `actual` arguably violates the documented contract
here; if this recurs elsewhere, check upstream
([YouTrack](https://youtrack.jetbrains.com/issues/KT)) for a reported
`lastIndexOf` startIndex discrepancy before adding more local guards.

## Why CI passed while every local run hung

The loop only triggers when completion refreshes over an input whose text
*starts with* a trigger prefix. Whether any test produces that input depends
on spec execution order, event timing, and which earlier assertions pass —
all of which vary between platforms and machines. An input-dependent
infinite loop is therefore **latent and environment-sensitive**: CI (Linux,
Chrome 159) walked a path that never typed `[` at offset 0, while the local
Windows runs did (the RP entity-reference trigger).

When a hang "cannot be reproduced" elsewhere, don't look for platform
differences in the looping code itself — capture the actual input and caret
position via CDP locals, then ask which test could have produced it and why
that test behaves differently in the other environment. (In this incident CI
even failed a *different* assertion in a nearby test first — an NPE — which
short-circuited the path that would have hung.)

## Preparing for the next incident

- karma DEBUG logs are cheap: a `karma.config.d/logging.js` with
  `config.set({ logLevel: config.LOG_DEBUG })` turns the next disconnect
  into a timestamped timeline. Remove or keep at debug level once the
  incident closes — do not leave raised `browserDisconnectTimeout` /
  `browserNoActivityTimeout` values in place, they mask the 30 s signature.
- The investigation artifacts (static beacon server, CDP pause-sampling
  script, probe pages) are throwaway by design; nothing needs to live in the
  repos. Rebuild them from this document.
