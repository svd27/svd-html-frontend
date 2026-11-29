# SVD HTML

A Kotlin Multiplatform HTML UI library split into two modules:

- `svd-html-core` contains the platform-neutral and browser-facing HTML APIs.
- `svd-html-ballast` exposes Ballast Core/ViewModel dependencies and re-exports core for integration code.

The library has its own Gradle settings, dependency catalog, properties, and wrapper, so it can be built independently of the sample parent project.

The Ballast module is currently a dependency bridge; Ballast-specific adapter APIs can be added there as needed.

Compile the browser targets from this directory with:

```powershell
.\gradlew.bat :svd-html-core:compileKotlinJs :svd-html-core:compileKotlinWasmJs
```