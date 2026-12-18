# Gallery / native long-press: selected-item URL contract

Only the already displayed media item is in scope. Never attach this feature
to the post (…) menu, to a DM payload, to a download manager, or to authentication.
No network calls and no persisted previously selected media.

## What's implemented
* `SelectedMediaAction.image(url)` accepts an offered X image CDN URL and retains
  its exact text, including the query. For a native video/GIF instantiate one
  `SelectedMediaAction.Variants` per selected item, offer only **that item's**
  MP4 variants, then `freeze()`. No valid variant = omit the row. Do not
  synthesize a URL or fall back to the first attachment.
* Supply the resulting immutable key to `SelectedMediaSheet.rows`, with a copy
  row constructor and key accessor verified against the native sheet in the
  target APK. Preserve the native list's ordering and use its own immutable-list
  builder if it requires one. Do not store the media index or current item globally.
* Pass the clicked row's key, its UI context, and the exact action snapshot for
  the currently open menu to `SelectedMediaClipboard.onSelect(context, key,
  currentMenuKey)` before native sealed-action dispatch. Missing or mismatched
  menu identity never copies a URL. Only extra keys are consumed; native actions
  stay untouched. A denied/unavailable clipboard leaves existing contents alone.

## Runnable isolated contract check (JDK 17+)
From the repository root, create the output folder and use the local JDK. On
Windows use the equivalent paths with PowerShell or cmd.exe.

```sh
mkdir -p build/tmp/media-contract
base=extensions/x1252-ui/src/main/java/app/xfeedcleanup/extension/x1252
javac -encoding UTF-8 -proc:none -d build/tmp/media-contract \
  "$base/SelectedMediaAction.java" "$base/SelectedMediaSheet.java" \
  verification/x1252-media/SelectedMediaContractTest.java
java -cp build/tmp/media-contract app.xfeedcleanup.extension.x1252.SelectedMediaContractTest
```

This is synthetic JVM evidence, not evidence of any real X hook, gallery row,
Android clipboard write, or device behavior. The binding must remain
**unregistered** until a hash/scan-verified 12.52.0-prod.01 target demonstrates
the native gallery and long-press sheet's actual selected-item source, row
builder, unique click dispatch and resulting patched bytecode. Do not reuse
12.31 obfuscated names or declare 12.52 compatible just from its version name.
The visual acceptance test must independently demonstrate selecting the second
image, a video and a GIF, one exact offered URL per native long-press, and no
extra post (…) copy implementation from this source.
