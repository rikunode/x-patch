package app.xfeedcleanup.extension.x1252;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Policy for the Home screen only. The version-specific adapter supplies the concrete X
 * ListPinnedTimeline type and reads the payload/id structurally. No labels, obfuscated
 * class-name guesses, titles, or user-controlled toString() values determine eligibility.
 * The policy is independent of the version-specific Home state and renderer hooks.
 */
public final class StrictListsOnlyHome {
    private StrictListsOnlyHome() {}

    public enum Notice { LOADING, NO_PINNED_LISTS }

    public interface Binding<T, P> {
        /** Returns the actual timeline payload of this home tab, or null for an unsupported shape. */
        Object timeline(T tab);
        /** The list's stable ID, not a tab index or a display name. */
        String listId(P pinnedList);
    }

    public interface Surface<T> {
        /** Replace both the header and the body. The X feed pager must not mount for a notice. */
        void showNotice(Notice notice);
        /** Header and pager must use this same snapshot, with the indicated item selected. */
        void showLists(List<T> tabs, int selectedIndex);
    }

    static <T, P> String approvedId(T tab, Class<P> pinnedListType, Binding<T, P> binding) {
        if (tab == null) return null;
        try {
            Object payload = binding.timeline(tab);
            if (payload == null || payload.getClass() != pinnedListType) return null;
            String id = binding.listId(pinnedListType.cast(payload));
            return id == null || id.trim().isEmpty() ? null : id;
        } catch (RuntimeException unsupportedShape) {
            // An unsupported shape is not evidence of a list.
            return null;
        }
    }

    public static <T, P> void render(
            boolean pinsLoaded, List<? extends T> homeTabs, Class<P> pinnedListType,
            String selectedId, Binding<T, P> binding, Surface<T> surface) {
        if (!pinsLoaded || homeTabs == null) {
            surface.showNotice(Notice.LOADING);
            return;
        }
        ArrayList<T> kept = new ArrayList<>();
        int selected = -1;
        for (T tab : homeTabs) {
            String id = approvedId(tab, pinnedListType, binding);
            if (id == null) continue;
            if (selected == -1 && id.equals(selectedId)) selected = kept.size();
            kept.add(tab);
        }
        if (kept.isEmpty()) {
            surface.showNotice(Notice.NO_PINNED_LISTS);
        } else {
            surface.showLists(Collections.unmodifiableList(kept), selected == -1 ? 0 : selected);
        }
    }
}
