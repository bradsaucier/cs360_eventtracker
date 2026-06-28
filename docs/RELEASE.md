# Release Runbook

Use this checklist before publishing a release.

## Preflight

- Confirm the changelog is current.
- Run `./gradlew test lint assembleRelease`.
- Confirm no signing keys or local paths are staged.
- Confirm SMS permission behavior is still documented.

## GitHub Release

1. Tag the release with a semantic version, such as `v1.0.0`.
2. Publish a GitHub release from the tag.
3. Let the release workflow attach the unsigned APK.
4. Build and sign production artifacts outside source control.

## Rollback

If a release has a critical defect:

- Mark the GitHub release as pre-release or remove the artifact.
- Open a high-priority issue with reproduction steps.
- Patch from `main`.
- Publish a corrected patch release.
