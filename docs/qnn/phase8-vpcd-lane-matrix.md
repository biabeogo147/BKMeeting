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
| `VPCD-A4-384x64-L1` | `384 x 64` | `local_quality_parity` | override manifest generated; dry-run accepted; real quantize/export passed; host golden `GREEN`; host CPU latency near control; current local frontrunner |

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

## Next local gates

Before any cloud-device validation resumes:

1. keep `A4` as the primary local candidate to rebuild when device testing resumes
2. keep `A1` only as a diagnostic challenger for future QNN/device proof, not as the default winner
3. avoid spending more local AIMET time on `A2` and `A3` until export instability is addressed
4. only benchmark rebuilt `GREEN` lanes on Android or cloud-device QNN paths
