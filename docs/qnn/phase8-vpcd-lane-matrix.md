# Phase 8 VPCD Lane Matrix

This file freezes the local-first `Phase 8` VPCD candidate matrix and records what has already been proven without using a cloud Snapdragon device.

## Control

| Lane | Encoder x Decoder | Policy | Status |
| --- | --- | --- | --- |
| `VPCD-O0-control` | `1024 x 128` | current control | host latency baseline complete; Android instrumentation baseline complete |

## Artifact shrink lanes

| Lane | Encoder x Decoder | Policy | Local status |
| --- | --- | --- | --- |
| `VPCD-A0-control-1024x128-L2` | `1024 x 128` | `decoder_expanded` | override manifest generated |
| `VPCD-A1-512x64-L2` | `512 x 64` | `decoder_expanded` | override manifest generated; dry-run accepted; real quantize/export passed; host golden `GREEN`; host CPU latency regressed badly vs control |
| `VPCD-A2-384x64-L2` | `384 x 64` | `decoder_expanded` | override manifest generated; real quantize repeatedly failed during AIMET export; local blocker |
| `VPCD-A3-256x48-L2` | `256 x 48` | `decoder_expanded` | override manifest generated; real quantize repeatedly failed during AIMET export; local blocker |
| `VPCD-A4-384x64-L1` | `384 x 64` | `local_quality_parity` | override manifest generated; dry-run accepted; real quantize/export passed; host golden `GREEN`; host CPU latency re-measured cleanly; AI Hub compile + live evidence recovered; Android-ready bundle materialized; current primary pre-NPU lane |

## Runtime shrink lanes on the earlier Android control bundle

| Lane | Strategy | Parameters | Local status |
| --- | --- | --- | --- |
| `VPCD-R0-full-transcript` | `FULL_TRANSCRIPT` | control | Android punctuation-only baseline complete; canonical exact match preserved |
| `VPCD-R1-tail12` | `TAIL_WINDOW` | `tail = 12` | Android punctuation-only median improved strongly vs `R0`; canonical exact match lost; app-level smoke `punctuationPromotionMs` collapsed from `23035` to `1625`; current runtime challenger (`YELLOW`) |
| `VPCD-R1-tail8` | `TAIL_WINDOW` | `tail = 8` | slower than `tail12`; worse quality; rejected |
| `VPCD-R1-tail16` | `TAIL_WINDOW` | `tail = 16` | slower than `tail12`; canonical exact match still lost; rejected |
| `VPCD-R2-overlap12x4` | `OVERLAP_CHUNKS` | `chunk = 12`, `overlap = 4` | instrumentation run became unstable / no usable perf payload; parked pending a dedicated debug pass |
| `VPCD-R3-fast-promote-then-refine` | `FAST_PROMOTE_THEN_REFINE` | not benchmarked yet | current implementation is not yet a distinct two-pass strategy, so it is not worth promoting before the refine path exists |

## Runtime shrink lanes on the recovered `A4` local artifact control

These runs used the rebuilt `VPCD-A4-384x64-L1` source candidate bundle staged locally into the Android CPU benchmark namespace, not the older `1024 x 128` control bundle.

| Lane | Strategy | Parameters | Local status |
| --- | --- | --- | --- |
| `VPCD-A4-R0` | `FULL_TRANSCRIPT` | control | punctuation-only pass; `sessionInitMs=11558`; `medianProcessMs=46381`; `exactMatchCount=2/2`; `canonicalExactMatch=true`; unified app-level smoke also pass with `punctuationPromotionMs=86969`; current safe fallback on the recovered `A4` artifact |
| `VPCD-A4-R1-tail12` | `TAIL_WINDOW` | `tail = 12` | punctuation-only pass with `allowQualityDrift`; `sessionInitMs=7952`; `medianProcessMs=31128`; `exactMatchCount=1/2`; `canonicalExactMatch=true`; unified app-level smoke also pass with `punctuationPromotionMs=13706`; current local runtime winner on `A4` |

App-level `RealtimePerfInstrumentationTest` on the same `A4` local artifact control:

