# Release enzimOS Remote for Android

Use the original Remote release key for every update to `dev.enzim.remote`.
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

Use Android Build Tools 36.1.0 on PATH. The private signing directory holds
`release.p12` and `password`, both mode 0600. Keep it outside the checkout and
the build host. If building elsewhere, transfer only the unsigned APKs.

```sh
scripts/sign-release KEY_DIR app/build/outputs/apk/release OUTPUT
```

This aligns and signs both APKs and refuses a wrong key, application ID,
architecture or debuggable build. `OUTPUT` holds the APKs and `SHA256SUMS`.

## Publish on GitHub

Set `commit` to the recorded build commit and `notes` to the release notes file.
Use the configured Git signing key. Include compatibility changes and the
certificate fingerprint in the release notes. Attach only the two signed APKs
and their checksums.

```bash
tag="v$version"
git tag -s "$tag" "$commit" -m "enzimOS Remote $version"
git verify-tag "$tag"
git push origin "refs/tags/$tag"
gh release create "$tag" --verify-tag --title "enzimOS Remote $version" \
  --notes-file "$notes" "$OUTPUT"/*.apk "$OUTPUT/SHA256SUMS"
```

## Publish on F-Droid

The repository at `https://packages.enzim.dev/fdroid/repo` offers the five
newest GitHub releases, unchanged. Only its index is signed here, with a
separate repository key. Losing that key means everyone has to add the
repository again, but installed apps keep working.

Create the key once:

```sh
keytool -genkeypair -storetype PKCS12 -keystore REPO_KEY.p12 -alias enzim-fdroid \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=enzimOS F-Droid repository" \
  -storepass:file PASSWORD_FILE
```

Add `fdroid/metadata/dev.enzim.remote/en-US/changelogs/VERSION_CODE.txt`
(at most 500 characters) before building. Install fdroidserver 2.4.6 in a
Python virtual environment, put it and Build Tools 36.1.0 on PATH, then run

```sh
scripts/fdroid-repo NEW_DIR --keystore REPO_KEY.p12 --password-file PASSWORD_FILE
scripts/fdroid-upload NEW_DIR/repo --delivery ENZIMOS_ARCH_RELEASE        # lists the changes
scripts/fdroid-upload NEW_DIR/repo --delivery ENZIMOS_ARCH_RELEASE --go
```

The first command prints the fingerprint and the link for the website. The
upload needs the storage credentials that `deploy/delivery.json` of
enzimos-arch-release names. APKs are cached for a year and never replaced; all
other files are revalidated on every request.

After the upload, update the download page: in a checkout of the website, run
`tools/release/phone-link.py NEW_DIR/repo` and commit the two files it writes.

### Withdraw a version

F-Droid clients refuse an index older than the one they have, so build a new
one without the bad version and upload it:

```sh
scripts/fdroid-repo NEW_DIR --without VERSION --keystore REPO_KEY.p12 --password-file PASSWORD_FILE
```

The upload keeps files the new index no longer names until the next upload, so
clients still reading the old index finish their downloads. To take the
withdrawn APK offline at once, delete it from the bucket by hand.

Android does not install an older version over a newer one. Phones that already
have the bad version need a fixed release with a higher `versionCode`.
