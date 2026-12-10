# Changelog

All notable changes to this project will be documented in this file.

## 1.0.3 - 2026-12-10

### Changed

- Update the verified build baseline to Gradle 9.9.4, Kotlin 2.5.0, IntelliJ IDEA 2026.1.5, Detekt 2.0.0-alpha.6, Sigstore Java 2.4.0, kotlinx.serialization 1.13.0, JUnit Platform 6.1.3, IntelliJ Platform Gradle Plugin 2.20.1, and Develocity 4.6.1. IDEA 2026.2 remains excluded until JetBrains resolves plugin-test startup blocker IJPL-248701.
- Organize subprojects under `src/` (`:core`, `:detekt`, `:idea`, `:loader`, `:loader-runtime`) with type-safe project accessors and `buildSrc` convention plugins while preserving `minekot-inspections-*` Maven coordinates and archive names.
- Switch coverage verification on `:core` and `:loader-runtime` from JaCoCo to Kover `0.9.11`.
- Replace broad `runCatching` blocks in `ContentAddressedRulesCache` and `InspectionPolicy` with typed, cancellation- and fatal-safe error handling.
- Accept general `major.minor.patch` semantic versions in `DefaultRulesResolver`.

### Fixed

- Pass SHA-256 artifact digest bytes to `sigstore-java` when verifying standard manifest and stable-index bundles.
- Resolve `MineKotInspectionCatalog` and symbol resources from the plugin `ClassLoader` before falling back to `Thread.currentThread().contextClassLoader`, fixing isolated Detekt Gradle worker execution.
- Convert `verifyInspectionPublications` and `verifyReleaseWorkflow` to configuration-cache-compatible `DefaultTask` implementations.

### Features

- Add optional catalog activation/lifecycle defaults plus immutable call, expression, and symbol-availability capabilities without changing frozen v1 constructors.
- Supply new semantic capabilities from both Detekt and IntelliJ adapters.

### Tests and documentation

- Cover default-policy fallback and invalid catalog metadata; document current modules, host boundaries, API declarations, and infrastructure roadmap ownership.
- Package and verify the static MineKot inspection description required by IntelliJ Inspection Settings and batch reports.
