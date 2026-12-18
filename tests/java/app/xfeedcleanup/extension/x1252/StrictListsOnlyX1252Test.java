package app.xfeedcleanup.extension.x1252;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class StrictListsOnlyX1252Test {
    public static final class Tab {
        public final Object a;
        Tab(Object value) { a = value; }
    }
    public static final class Generic {
        public final Object b;
        Generic(Object value) { b = value; }
    }
    public static final class ListPin {
        public final ListValue b;
        ListPin(ListValue value) { b = value; }
    }
    public static final class ListValue {
        public final long a;
        ListValue(long id) { a = id; }
    }
    public static final class Child {
        private final Object config;
        Child(Object config) { this.config = config; }
        public Object a() { return config; }
    }
    public static final class Pages {
        public final List<?> a;
        public final int b;
        Pages(List<?> items, int selected) { a = items; b = selected; }
    }
    private static final Object MIMIC = new Object() {
        @Override public String toString() { return "ListPinnedTimeline(list=XList(listId=101))"; }
    };
    private static final ListPin PIN1 = new ListPin(new ListValue(101));
    private static final ListPin PIN2 = new ListPin(new ListValue(102));
    private static final ListPin UNPARSEABLE = new ListPin(null);
    private static final Tab LIST1 = new Tab(new Generic(PIN1));
    private static final Tab LIST2 = new Tab(new Generic(PIN2));
    private static final Tab UNKNOWN = new Tab(new Generic(MIMIC));
    private static final Tab FOR_YOU = new Tab("For You");
    private static final Tab FOLLOWING = new Tab("Following");
    private static int passed;

    private static void expect(String name, boolean value) {
        if (!value) throw new AssertionError(name);
        passed++;
    }

    private static Pages pages(List<?> tabs, int selected) {
        Child[] values = new Child[tabs.size()];
        for (int i = 0; i < tabs.size(); i++) values[i] = new Child(tabs.get(i));
        return new Pages(Arrays.asList(values), selected);
    }

    public static void main(String[] args) throws ReflectiveOperationException {
        StrictListsOnlyX1252.Schema b = new StrictListsOnlyX1252.Schema(
                Tab.class, Generic.class, ListPin.class, ListValue.class, Pages.class, Child.class);

        List<Tab> defaults = Arrays.asList(FOR_YOU, FOLLOWING);
        expect("native startup state kept internally", b.preferListTabs(defaults) == defaults);
        expect("startup defaults cannot mount either renderer", !b.shouldRenderHome(pages(defaults, 0)));
        expect("cold load: null snapshot cannot mount", !b.shouldRenderHome(null));
        expect("loaded: zero pins cannot mount", !b.shouldRenderHome(pages(Collections.emptyList(), 0)));
        expect("new/modded pinned type or invalid id excluded before mapping",
                b.keepRawPins(Arrays.asList(PIN2, MIMIC, UNPARSEABLE, new ListPin(new ListValue(0)), null, PIN1))
                        .equals(Arrays.asList(PIN2, PIN1)));
        expect("missing raw list is treated as empty", b.keepRawPins(null).isEmpty());
        expect("nonlist/mismatched restoration never mounts",
                !b.shouldRenderHome(pages(Arrays.asList(LIST1, FOR_YOU), 0)));
        expect("selected index invalid cannot mount", !b.shouldRenderHome(pages(Arrays.asList(LIST1), 1)));
        List<?> one = b.preferListTabs(Arrays.asList(FOR_YOU, LIST1, UNKNOWN));
        expect("one valid list mounts", one.equals(Arrays.asList(LIST1)) && b.shouldRenderHome(pages(one, 0)));
        List<?> two = b.preferListTabs(Arrays.asList(UNKNOWN, LIST2, FOR_YOU, LIST1));
        expect("public snapshot contains only the two lists in original order",
                two.equals(Arrays.asList(LIST2, LIST1)) && b.shouldRenderHome(pages(two, 1)));
        expect("selection maps by list id across reorder",
                b.selectionIndex(Arrays.asList(LIST1, LIST2), 0, two) == 1);
        expect("unknown old selection falls to first list, not nonlist feed",
                b.selectionIndex(defaults, 1, two) == 0);
        expect("last pin removed goes to guarded internal state; native callback left alone",
                b.selectionIndex(two, 1, defaults) == -1 && !b.shouldRenderHome(pages(defaults, 1)));
        expect("same synthetic callback serving other screens not touched",
                b.selectionIndex(Arrays.asList("other"), 0, Arrays.asList("other", "items")) == -1);
        expect("missing exact runtime classes never permit Home", !StrictListsOnlyX1252.shouldRenderHome(null));
        System.out.println("StrictListsOnlyX1252 binding: " + passed + " expectations passed (fixtures, not an app UI run).");
    }
}
