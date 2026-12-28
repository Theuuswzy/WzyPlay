# WzyPlay Architecture Hardening

## Current state

The codebase already has useful package boundaries under `data`, `platform`, and `ui`. The main architectural hotspot is the 139 KB `WzyPlayApp.kt`, which still owns a large amount of screen state, orchestration, and event handling.

This change set deliberately avoids a wholesale rewrite of that composition root. The current UI has many cross-feature interactions; moving it without characterization tests would create avoidable regression risk.

## Target boundaries

- `ui/navigation`: destinations, navigation events, deep-link parsing, and back-stack policy only.
- `ui/screens`: stateless Compose screens receiving immutable UI state and callbacks.
- `ui/viewmodel`: screen-level state holders; expose StateFlow and accept user intents.
- `domain/model`: business entities and value objects independent of Android.
- `domain/usecase`: orchestration such as catalog refresh, install preparation, and update checks.
- `data`: repositories, persistence, remote data sources, and DTO-to-domain mapping.
- `platform`: Android-only adapters such as PackageManager, Keystore, installer, notifications, and WorkManager.

## Progress

- Extracted catalog loading, installed-app refresh, release-version checks, and GitHub discovery into `CatalogViewModel`.
- `WzyPlayApp.kt` now observes immutable `CatalogUiState` rather than owning those catalog/discovery state variables.
- Added unit coverage for version comparison, accent-insensitive search normalization, and ZIP path validation.
- Existing UI screens and their callbacks remain in place; no navigation or feature behavior was intentionally removed.

## Migration sequence

1. Add characterization tests for current catalog filtering, installed-app detection, update comparison, and download state transitions. (Initial version/search and ZIP-path tests are now present.)
2. Extract navigation state and deep-link handling without changing screen behavior.
3. Extract one feature at a time from `WzyPlayApp.kt`, starting with downloads and catalog discovery.
4. Move side effects behind repositories/use cases and expose immutable ViewModel state.
5. Remove duplicated state from the Compose root only after each extracted feature has parity tests.
6. Keep public APIs and existing SharedPreferences keys stable during migration.

## Acceptance criteria

- No user-visible feature is removed or silently changes behavior.
- ViewModels do not retain Activity, View, or Composable references.
- UI renders from immutable state and dispatches intents.
- Android framework dependencies stay outside domain logic.
- Unit tests cover each extracted use case and state transition.
- The existing app can be built and installed after every migration step.

## Scope note

This document records the migration contract. It is not a claim that the full ViewModel/navigation refactor is complete. That work remains a separate, incremental change after the new CI baseline is green.
