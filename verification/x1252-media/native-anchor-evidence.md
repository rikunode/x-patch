# X 12.52.0-prod.01 — native selected-media binding evidence

Examined the verified `com.twitter.android` base contained in the supplied
XAPK, versionCode `312520001`, after recomputing SHA-256:
`1DF6BB7DBD2059F6B53458BB54A7765985E3BD79EC7ED7406CCEB50208645D96`.
No app or device was started, no account data was used, and no network or
login path was examined by this check. Offsets below are relative DEX
instruction code units in the original methods, not byte/file offsets.

| Scope | Observed chain |
| --- | --- |
| Post selected item | `classes9.dex` `com/x/urt/items/post/y4` label `DidLongPressMediaContent(clickedMedia=`; `w5.invoke` reads that media at `0x012f`, and builds native CopyPhoto / CopyLink / Download with that exact media. |
| Post native rows | `classes9.dex` `com/x/urt/items/post/media/u.c` branches for CopyLink `0x01ea`, CopyPhoto `0x0225`, Download `0x0246`; wraps in ActionSheetItem and freezes at `0x0372`. The single original display invoke is at `0x039b`, with rows in v7, callback in v8, Compose runtime v12. |
| Post native click | `classes6.dex` `com/x/ui/common/glass/r0.invoke` retrieves the clicked native row id at `0x00a2` then casts it to the original media action at `0x00a9`. The extension wraps the supplied pre-cast callback, consuming only its own immutable row key. Native ids are passed unchanged. |
| Do not duplicate built-in CopyLink | Post `w5.invoke` matches the selected media ID to a `MediaEntity` and uses its `expandedUrl` (`0x020b–0x023a`). The native CopyLink click uses this value via `x2` and the clipboard call at `0x05ca`, not the selected model's direct CDN variant. Native CopyPhoto is a different event. |
| Gallery selected item | `classes4.dex` `com/x/media/u3.invoke` saves the current model in the native `a4` callback at `0x0923`, scope byte 0, passes it in v9 to the sole menu invocation at `0x0935`. The scope binder accepts only an existing post-backed gallery and a captured object that is an exact member of its displayed collection. |
| Gallery native Save row | `classes4.dex` `com/x/media/a.e` constructs the native Save row `o1(icon, label, Function0)` at `0x00c6` after the Save-specific icon at `0x00c0`. The new row is added in this same native menu branch before the original Add into the existing list at `0x0151`, leaving Save, Speed, Quality and LoadIn4k intact. The render operation is `0x0173`. No new row for a gallery without native Save. |
| Exact display model | Image `com/x/models/u4.c`; GIF `com/x/models/r4.d`; video `com/x/models/x4.e`; variant `com/x/models/media/d3.a/b/c` (URL/bitrate/MIME). No post-wide parsing, no fallback to first image or poster, no fetching. |

The three original display/bind anchor shapes were rechecked against these
bytes and each matched uniquely. A static match says nothing about Android
runtime UI or clipboard behavior. Morphe must still apply both combined
bundles to the inspected input and verify the intended native invokes
survived. Run the combined install only in a separate owner-approved slot,
then check the visible selected second image, video and GIF for exact one-URL
clipboard behavior, default browser independence, and owner-run DM
regression without modifying the existing install.

The independent local test is `python verification/x1252-media/native-binding-fixture.py`.
It compiles the production Java binding against synthetic stand-ins for these
interfaces; it does **not** prove target APK/Android behavior. It verifies
ambiguity and stale post row handling, second photo/video/GIF selection,
unknown query and no-post rejection, one added row, and unchanged original
callbacks. Known public CDN rendition query parameters are retained; unknown
query parameters and non-CDN destinations are not copied. No protected chats
or message contents are read as part of this binding.