- `VPCD-A4-R0`
  - `rawFinalVisibleMs = 3161`
  - `punctuationPromotionMs = 85277`
  - `finalTotalMs = 86735`
- `VPCD-A4-R1-tail12`
  - `rawFinalVisibleMs = 2694`
  - `punctuationPromotionMs = 13026`
  - `finalTotalMs = 14170`

Interpretation:

1. `R1-tail12` on `A4` reduced punctuation promotion by about `84.73%` vs `A4-R0`.
2. `R1-tail12` on `A4` reduced final total latency by about `83.66%` vs `A4-R0`.
3. `R1-tail12` is still a `YELLOW` strategy because exact-match dropped to `1 / 2`, even though the canonical sample stayed exact.

Unified app-level smoke on the same `A4` local artifact control, using the same `MainActivity` flow with `Intent` extras:

- `VPCD-A4-R0`
  - `rawFinalVisibleMs = 2975`
  - `punctuationPromotionMs = 86969`
  - `finalTotalMs = 88169`
- `VPCD-A4-R1-tail12`
  - `rawFinalVisibleMs = 3002`
  - `punctuationPromotionMs = 13706`
  - `finalTotalMs = 14924`

Interpretation:

1. The unified smoke path confirms the same runtime ordering as the direct perf harness.
2. `A4-R1-tail12` reduces smoke-path `punctuationPromotionMs` by about `84.24%` vs `A4-R0`.
3. `A4-R1-tail12` remains the local runtime winner on the recovered `A4` artifact, with `A4-R0` kept as the safe fallback.

## Proven local artifacts

Generated override manifests:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/manifests/vpcd-a0-control-1024x128-l2.bundle_manifest.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/manifests/vpcd-a1-512x64-l2.bundle_manifest.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/manifests/vpcd-a2-384x64-l2.bundle_manifest.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/manifests/vpcd-a3-256x48-l2.bundle_manifest.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/manifests/vpcd-a4-384x64-l1.bundle_manifest.json`

Dry-run quantize roots already accepted:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/quantize-dryrun-a1`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/quantize-dryrun-a4`

Measured local reports:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/reports/vpcd-a1-512x64-l2-golden.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/reports/vpcd-a1-512x64-l2-latency.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/reports/vpcd-a4-384x64-l1-golden.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/reports/vpcd-a4-384x64-l1-latency.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/reports/vpcd-a4-384x64-l1-compiled-metadata.json`
- `D:/DS-AI/BKMeeting-Research/BKMeeting/artifacts/perf/20260525-phase8-a4-unified-smoke`

Recovered AI Hub evidence for the primary lane:

- `D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/vpcd_option1_local_aimet/prepared-artifact-phase8-a4-384x64-l1.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/vpcd_option1_local_aimet/compile-run-phase8-a4-384x64-l1.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/records/vpcd_option1_local_aimet/live-run-phase8-a4-384x64-l1.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/aihub/deploy/vpcd/phase8-a4-384x64-l1/deployment_manifest.json`
- `D:/DS-AI/BKMeeting-Research/python-model-test/build/phase8/android-bundles/vpcd-a4-384x64-l1/bundle_manifest.json`

## Next local gates

Before any cloud-device validation resumes:

1. keep `A4` as the primary pre-NPU lane; its compile/live/deployment/android-bundle chain is now frozen locally
2. keep `A1` only as a diagnostic challenger for future QNN/device proof, not as the default winner
3. treat `A1` as **not yet pre-staged**: the local AIMET container still exits during the final export path, so fallback handoff is not as clean as the primary lane
4. avoid spending more local AIMET time on `A2` and `A3` until export instability is addressed
5. keep `A4-R0` as the safe runtime fallback on the recovered artifact
6. keep `A4-R1-tail12` as the current local runtime winner and first serious cloud challenger
7. do not promote `A4-R1-tail12` into the shipping config until the `YELLOW` quality trade-off is explicitly accepted or improved
8. only reopen the fallback artifact `A1` if `A4-R1-tail12` disappoints on the real QNN/device path
9. only benchmark rebuilt `GREEN` lanes on Android or cloud-device QNN paths, unless the explicit purpose is to validate the `YELLOW` challenger trade-off
