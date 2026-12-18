# X 12.52 UI-only candidate: review and verification

Base: `263243f44bbc9507a11189ed7916d7c20a6c955a`. This isolated source is not a release.
There must be exactly two selectable owner patches, `Strict lists only` and `Copy media URL`.
Do not ship the previous six patches, Ahmed's extension resources, or private APK/test output in this candidate.

## Input provenance gates

- Original normal Uptodown XAPK, unmodified: https://twitter.en.uptodown.com/android/download/1253914288-x
- SHA-256: `720b9d941a96c206829af49c57e79230b9add472dd42c29b8805525dca3c5e26`; 181,160,584 bytes.
- Base: `com.twitter.android`, `12.52.0-prod.01`, code `312520001`, min SDK 29.
  Signer SHA-256: `0fd9a0cfb07b65950997b4eaebdc53931392391aa406538a3b04073bc2ce2fe9`.
- There are one base and 68 distinct, signed splits. The actual XAPK contains no outer `manifest.json`;
  Android's own manifests are authoritative. The base omits native arm64 libraries;
  the verified `config.arm64_v8a` split carries them.
- Preserve raw XAPK, base for local static inspection, and any official stock-merge output as three
  distinct inputs. Keep the local Defender receipts outside Git (the original and each module were
  checked separately), and recheck the relevant SHA before use. No upload, repackage-for-input,
  renaming, authentication changes, or missing-split substitutions.

## Scope and tests

1. No foreign home feed is rendered during cold start, loading, no pins, or unknown state. With a
   known list present, order/selection follow actual list IDs. The owner patch owns this surface;
   do not select Ahmed's `Customize timeline top bar` at the same time.
2. Native long-press uses one snapshot of the selected media. Clipboard only accepts an active
   extension row; no hidden source, previous item, extra post-menu implementation, or network I/O.
3. Run standalone Java synthetic contracts and both Python input-fixture suites. Run
   `./gradlew -Pmorphe.x1252.candidate=true :patches:buildAndroid :patches:x1252CandidateTest --no-daemon`
   to inspect the actual bundle. Candidate APK test commands also require `-Pmorphe.x1252.candidate=true`.
   Trusted input receipts and exact binaries are required for the explicitly invoked real APK tests. The APKM and XAPK provenance
   paths are separate. Both source orders must run from clean state; patching is not installation.
4. Device acceptance is a separate permission and stage. Verify the actual list screen and selected
   link, a normal external link through the OS default browser after restart, and a consented
   timestamped new DM round trip. Keep the existing X unchanged. The root/owner must separately
   approve any device operation and any publication/merge. No install or sign-in at this stage.

Use Manager 2.11.0 and independently verified Ahmed v1.36.0, whose attested MPP SHA-256 is
`a887ccb2f7030ff6182c5364bd921475ce7969839865488d9bcd14e5d305a26c`.
A source list, synthetic pass, dependency resolution, or built test bundle alone is not device acceptance.
