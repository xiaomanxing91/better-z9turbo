# iQOO iOS Theme v0.44.1

## Release status

- The source tag `v0.44.1` already exists remotely and points to the earlier
  `474fa89ce5c901bf9d8ac835bc314e4d209fb7b4` snapshot.
- The current working tree now reports `versionCode = 45` and `versionName = 0.44.1`.
  The APK below is the rebuilt candidate from the newer validation commit.
- Do not replace the existing remote tag or claim that this rebuilt APK is attached to the
  existing Release until GitHub asset upload is available.
- No GitHub Release was created by this task. The local `gh release list` query returned no
  release rows in this environment, so Release existence was not treated as confirmed.

## Changes

- Refined control-center page transitions and rail scrubbing.
- Added stable fast page reversal handling with entry-pop and rebound cleanup.
- Improved native connection material lifecycle and warning handling.
- Preserved music and connection page content during shade transitions.
- Added local validation and offline preflight tooling.

## Validation

- `pwsh -NoProfile -File scripts/check-local.ps1`
  - Layout, page motion, panel edit, panel geometry, SIM label and surface-state checks passed.
- `pwsh -NoProfile -File scripts/preflight-local.ps1`
  - PowerShell syntax checks for deploy scripts passed.
  - APK package identity and current project version passed.
- `pwsh -NoProfile -File scripts/check-deploy.ps1` is a device-free simulation suite for
  deployment, PID changes, stale logs, lock timeouts, material warnings and subprocess
  timeouts. It should be run again before publishing if the deployment scripts change.

## APK artifact

- Path `app/build/outputs/apk/debug/app-debug.apk`
- Size `167517` bytes
- SHA-256

  `be1b0d9213c2f0502288f65c422ec3eea350925c616d6d9299f674e0271449d6`

## Verification limits

- No physical-device acceptance was completed for this release candidate because the authorized device was
  offline.
- The APK has not been installed or uploaded by this task.
- Control-center screenshots and SystemUI logs from the older installed v43 package must not
  be used as evidence that this candidate passed.
- Before publication, reconcile the `v0.44.1` tag with the package version, run the local
  checks, install only through the approved deployment flow, verify LSPosed scope, restart
  SystemUI through the theme app, and complete the control-center screenshot and log matrix.
