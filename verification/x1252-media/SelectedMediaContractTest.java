package app.xfeedcleanup.extension.x1252;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Standalone JVM contract tests, no Android, real media, network or target APK needed. */
public final class SelectedMediaContractTest {
    static final class Row {
        final Object key;
        Row(Object key) { this.key = key; }
    }
    private static final SelectedMediaSheet.NativeRows<Row> rows = new SelectedMediaSheet.NativeRows<Row>() {
        public Object key(Row row) { return row.key; }
        public Row newCopyRow(SelectedMediaAction key) { return new Row(key); }
    };
    static void check(boolean b, String reason) { if (!b) throw new AssertionError(reason); }
    static String url(Object key) { return SelectedMediaAction.urlForRowKey(key); }

    public static void main(String[] args) {
        String first = "https://pbs.twimg.com/media/FIRST?name=small";
        String second = "https://pbs.twimg.com/media/SECOND?format=webp&name=large";
        Row download = new Row("native-save"), cancel = new Row("native-dismiss");
        List<Row> nativeRows = Arrays.asList(download, cancel);
        // Two media items; pick the second. A previous menu's row must never leak.
        List<Row> firstSheet = SelectedMediaSheet.rows(nativeRows, SelectedMediaAction.image(first), rows);
        List<Row> secondSheet = SelectedMediaSheet.rows(firstSheet, SelectedMediaAction.image(second), rows);
        check(secondSheet.size() == 3 && secondSheet.get(0) == download && secondSheet.get(1) == cancel, "native rows");
        check(second.equals(url(secondSheet.get(2).key)), "wrong selected photo or lost query");
        check(first.equals(url(firstSheet.get(2).key)) && nativeRows.size() == 2, "mutated native/prior sheet");
        check(SelectedMediaSheet.rows(secondSheet, SelectedMediaAction.image(second), rows).size() == 3, "duplicate action");
        check(SelectedMediaSheet.rows(secondSheet, null, rows).equals(nativeRows), "unresolved keeps stale row");
        SelectedMediaAction oldKey = (SelectedMediaAction) firstSheet.get(2).key;
        SelectedMediaAction currentKey = (SelectedMediaAction) secondSheet.get(2).key;
        check(SelectedMediaAction.urlForCurrentRow(oldKey, currentKey) == null, "stale click copied a prior URL");
        check(SelectedMediaAction.urlForCurrentRow(currentKey, null) == null, "unknown menu copied media");
        check(second.equals(SelectedMediaAction.urlForCurrentRow(currentKey, currentKey)), "active selection did not copy");
        check(url(download.key) == null && url(null) == null, "intercepted native action");
        check(SelectedMediaSheet.rows(nativeRows, null, rows) == nativeRows, "unknown selection changed native menu");
        check(SelectedMediaSheet.rows(Collections.<Row>emptyList(), SelectedMediaAction.image(first), rows).isEmpty(), "invented menu");

        String low = "https://video.twimg.com/ext_tw_video/FIRST/small.mp4";
        String high = "https://video.twimg.com/ext_tw_video/FIRST/high.mp4?tag=example";
        SelectedMediaAction.Variants v = new SelectedMediaAction.Variants();
        v.offer(low,"video/mp4",123);
        v.offer("https://video.twimg.com/playlist.m3u8","application/x-mpegURL",99999);
        v.offer("https://video.twimg.com/trailer.mp4","application/octet-stream",99999);
        v.offer("https://elsewhere.invalid/good.mp4","video/mp4",99999);
        v.offer(high,"VIDEO/MP4",300);
        SelectedMediaAction chosenVideo = v.freeze();
        check(high.equals(url(chosenVideo)), "did not select offered MP4");
        String gif = "https://video.twimg.com/tweet_video/SECOND.mp4";
        SelectedMediaAction.Variants g = new SelectedMediaAction.Variants();
        g.offer(gif, "video/mp4", -1);
        check(gif.equals(url(g.freeze())) && high.equals(url(chosenVideo)), "GIF not isolated from video");
        SelectedMediaAction.Variants hlsOnly = new SelectedMediaAction.Variants();
        hlsOnly.offer("https://video.twimg.com/HLS/only.m3u8","application/x-mpegURL",1000);
        check(hlsOnly.freeze() == null, "invented fallback URL");
        for (String invalid : new String[] {null,"","http://pbs.twimg.com/media/X","https://pbs.twimg.com.attacker.invalid/media/X",
                    "https://user@pbs.twimg.com/media/X","https://pbs.twimg.com:8443/media/X","https://x.com/user/status/1",
                    "https://pbs.twimg.com/profile_images/X","https://pbs.twimg.com/media/","https://pbs.twimg.com/media/../account",
                    "https://pbs.twimg.com/media/X#ignored","https://pbs.twimg.com/media/X\n"}) {
            check(SelectedMediaAction.image(invalid) == null, "accepted invalid image");
        }
        SelectedMediaSheet.NativeRows<Row> wrong = new SelectedMediaSheet.NativeRows<Row>() {
            public Object key(Row row) { return row.key; }
            public Row newCopyRow(SelectedMediaAction key) { return cancel; }
        };
        check(SelectedMediaSheet.rows(nativeRows, chosenVideo, wrong) == nativeRows, "added a wrong callback");
        SelectedMediaSheet.NativeRows<Row> missingLayout = new SelectedMediaSheet.NativeRows<Row>() {
            public Object key(Row row) { return row.key; }
            public Row newCopyRow(SelectedMediaAction key) { throw new IllegalStateException("fixture"); }
        };
        check(SelectedMediaSheet.rows(secondSheet, chosenVideo, missingLayout).equals(nativeRows), "stale row on binding failure");
        System.out.println("PASS selected-photo/video/GIF, native row preservation, stale/duplicate removal, rejected inputs");
    }
}
