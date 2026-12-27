# Release signing setup

The GitHub release workflow builds, verifies, and publishes a signed Android APK. It never exposes the release key in the repository or release assets.

## Required GitHub Actions secrets

```text
IMAGESHARE_KEYSTORE_BASE64
IMAGESHARE_KEYSTORE_PASSWORD
IMAGESHARE_KEY_ALIAS
IMAGESHARE_KEY_PASSWORD
```

The workflow builds an unsigned APK and runs tests and lint before accessing signing secrets. Only the signing step receives those secrets. It decodes the keystore into the runner's temporary directory and removes it when the step exits.

## Publish a prerelease

1. Increase `versionCode` and set `versionName` in `app/build.gradle.kts`. Add release notes at `docs/releases/vX.Y.Z.md` and update the changelog.
2. Push the reviewed commit to `main` and check CI. Create a signed tag named `vX.Y.Z` at that commit and push it.
3. Check the release workflow. It validates the tag against the build metadata, signs the APK, and checks its certificate against the expected SHA-256 fingerprint. The APK and checksum are attached to a GitHub prerelease. The R8 mapping is retained separately as a workflow artifact.
4. Download both assets into one directory and run `sha256sum -c app-release.apk.sha256`. Use `apksigner verify --verbose --print-certs app-release.apk` to confirm the signer against the original release keystore.

If publication fails before a release exists, run **Publish GitHub release** from `main` with the existing tag as input. The workflow builds the tagged source again using the matching CI dependency cache when available. It checks the remote tag against the checkout before publication. Leave the signed tag in place.

## Creating and storing the release key

- Generate one long-lived Android keystore with a strong, unique password and key password.
- Store the keystore and credentials in a private, backed-up credential store.
- Add only the four values above to the repository's GitHub Actions secrets.
- Never commit the keystore, passwords, or encoded keystore data to this repository.
