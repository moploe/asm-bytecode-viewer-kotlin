# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

An IntelliJ IDEA plugin ("ASM Bytecode Viewer Support Kotlin") that shows the JVM bytecode and generated ASM/Groovy code for the class file backing a currently-open Java or Kotlin source file. Despite the repo name, all source under `src/main/java` is Java (package `org.objectweb.asm.idea.plugin.*`); "Kotlin" support means it works against `.class` files compiled from Kotlin sources, not that the plugin itself is written in Kotlin.

Right-clicking a Java/Kotlin file (editor, project view, or Code menu) triggers a module build, locates the compiled `.class` file, and renders three views in a tool window docked on the right ("ASMPlugin"): raw bytecode, ASMified Java code (code that reconstructs the class via the ASM API), and "Groovified" code (a Groovy-flavored rendering).

## Build & run

Gradle wrapper + the `org.jetbrains.intellij` Gradle plugin (v0.4.9) drive everything. Requires JDK 8 (`sourceCompatibility = '1.8'`); the IntelliJ SDK version is pinned to `193.6015.39` (2019.3) in `build.gradle`.

```
./gradlew build          # compile + package the plugin
./gradlew runIde         # launch a sandboxed IntelliJ instance with the plugin installed, for manual testing
./gradlew buildPlugin    # produce the distributable plugin zip
```

There is no test suite in this repo — verification is manual, via `runIde`.

ASM itself is vendored as relocated/shaded jars in `lib/` (`reloc-asm-7.1.jar`, `reloc-asm-commons-7.1.jar`, `reloc-asm-util-7.1.jar`, shaded under the `reloc.org.objectweb.asm` package to avoid clashing with the IDE's own bundled ASM) — these are checked in directly and referenced via `fileTree` in `build.gradle`, not pulled from a repository.

## Architecture

Everything lives under `org.objectweb.asm.idea.plugin`:

- **`action/`** — entry points wired up in `plugin.xml`.
  - `ShowBytecodeViewerAction` is the core flow: triggers a `ProjectTaskManager` build of the containing module, resolves the corresponding compiled `.class` file by walking the module's compiler output paths (production vs. test, single-module and multi-module aware), then reads it with ASM's `ClassReader` and runs it through three `TraceClassVisitor` passes — plain (bytecode), with `ASMifier` (generates ASM builder code, reformatted as a fake Java `PsiFile` for consistent style), and with the custom `GroovifiedTextifier` — pushing each result into the corresponding view service.
  - `ShowASMDiffAction` / `ShowASMSettingsAction` are toolbar actions attached to each code view (diff against the previously-shown code for the same file; jump to plugin settings).
- **`view/`** — Swing UI, one `Editor` instance per tab.
  - `ACodeView` is the shared base (`SimpleToolWindowPanel`) that owns the `Editor`, the diff/settings toolbar, and `setCode(file, code)`, which also manages the "previous version" state used by the diff action.
  - `BytecodeOutline`, `BytecodeASMified`, `GroovifiedView` are thin `ACodeView` subclasses registered as per-project services (`projectService` in `plugin.xml`) — this is how `ShowBytecodeViewerAction` looks them up via `getInstance(project)`.
  - `BytecodeOutlineToolWindowFactory` assembles the three views as tabs ("Bytecode" / "ASMified" / "Groovified") inside the single "ASMPlugin" tool window.
- **`config/`** — settings plumbing.
  - `ApplicationConfig` holds the actual toggles (skip debug info, skip frames, skip code, expand frames, Groovy code style) that control the `ClassReader` flags used above.
  - `ASMPluginComponent` is a project component (`PersistentStateComponent<Element>`) that (de)serializes `ApplicationConfig` to/from the `.ipr`/project file via JDOM; note `applicationConfig` is a `static` field, so despite being a project component it's effectively process-wide.
  - `PluginConfig` + `ASMPluginConfiguration` (backed by the `.form` file) implement the Settings > Tools > "ASM Bytecode Viewer" UI panel.
- **`util/GroovifiedTextifier`** — a custom ASM `Textifier` subclass that renders bytecode as Groovy-esque source instead of raw ASM/Java; behavior varies by `GroovyCodeStyle`.
- **`common/`** — `Constants` (tool window ID, placeholder strings) and `FileTypeExtension` (java/groovy file-type lookup used when creating editor documents).

Data flow for a single invocation: `ShowBytecodeViewerAction` (build + resolve `.class`) → `ClassReader` + `TraceClassVisitor`/`ASMifier`/`GroovifiedTextifier` (transform bytes → text, 3 ways) → `BytecodeOutline`/`BytecodeASMified`/`GroovifiedView` services (`setCode`) → `ACodeView` updates its `Editor` document and diff-action state.

## Packaging metadata

`src/main/resources/META-INF/plugin.xml` is the plugin manifest: declares the action, the tool window, the three project services, and the settings page. When adding a new action, view, or service, it must be registered here as well as in code.
