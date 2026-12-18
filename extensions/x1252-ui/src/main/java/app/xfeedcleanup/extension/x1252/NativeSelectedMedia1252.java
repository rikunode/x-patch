package app.xfeedcleanup.extension.x1252;

import android.content.Context;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.util.List;

/** Narrow binding for the statically matched X 12.52 media sheets. All unknowns are no-ops. */
public final class NativeSelectedMedia1252 {
    private static final String POST_ROW = "com.x.ui.common.sheets.a";
    private static final String GALLERY_ROW = "com.x.ui.immersive.chrome.o1";
    private static final String GALLERY_STATE = "com.x.media.s3";
    private static final String GALLERY_SAVE = "com.x.media.a4";
    private static final String FUNCTION0 = "kotlin.jvm.functions.Function0";
    private static final String FUNCTION1 = "kotlin.jvm.functions.Function1";
    private static final String ACTION = "com.x.urt.items.post.media.";
    private static final String IMAGE = "com.x.models.u4";
    private static final String VIDEO = "com.x.models.x4";
    private static final String GIF = "com.x.models.r4";
    private static final String VARIANT = "com.x.models.media.d3";

    private NativeSelectedMedia1252() {}

    /** Return rows and handler together, or null to keep both native arguments. */
    public static Object[] preparePost(Context context, Object rows, Object nativeClick) {
        if (!(rows instanceof List) || nativeClick == null || context == null) return null;
        try {
            ClassLoader loader = nativeClick.getClass().getClassLoader();
            Class<?> rowType = load(POST_ROW, loader);
            Field id = rowType.getField("a");
            Object selected = null;
            for (Object row : (List<?>) rows) {
                if (!rowType.isInstance(row)) return null;
                Object nativeKey = id.get(row);
                Object media = postSelectedMedia(nativeKey);
                if (media != null) {
                    // Every native CopyLink/CopyPhoto/Download row references the clicked
                    // model. Multiple different models mean this isn't the verified layout.
                    if (selected != null && selected != media) return null;
                    selected = media;
                }
            }
            SelectedMediaAction key = resolve(selected);
            if (key == null) return null;
            Class<?> iconType = load("com.x.icons.b", loader);
            Object icon = load("com.x.icons.a", loader).getField("K5").get(null);
            Constructor<?> constructor = rowType.getConstructor(Object.class, iconType, String.class, int.class);
            @SuppressWarnings("unchecked")
            List<Object> originalRows = (List<Object>) rows;
            List<?> edited = SelectedMediaSheet.rows(originalRows, key,
                new SelectedMediaSheet.NativeRows<Object>() {
                    public Object key(Object row) {
                        try { return id.get(row); } catch (IllegalAccessException e) { throw new IllegalStateException(e); }
                    }
                    public Object newCopyRow(SelectedMediaAction rowKey) {
                        try {
                            return constructor.newInstance(rowKey, icon, SelectedMediaClipboard.label(), 0);
                        } catch (ReflectiveOperationException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                });
            if (edited == rows || edited.isEmpty() || id.get(edited.get(edited.size() - 1)) != key) return null;
            Method freeze = load("kotlinx.collections.immutable.a", loader).getMethod("S", Iterable.class);
            Object frozen = freeze.invoke(null, edited);
            if (!freeze.getReturnType().isInstance(frozen)) return null;
            Object unit = load("kotlin.Unit", loader).getField("a").get(null);
            if (unit == null) return null;
            Class<?> function1 = load(FUNCTION1, loader);
            PostClick handler = new PostClick(nativeClick, id, rowType, unit, applicationContext(context), key);
            Object wrapped = Proxy.newProxyInstance(loader, new Class<?>[]{function1}, handler);
            return new Object[]{frozen, wrapped};
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unknownBuild) {
            return null;
        }
    }

    /** Called only from the gallery renderer's Save-callback argument, before its sheet opens. */
    public static Object bindGallerySave(Object state, Object nativeSave) {
        if (!hasType(state, GALLERY_STATE) || !hasType(nativeSave, GALLERY_SAVE)) return nativeSave;
        try {
            // Fail before reading the selection if this gallery is not backed by an X post.
            if (!hasType(publicField(state, "f"), "com.x.models.r1")) return nativeSave;
            if (nativeSave.getClass().getField("a").getByte(nativeSave) != 0) return nativeSave;
            Object selected = publicField(nativeSave, "c");
            Object collection = publicField(state, "b");
            if (!(collection instanceof List) || !containsIdentity((List<?>) collection, selected)) return nativeSave;
            SelectedMediaAction key = resolve(selected);
            if (key == null) return nativeSave;
            ClassLoader loader = nativeSave.getClass().getClassLoader();
            return Proxy.newProxyInstance(loader, new Class<?>[]{load(FUNCTION0, loader)}, new GallerySave(nativeSave, key));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unknownBuild) {
            return nativeSave;
        }
    }

    /** Called at the native gallery Save row, never for Speed/Quality/LoadIn4k or a missing Save. */
    public static void appendGallery(Context context, List<Object> rows, Object nativeSaveRow) {
        if (context == null || rows == null || !hasType(nativeSaveRow, GALLERY_ROW)) return;
        try {
            Class<?> rowType = nativeSaveRow.getClass();
            Field callbackField = rowType.getField("b");
            Object save = callbackField.get(nativeSaveRow);
            InvocationHandler handler = handlerOf(save);
            if (!(handler instanceof GallerySave)) return;
            for (Object row : rows) {
                if (rowType.isInstance(row) && handlerOf(callbackField.get(row)) instanceof GalleryCopy) return;
            }
            SelectedMediaAction key = ((GallerySave) handler).key;
            ClassLoader loader = rowType.getClassLoader();
            Class<?> function0 = load(FUNCTION0, loader);
            Class<?> iconType = load("com.x.icons.b", loader);
            Object icon = load("com.x.icons.a", loader).getField("K5").get(null);
            Object unit = load("kotlin.Unit", loader).getField("a").get(null);
            if (unit == null) return;
            Object click = Proxy.newProxyInstance(loader, new Class<?>[]{function0},
                new GalleryCopy(applicationContext(context), key, unit));
            rows.add(rowType.getConstructor(iconType, String.class, function0)
                .newInstance(icon, SelectedMediaClipboard.label(), click));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unknownBuild) {
            // Preserve the native row list. The original Save is still added and dispatched.
        }
    }

    private static Object postSelectedMedia(Object key) throws ReflectiveOperationException {
        if (hasType(key, ACTION + "e") || hasType(key, ACTION + "g")) return publicField(key, "a");
        if (hasType(key, ACTION + "d")) return publicField(key, "b");
        return null;
    }

    private static SelectedMediaAction resolve(Object selected) throws ReflectiveOperationException {
        if (hasType(selected, IMAGE)) return SelectedMediaAction.image(cdnUrl(publicField(selected, "c")));
        Object variants;
        if (hasType(selected, VIDEO)) variants = publicField(selected, "e");
        else if (hasType(selected, GIF)) variants = publicField(selected, "d");
        else return null;
        if (!(variants instanceof Iterable)) return null;
        SelectedMediaAction.Variants result = new SelectedMediaAction.Variants();
        for (Object variant : (Iterable<?>) variants) {
            if (!hasType(variant, VARIANT)) continue;
            Object mime = publicField(variant, "c");
            Object rate = publicField(variant, "b");
            if (mime instanceof String) result.offer(cdnUrl(publicField(variant, "a")),
                (String) mime, rate instanceof Integer ? (Integer) rate : -1L);
        }
        return result.freeze();
    }

    private static String cdnUrl(Object value) {
        if (!(value instanceof String)) return null;
        String url = (String) value;
        try {
            String query = new URI(url).getRawQuery();
            if (query == null) return url;
            // Keep known public rendition parameters exactly; never copy unknown
            // tokens, signatures or embedded credentials from a different endpoint.
            for (String pair : query.split("&", -1)) {
                int index = pair.indexOf('=');
                if (index < 1 || !pair.substring(index + 1).matches("[A-Za-z0-9_-]{1,32}")) return null;
                String name = pair.substring(0, index);
                if (!"format".equals(name) && !"name".equals(name)
                    && !"tag".equals(name) && !"container".equals(name)) return null;
            }
            return url;
        } catch (java.net.URISyntaxException invalid) {
            return null;
        }
    }

    private static Class<?> load(String name, ClassLoader loader) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }
    private static boolean hasType(Object value, String name) {
        return value != null && value.getClass().getName().equals(name);
    }
    private static Object publicField(Object value, String name) throws ReflectiveOperationException {
        return value.getClass().getField(name).get(value);
    }
    private static boolean containsIdentity(List<?> list, Object selected) {
        if (selected == null) return false;
        for (Object item : list) if (item == selected) return true;
        return false;
    }
    private static Context applicationContext(Context context) {
        Context app = context.getApplicationContext();
        return app == null ? context : app;
    }
    private static InvocationHandler handlerOf(Object proxy) {
        return proxy != null && Proxy.isProxyClass(proxy.getClass()) ? Proxy.getInvocationHandler(proxy) : null;
    }
    private static boolean isInvoke(Method method, int arity) {
        return "invoke".equals(method.getName()) && method.getParameterCount() == arity;
    }
    private static Object forward(Object nativeAction, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(nativeAction, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }
    private static Object objectMethod(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "equals": return proxy == args[0];
            case "hashCode": return System.identityHashCode(proxy);
            case "toString": return "SelectedMediaActionCallback";
            default: throw new IllegalStateException("Unexpected action method");
        }
    }

    private static final class PostClick implements InvocationHandler {
        private final Object nativeClick;
        private final Field id;
        private final Class<?> rowType;
        private final Object unit;
        private final Context context;
        private final SelectedMediaAction key;
        PostClick(Object nativeClick, Field id, Class<?> rowType, Object unit,
                  Context context, SelectedMediaAction key) {
            this.nativeClick = nativeClick;
            this.id = id;
            this.rowType = rowType;
            this.unit = unit;
            this.context = context;
            this.key = key;
        }
        public Object invoke(Object self, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) return objectMethod(self, method, args);
            if (isInvoke(method, 1) && rowType.isInstance(args[0])
                    && SelectedMediaClipboard.onSelect(context, id.get(args[0]), key)) return unit;
            return forward(nativeClick, method, args);
        }
    }
    private static final class GallerySave implements InvocationHandler {
        private final Object originalSave;
        private final SelectedMediaAction key;
        GallerySave(Object originalSave, SelectedMediaAction key) {
            this.originalSave = originalSave;
            this.key = key;
        }
        public Object invoke(Object self, Method method, Object[] args) throws Throwable {
            if (method.getDeclaringClass() == Object.class) return objectMethod(self, method, args);
            return forward(originalSave, method, args);
        }
    }
    private static final class GalleryCopy implements InvocationHandler {
        private final Context context;
        private final SelectedMediaAction key;
        private final Object unit;
        GalleryCopy(Context context, SelectedMediaAction key, Object unit) {
            this.context = context;
            this.key = key;
            this.unit = unit;
        }
        public Object invoke(Object self, Method method, Object[] args) {
            if (method.getDeclaringClass() == Object.class) return objectMethod(self, method, args);
            if (isInvoke(method, 0)) {
                SelectedMediaClipboard.onSelect(context, key, key);
                return unit;
            }
            throw new IllegalStateException("Unexpected media action");
        }
    }
}
