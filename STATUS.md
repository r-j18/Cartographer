# Cartographer — Project Status

## Completed Phases
- **Phase 0:** Environment Bootstrap & Complete Scaffolding
- **Phase 1:** Theme, Data Layer, DAG Engine & Asset Registry
- **Phase 2:** Opening UI (Zoomable Parchment Town Map)
- **Phase 3:** S Pen Low-Latency Drawing Engine & Drafting UI
- **Phase 4:** T1–T3 Drill Evaluators, Feedback Loop & Final Asset-Ready Handoff

## Resolved Versions & SDK
- **SDK:** `minSdk = 33`, `compileSdk = 36`, `targetSdk = 36` (`platforms;android-36`, `build-tools;36.0.0` under `/home/artifex/Android/Sdk`)
- **Gradle / AGP:** Gradle `9.7.1`, AGP `9.0.0` (built-in Kotlin), Kotlin `2.2.0`, KSP `2.2.0-2.0.2`
- **Libraries:** Compose BOM `2026.01.00`, `androidx.ink` `1.0.0`, `input-motionprediction` `1.0.0-beta05`, Room `2.7.1`, DataStore `1.1.7`, `kotlinx-serialization-json` `1.8.1`
- **Build & Deploy:** `./gradlew assembleDebug testDebugUnitTest --offline` passed (38/38 unit tests green, 0 failed); no ADB device attached (`adb devices -l` empty).

## Key Paths
- `app/src/main/java/com/cartographer/app/ui/theme/{Color.kt,Type.kt,Theme.kt,ParchmentShaders.kt}` (palette, fonts, AGSL parchment/watercolor, drafting tooth grain & grayscale shaders)
- `app/src/main/java/com/cartographer/app/assets/{AssetResolver.kt,LandmarkAssetRegistry.kt}` (all `Assets.md` keys + procedural fallbacks)
- `app/src/main/assets/syllabus.json` (11 playable `T1.1`–`T3.4` nodes + outer stubs)
- `app/src/main/java/com/cartographer/app/data/{SyllabusModels.kt,SyllabusRepository.kt,ProgressBackupManager.kt,FieldLedgerExporter.kt}`
- `app/src/main/java/com/cartographer/app/data/db/{Entities.kt,Daos.kt,CartographerDatabase.kt}` & `data/prefs/UserPreferencesDataStore.kt`
- `app/src/main/java/com/cartographer/app/domain/{ProgressModels.kt,DagEngine.kt}` & `AppContainer.kt`
- `app/src/main/java/com/cartographer/app/engine/spen/{BrushPresets.kt,StylusTelemetry.kt,ButtonStateMachine.kt,DraftingUndoStack.kt,CanvasTransformState.kt}`
- `app/src/main/java/com/cartographer/app/engine/gestures/FingerGestureDetector.kt`
- `app/src/main/java/com/cartographer/app/engine/eval/{DrillConfig.kt,DrillModels.kt,DrillGeometryMath.kt,DrillGuideFactory.kt,DrillEvaluators.kt,GuideCanvasRenderer.kt}`
- `app/src/main/java/com/cartographer/app/ui/map/{MapCameraState.kt,MapAmbientLayout.kt,MapReturnEvent.kt,MapViewModel.kt,TownMapCanvas.kt,MapHud.kt,FieldNoteCard.kt,SPenCheckOverlay.kt,TownMapScreen.kt}`
- `app/src/main/java/com/cartographer/app/ui/canvas/{DraftingUiState.kt,DraftingViewModel.kt,InkDraftingCanvas.kt,DraftingTopBar.kt,MovableToolbar.kt,RadialWheelOverlay.kt,HsvColorPickerDialog.kt,SplitReferencePane.kt,LayersPopover.kt,DraftingScreen.kt}`
- `app/src/main/java/com/cartographer/app/ui/ledger/{FieldLedgerSheet.kt,SettingsSheet.kt}` & `MainActivity.kt`
- `app/src/test/java/com/cartographer/app/{DagEngineTest.kt,UnexploredTapStateTest.kt,ProgressBackupTest.kt,MapCameraAndLayoutTest.kt,Phase3EngineTest.kt,Phase4EvaluatorsTest.kt}`

## Status
- **v1 Trial Complete (Phases 0–4).** Procedural/AGSL fallbacks active; zero external assets fetched or fabricated.
