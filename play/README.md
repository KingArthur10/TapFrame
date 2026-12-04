# Google Play

- `listing.md`: store listing text and settings.
- `forms.md`: answers for the App content forms (data safety, content rating, audience, ads).
- `graphics/`: icon and feature graphic (SVG sources; `render.sh` makes the PNGs).

## Building an upload

1. Commit everything and build from a clean `main`: the versionCode is the commit count (`git rev-list --count HEAD`), so it only goes up and matches a commit. Play rejects a versionCode it has already seen.
2. `cd tapframe && ./gradlew bundleRelease`
3. Upload `tapframe/app/build/outputs/bundle/release/app-release.aab`.

The bundle is signed with the release key from `tapframe/local.properties`, which is the Play **upload key**; Google re-signs installs with the app signing key it holds (Play App Signing). Settings → About in the app shows the version and versionCode.
