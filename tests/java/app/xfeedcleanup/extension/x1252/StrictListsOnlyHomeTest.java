package app.xfeedcleanup.extension.x1252;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class StrictListsOnlyHomeTest {
    private static final class Pin {
        final String id;
        Pin(String id) { this.id = id; }
    }
    private static final class Entry {
        final Object payload;
        Entry(Object payload) { this.payload = payload; }
    }
    private static final Entry UNKNOWN = new Entry(new Object() {
        @Override public String toString() { return "ListPinnedTimeline(id=111)"; }
    });
    private static final Entry FOR_YOU = new Entry("For You");
    private static final Entry FOLLOWING = new Entry("Following");
    private static final Entry CORRUPT = new Entry(null);
    private static final Entry A = new Entry(new Pin("111"));
    private static final Entry B = new Entry(new Pin("222"));
    private static final StrictListsOnlyHome.Binding<Entry, Pin> BIND = new StrictListsOnlyHome.Binding<Entry, Pin>() {
        @Override public Object timeline(Entry tab) {
            if (tab == CORRUPT) throw new ClassCastException();
            return tab.payload;
        }
        @Override public String listId(Pin pin) { return pin.id; }
    };
    private static final class Screen implements StrictListsOnlyHome.Surface<Entry> {
        int notices, pages, selected;
        List<Entry> tabs;
        StrictListsOnlyHome.Notice notice;
        public void showNotice(StrictListsOnlyHome.Notice value) {
            notices++; notice = value; tabs = null; selected = -1;
        }
        public void showLists(List<Entry> kept, int index) {
            pages++; tabs = kept; notice = null; selected = index;
        }
    }
    private static int tests;
    private static void expect(String name, boolean ok) {
        if (!ok) throw new AssertionError(name);
        tests++;
    }
    private static void render(Screen screen, boolean loaded, String selected, Entry... entries) {
        StrictListsOnlyHome.render(loaded, Arrays.asList(entries), Pin.class, selected, BIND, screen);
    }
    public static void main(String[] args) {
        Screen s = new Screen();
        render(s, false, null, FOR_YOU, FOLLOWING);
        expect("cold default tabs must not mount a pager", s.notice == StrictListsOnlyHome.Notice.LOADING && s.pages == 0);
        render(s, false, "111", A);
        expect("stale pin snapshot during load must not leak", s.tabs == null && s.pages == 0);
        StrictListsOnlyHome.render(true, null, Pin.class, "111", BIND, s);
        expect("missing snapshot is still loading", s.notice == StrictListsOnlyHome.Notice.LOADING && s.pages == 0);
        render(s, true, null);
        expect("zero pins has its own surface", s.notice == StrictListsOnlyHome.Notice.NO_PINNED_LISTS && s.pages == 0);
        render(s, true, null, UNKNOWN, FOR_YOU, FOLLOWING, CORRUPT, null, new Entry(new Pin("")), new Entry(new Pin("  ")));
        expect("unknown / spoofed label / malformed / missing id stay out", s.tabs == null && s.pages == 0);
        render(s, true, null, UNKNOWN, A, CORRUPT);
        expect("one actual pin only", s.tabs.equals(Collections.singletonList(A)) && s.selected == 0);
        List<Entry> mutableInput = Arrays.asList(B, UNKNOWN, A, FOLLOWING);
        StrictListsOnlyHome.render(true, mutableInput, Pin.class, "111", BIND, s);
        expect("multiple pins kept in input order; selection follows id", s.tabs.equals(Arrays.asList(B, A)) && s.selected == 1);
        expect("the input was not mutated", mutableInput.equals(Arrays.asList(B, UNKNOWN, A, FOLLOWING)));
        boolean immutable = false;
        try { s.tabs.clear(); } catch (UnsupportedOperationException expected) { immutable = true; }
        expect("header and pager share an immutable snapshot", immutable);
        render(s, true, "111", UNKNOWN, B, FOLLOWING);
        expect("removed selection chooses first remaining list, never the old index", s.tabs.equals(Collections.singletonList(B)) && s.selected == 0);
        int before = s.pages;
        render(s, true, "222", FOLLOWING, UNKNOWN);
        expect("removing last pin replaces old content; no new pager", s.tabs == null && s.pages == before && s.notice == StrictListsOnlyHome.Notice.NO_PINNED_LISTS);
        render(s, true, null, A);
        before = s.pages;
        render(s, false, "111", A);
        expect("reload replaces previously visible content", s.tabs == null && s.pages == before && s.notice == StrictListsOnlyHome.Notice.LOADING);
        System.out.println("StrictListsOnlyHome policy: " + tests + " expectations passed (synthetic surface, not the X app).");
    }
}
