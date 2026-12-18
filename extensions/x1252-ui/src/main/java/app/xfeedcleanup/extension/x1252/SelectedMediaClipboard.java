package app.xfeedcleanup.extension.x1252;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.PersistableBundle;
import android.widget.Toast;

/** Android endpoint. No static Activity or media, I/O, log, network or storage. */
public final class SelectedMediaClipboard {
    private SelectedMediaClipboard() {}

    public static String label() {
        return "ja".equals(java.util.Locale.getDefault().getLanguage())
            ? "メディアURLをコピー" : "Copy media URL";
    }

    /** True means only that the row belongs to this extension. Never dispatch it to X. */
    public static boolean onSelect(Context context, Object clickKey, SelectedMediaAction currentMenuKey) {
        if (!(clickKey instanceof SelectedMediaAction)) return false;
        // Never dispatch our row to X; stale or mismatched invocations do nothing.
        String url = SelectedMediaAction.urlForCurrentRow(clickKey, currentMenuKey);
        if (context == null || url == null) return true;
        try {
            ClipboardManager clipboard = context.getSystemService(ClipboardManager.class);
            if (clipboard != null) {
                ClipData clip = ClipData.newPlainText(label(), url);
                // Keep previews of the address out of Android's clipboard UI where supported.
                PersistableBundle extras = new PersistableBundle();
                extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
                clip.getDescription().setExtras(extras);
                clipboard.setPrimaryClip(clip);
                return true;
            }
        } catch (RuntimeException unavailable) {
            // E.g. an unavailable clipboard when a window is being dismissed; do not retry.
        }
        try {
            Toast.makeText(context, "ja".equals(java.util.Locale.getDefault().getLanguage())
                ? "URLをコピーできませんでした" : "Could not copy the URL", Toast.LENGTH_SHORT).show();
        } catch (RuntimeException ignored) {
            // The context may no longer have a window; do not leak it.
        }
        return true;
    }
}
