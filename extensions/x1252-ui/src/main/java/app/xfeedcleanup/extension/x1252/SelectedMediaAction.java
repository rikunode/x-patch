package app.xfeedcleanup.extension.x1252;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * Immutable row key, created from the native menu's CURRENT media object only.
 * Never pass a post, post-wide collection, session, or gallery index here. No URL
 * is fetched, reconstructed or logged; the original selected CDN URL is preserved.
 */
public final class SelectedMediaAction {
    private final String url;

    private SelectedMediaAction(String url) {
        this.url = url;
    }

    public static SelectedMediaAction image(String displayedUrl) {
        return valid(displayedUrl, false) ? new SelectedMediaAction(displayedUrl) : null;
    }

    /** Create one per selected video/GIF, not per post and not as a static cache. */
    public static final class Variants {
        private String best;
        private long bestRate = -1;

        /** Add only a variant explicitly supplied by that same native media object. */
        public void offer(String url, String mime, long bitrate) {
            if (!"video/mp4".equalsIgnoreCase(mime) || !valid(url, true)) return;
            long rank = Math.max(0L, bitrate); // GIFs can have a missing bitrate.
            if (best == null || rank > bestRate) {
                best = url;
                bestRate = rank;
            }
        }

        public SelectedMediaAction freeze() {
            return best == null ? null : new SelectedMediaAction(best);
        }
    }

    private static boolean valid(String value, boolean video) {
        if (value == null || value.isEmpty() || !value.equals(value.trim())) return false;
        try {
            URI uri = new URI(value);
            String host = video ? "video.twimg.com" : "pbs.twimg.com";
            String path = uri.getRawPath();
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !host.equalsIgnoreCase(uri.getHost())
                    || uri.getRawUserInfo() != null || uri.getRawFragment() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || path == null || !path.equals(uri.normalize().getRawPath())) return false;
            return video ? path.length() > 5 && path.endsWith(".mp4")
                : path.startsWith("/media/") && path.length() > "/media/".length()
                    && !path.endsWith("/");
        } catch (URISyntaxException e) {
            return false;
        }
    }

    // Package-private by design: a native action is never treated as one of ours.
    static String urlForRowKey(Object key) {
        return key instanceof SelectedMediaAction ? ((SelectedMediaAction) key).url : null;
    }

    /** Ignore a recycled row unless it still belongs to the current native menu. */
    static String urlForCurrentRow(Object key, SelectedMediaAction currentMenuKey) {
        return key == currentMenuKey ? urlForRowKey(key) : null;
    }
}
