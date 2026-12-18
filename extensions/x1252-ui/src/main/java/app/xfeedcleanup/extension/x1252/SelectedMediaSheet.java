package app.xfeedcleanup.extension.x1252;

import java.util.ArrayList;
import java.util.List;

/**
 * Bound by a verified native sheet adapter: input rows and the selected media
 * must come from the very same menu invocation. No adapter = no menu patch.
 */
public final class SelectedMediaSheet {
    private SelectedMediaSheet() {}

    public interface NativeRows<R> {
        /** Return the native row's existing click key; leave unknown/non-action rows as null. */
        Object key(R row);
        /** Build a NEW row for label "Copy media URL" and this exact click key. */
        R newCopyRow(SelectedMediaAction key);
    }

    /** Only changes our extra row; never mutates the list that belongs to X. */
    public static <R> List<R> rows(List<R> source, SelectedMediaAction current, NativeRows<R> adapter) {
        if (source == null || source.isEmpty() || adapter == null) return source;
        ArrayList<R> result = null;
        int index = 0;
        for (R row : source) {
            Object key;
            try {
                key = row == null ? null : adapter.key(row);
            } catch (RuntimeException | LinkageError unknownNativeRow) {
                // No verified adapter on this native layout. Do not rebuild the sheet.
                return source;
            }
            if (key instanceof SelectedMediaAction) {
                if (result == null) result = new ArrayList<R>(source.subList(0, index));
            } else if (result != null) {
                result.add(row);
            }
            index++;
        }
        if (current != null) {
            // A wrong key could invoke an unrelated native action: don't append.
            try {
                R copyRow = adapter.newCopyRow(current);
                if (copyRow != null && adapter.key(copyRow) == current) {
                    if (result == null) result = new ArrayList<R>(source);
                    result.add(copyRow);
                }
            } catch (RuntimeException | LinkageError unknownNativeLayout) {
                // Keep existing native actions; if the caller reused a menu,
                // we still remove the stale extension key recognized above.
            }
        }
        return result == null ? source : result;
    }
}
