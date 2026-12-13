# Release enzimOS Remote for Android

Use the original Remote release key for every update to `com.enzimos.remote`.
Losing it or its password prevents existing installations from updating.
The signing certificate's SHA-256 fingerprint is

```text
c89a1582c259a51afdf33c86c8630a281cd4857c228b2e6decac100d6ecfa3b0
```

## Build

Start from a clean, reviewed commit on main. Increase `versionCode` and set
`versionName` in `app/build.gradle.kts` before building. Record the commit with
`git rev-parse HEAD`. With JDK 21, Android SDK Platform 36 and Build Tools
installed, run

```sh
./gradlew :app:testReleaseUnitTest :app:assembleRelease
```

## Sign and verify

Use Bash with Android Build Tools 36.1.0 on PATH. Set `KEY_DIR` to the private
Remote signing directory containing `release.p12` and `password` (both mode
0600). Keep both outside the checkout and build host. Transfer only the
unsigned APKs to the signing host if building elsewhere. Set `INPUT` to their
directory and update the version and code below. Align before signing because
changing the archive afterwards invalidates its signatures.

```bash
set -euo pipefail
version=0.1.1
code=2
expected=c89a1582c259a51afdf33c86c8630a281cd4857c228b2e6decac100d6ecfa3b0
INPUT=${INPUT:-app/build/outputs/apk/release}
output=$(mktemp -d)
for abi in arm64-v8a x86_64; do
  apk="$output/enzimos-remote-$version-$abi.apk"
  zipalign -P 16 -f 4 "$INPUT/app-$abi-release-unsigned.apk" "$output/aligned"
  apksigner sign --ks "$KEY_DIR/release.p12" --ks-key-alias enzimos-remote \
    --ks-pass "file:$KEY_DIR/password" --v2-signing-enabled true \
    --v3-signing-enabled true --v4-signing-enabled false --out "$apk" "$output/aligned"
  zipalign -c -P 16 4 "$apk"
  certs=$(apksigner verify --verbose --print-certs "$apk")
  grep -Fx "Signer #1 certificate SHA-256 digest: $expected" <<<"$certs"
  for scheme in 2 3; do
    grep "^Verified using v$scheme scheme .*: true$" <<<"$certs"
  done
  info=$(aapt dump badging "$apk")
  grep -F "package: name='com.enzimos.remote' versionCode='$code' versionName='$version'" <<<"$info"
  grep -Fx "native-code: '$abi'" <<<"$info"
done
(cd "$output" && sha256sum *.apk > SHA256SUMS && sha256sum -c SHA256SUMS)
echo "$output"
```

## Publish

Set `commit` to the recorded build commit and `notes` to the release notes file.
Use the configured Git signing key.
Include compatibility changes and the certificate fingerprint in the release
notes. Attach only the two signed APKs and their checksums.

```bash
tag="v$version"
git tag -s "$tag" "$commit" -m "enzimOS Remote $version"
git verify-tag "$tag"
git push origin "refs/tags/$tag"
gh release create "$tag" --verify-tag --title "enzimOS Remote $version" \
  --notes-file "$notes" "$output"/*.apk "$output/SHA256SUMS"
download=$(mktemp -d)
gh release download "$tag" --dir "$download"
(cd "$download" && sha256sum -c SHA256SUMS)
cmp "$output/SHA256SUMS" "$download/SHA256SUMS"
```
