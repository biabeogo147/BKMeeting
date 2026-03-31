# Postprocess Cleanup Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Remove legacy and redundant postprocess APIs while preserving existing ASR behavior and MVVM boundaries.

**Architecture:** Keep `PunctuationRuntime` as the lifecycle/config boundary and collapse the single concrete model-backed implementation into one `PunctuationProcessor` class. Move passthrough fallback behavior into `PunctuationRuntime` so the runtime returns raw ASR text whenever post-processing is disabled, unavailable, or fails to initialize.

**Tech Stack:** Java, Android, ONNX Runtime, JUnit4, Robolectric, Mockito

---

### Task 1: Lock expected API surface with tests

**Files:**
- Modify: `app/src/test/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngineTest.java`
- Modify: `app/src/test/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntimeTest.java`

- [ ] Remove tests for legacy helper APIs that are being deleted.
- [ ] Update runtime tests to use the new concrete `PunctuationProcessor` shape instead of the old interface.
- [ ] Run focused postprocess tests and confirm the suite fails for the expected compile/runtime reasons before production edits.

### Task 2: Refactor runtime classes

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationRuntime.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/runtime/AssetBackedPunctuationRuntime.java`
- Delete: `app/src/main/java/com/navis/bkacs/postprocess/runtime/PassthroughPunctuationProcessor.java`
- Delete: `app/src/main/java/com/navis/bkacs/postprocess/runtime/PunctuationProcessor.java`

- [ ] Rename the concrete asset-backed implementation to `PunctuationProcessor`.
- [ ] Move fallback-to-raw-text behavior into `PunctuationRuntime`.
- [ ] Keep test injection support in `PunctuationRuntime` so runtime tests stay isolated from ONNX/model assets.

### Task 3: Remove redundant postprocess APIs

**Files:**
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationInferenceEngine.java`
- Modify: `app/src/main/java/com/navis/bkacs/postprocess/model/PunctuationOnnxSessionManager.java`

- [ ] Remove unused public/helper APIs that are only legacy scaffolding.
- [ ] Delete no-longer-needed tokenizer/session helper state introduced only for those APIs.
- [ ] Keep production behavior unchanged for normal punctuation inference.

### Task 4: Verify cleanup

**Files:**
- Test: `app/src/test/java/com/navis/bkacs/postprocess/**`

- [ ] Run focused postprocess tests.
- [ ] Review remaining package structure and summarize whether any additional restructuring is warranted.
