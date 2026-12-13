---
name: Release checklist
about: Steps to cut a release of the crate and the npm package.
title: "Release vX.Y.Z"
labels: ["release"]
assignees: ""
---

## Before tagging

- [ ] Everything planned for this release is merged into `main`
- [ ] Version bumped to `X.Y.Z` in `Cargo.toml` and `package.json` (follow semver: breaking changes need a major bump)
- [ ] `CHANGELOG.md` has a `X.Y.Z` section covering breaking changes, additions, changes and deprecations
- [ ] README install snippets point at the new version where the major or minor changed
- [ ] CI checks pass on `main` (`check-all`, `check-lint`, `check-format`)
- [ ] `cargo publish --dry-run` passes, and `cargo package --list` includes the `android/` and `ios/` sources but no build output or local files
- [ ] `npm pack --dry-run` lists only `dist-js` and `README.md`

## Testing

- [ ] Example app tested on a real Android device
- [ ] Example app tested on a real iPhone
- [ ] Torch during an active barcode scan (Android), if the scanner integration changed

## Release

- [ ] Tag `vX.Y.Z` on `main` and publish a GitHub release with the changelog section as notes
- [ ] `Publish Crate to crates.io` workflow succeeded, and the version is on crates.io
- [ ] `Publish Package to npmjs` workflow succeeded, and the version is on npm with provenance
