package app.xfeedcleanup.extension.x1252;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Bindings for the verified X 12.52 Home model. No writable/reflected private fields. */
public final class StrictListsOnlyX1252 {
    private static final Schema X = loadSchema();

    private StrictListsOnlyX1252() {}

    private static Schema loadSchema() {
        try {
            ClassLoader loader = StrictListsOnlyX1252.class.getClassLoader();
            return new Schema(
                    Class.forName("com.x.home.f1", false, loader),
                    Class.forName("com.x.home.r", false, loader),
                    Class.forName("com.x.models.pinnedtimelines.j", false, loader),
                    Class.forName("com.x.models.lists.a0", false, loader),
                    Class.forName("com.arkivanov.decompose.router.pages.a", false, loader),
                    Class.forName("com.arkivanov.decompose.d", false, loader));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException unavailable) {
            return null;
        }
    }

    /** Before the app's exhaustive pinned-type switch: unfamiliar entries cannot reach it. */
    public static List<?> keepRawPins(List<?> incoming) {
        if (X == null) return Collections.emptyList();
        return X.keepRawPins(incoming);
    }

    /** Keep the native internal fallback only when there are no displayable lists. */
    public static List<?> preferListTabs(List<?> tabs) {
        return X == null ? tabs : X.preferListTabs(tabs);
    }

    /** The authoritative screen guard, covering both headers and content. */
    public static boolean shouldRenderHome(Object childPages) {
        return X != null && X.shouldRenderHome(childPages);
    }

    /** Preserve the active list's id where possible; -1 means run the app's original logic. */
    public static int selectionIndex(List<?> oldTabs, int index, List<?> newTabs) {
        return X == null ? -1 : X.selectionIndex(oldTabs, index, newTabs);
    }

    static final class Schema implements StrictListsOnlyHome.Binding<Object, Object> {
        private final Class<?> tab;
        private final Class<?> generic;
        private final Class<?> list;
        private final Class<?> pages;
        private final Class<?> child;
        private final Class<Object> pinned;
        private final Field tabType;
        private final Field pinnedPayload;
        private final Field listPayload;
        private final Field listId;
        private final Field pagesItems;
        private final Field pagesSelected;
        private final Method childConfiguration;

        @SuppressWarnings("unchecked")
        Schema(Class<?> tab, Class<?> generic, Class<?> pinned, Class<?> list,
               Class<?> pages, Class<?> child) throws ReflectiveOperationException {
            this.tab = tab;
            this.generic = generic;
            this.pinned = (Class<Object>) pinned;
            this.list = list;
            this.pages = pages;
            this.child = child;
            tabType = tab.getField("a");
            pinnedPayload = generic.getField("b");
            listPayload = field(pinned, "b", list);
            listId = field(list, "a", long.class);
            pagesItems = field(pages, "a", List.class);
            pagesSelected = field(pages, "b", int.class);
            childConfiguration = child.getMethod("a");
            if (!tabType.getType().isAssignableFrom(generic)
                    || !pinnedPayload.getType().isAssignableFrom(pinned)
                    || childConfiguration.getReturnType() != Object.class) {
                throw new NoSuchFieldException("Unexpected Home schema");
            }
        }

        private static Field field(Class<?> type, String name, Class<?> expected)
                throws NoSuchFieldException {
            Field value = type.getField(name);
            if (value.getType() != expected) throw new NoSuchFieldException(name);
            return value;
        }

        @Override public Object timeline(Object entry) {
            if (entry == null || entry.getClass() != tab) return null;
            try {
                Object type = tabType.get(entry);
                return type != null && type.getClass() == generic ? pinnedPayload.get(type) : null;
            } catch (ReflectiveOperationException | RuntimeException invalid) {
                return null;
            }
        }

        @Override public String listId(Object entry) {
            if (entry == null || entry.getClass() != pinned) return null;
            try {
                Object model = listPayload.get(entry);
                if (model == null || model.getClass() != list) return null;
                long id = listId.getLong(model);
                return id > 0 ? Long.toString(id) : null;
            } catch (ReflectiveOperationException | RuntimeException invalid) {
                return null;
            }
        }

        private String tabId(Object entry) {
            return StrictListsOnlyHome.approvedId(entry, pinned, this);
        }

        List<?> keepRawPins(List<?> incoming) {
            if (incoming == null || incoming.isEmpty()) return Collections.emptyList();
            ArrayList<Object> kept = new ArrayList<>(incoming.size());
            for (Object entry : incoming) if (listId(entry) != null) kept.add(entry);
            return kept;
        }

        List<?> preferListTabs(List<?> tabs) {
            if (tabs == null || tabs.isEmpty()) return tabs;
            ArrayList<Object> kept = new ArrayList<>(tabs.size());
            for (Object entry : tabs) if (tabId(entry) != null) kept.add(entry);
            // Decompose can retain its invisible default pages at zero pins. Those pages do not
            // become visible unless the renderer guard can positively identify every page.
            return kept.isEmpty() || kept.size() == tabs.size() ? tabs : kept;
        }

        boolean shouldRenderHome(Object childPages) {
            if (childPages == null || childPages.getClass() != pages) return false;
            try {
                List<?> items = (List<?>) pagesItems.get(childPages);
                int selected = pagesSelected.getInt(childPages);
                if (items == null || selected < 0 || selected >= items.size()) return false;
                for (Object item : items) {
                    if (!child.isInstance(item) || tabId(childConfiguration.invoke(item)) == null) {
                        return false;
                    }
                }
                return true;
            } catch (ReflectiveOperationException | LinkageError | RuntimeException invalid) {
                return false;
            }
        }

        int selectionIndex(List<?> oldTabs, int index, List<?> newTabs) {
            if (newTabs == null || newTabs.isEmpty()) return -1;
            String selected = oldTabs != null && index >= 0 && index < oldTabs.size()
                    ? tabId(oldTabs.get(index)) : null;
            int preserved = 0;
            for (int i = 0; i < newTabs.size(); i++) {
                String id = tabId(newTabs.get(i));
                if (id == null) return -1; // shared synthetic navigation callback: not our list set
                if (id.equals(selected)) preserved = i;
            }
            return preserved;
        }
    }
}
