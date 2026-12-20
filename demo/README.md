# SVD HTML demo

This is a standalone Kotlin/JS application showcasing the core HTML DSL, reactive bindings, typed controls, and reusable components. It has its own Gradle settings and wrapper and resolves the core and components modules from the adjacent `svd-html-frontend` build through Gradle composite substitution; it does not depend on the parent `svd-parent` build or Maven Local.

## Run with Vite

From this directory, start the Vite development server:

```powershell
.\gradlew.bat viteRun
```

Create the production site bundle with:

```powershell
.\gradlew.bat viteBuild
```

The component carousel includes Kotlin DSL examples for Carousel, RichTable, and TabPanel. The demo itself runs locally against the library modules, with no hosted Kotlin compiler required.