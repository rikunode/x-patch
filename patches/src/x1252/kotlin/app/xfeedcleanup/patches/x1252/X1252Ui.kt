package app.xfeedcleanup.patches.x1252

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.bytecodePatch

// A target descriptor, not evidence of compatibility. Selectable hooks must
// verify their 12.52 anchors before mutation; no legacy patch is compiled here.
internal val X1252_COMPATIBILITY = Compatibility(
    name = "X",
    packageName = "com.twitter.android",
    apkFileType = ApkFileType.APKM,
    targets = listOf(
        AppTarget(
            version = "12.52.0-prod.01",
            versionCode = 312520001,
            isExperimental = true,
            minSdk = 29,
            description = "Experimental X 12.52 candidate; not verified on-device.",
        ),
    ),
)

internal val x1252UiExtensionPatch = bytecodePatch {
    extendWith("extensions/x1252-ui.mpe")
}
