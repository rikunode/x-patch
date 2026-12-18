"""Run Java-only native menu fixtures against the production binding. No APK or network."""
import os
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[2]
BUILD = ROOT / 'build/tmp/x1252-native-fixture'
BUILD.mkdir(parents=True, exist_ok=True)
SOURCE = ROOT / 'extensions/x1252-ui/src/main/java/app/xfeedcleanup/extension/x1252'
FIXTURES = {
    'android.content.Context': """public class Context {
        public final ClipboardManager clipboard = new ClipboardManager();
        public Context getApplicationContext() { return this; }
        public <T> T getSystemService(Class<T> type) { return type.cast(clipboard); }
    }""",
    'android.content.ClipData': """public final class ClipData {
        public String text; private final Description d = new Description();
        public static ClipData newPlainText(String label, String value) { ClipData c = new ClipData(); c.text = value; return c; }
        public Description getDescription() { return d; }
        public static class Description { public void setExtras(android.os.PersistableBundle p) {} }
    }""",
    'android.content.ClipboardManager': """public final class ClipboardManager {
        public ClipData last;
        public void setPrimaryClip(ClipData d) { last = d; }
    }""",
    'android.os.PersistableBundle': "public final class PersistableBundle { public void putBoolean(String a, boolean b) {} }",
    'android.widget.Toast': """public final class Toast {
        public static final int LENGTH_SHORT = 0;
        public static Toast makeText(android.content.Context c, String s, int i) { return new Toast(); }
        public void show() {}
    }""",
    'kotlin.jvm.functions.Function0': 'public interface Function0 { Object invoke(); }',
    'kotlin.jvm.functions.Function1': 'public interface Function1 { Object invoke(Object value); }',
    'kotlin.Unit': 'public final class Unit { public static final Unit a = new Unit(); }',
    'kotlinx.collections.immutable.d': 'public class d extends java.util.ArrayList<Object> {}',
    'kotlinx.collections.immutable.a': """public final class a {
        public static d S(Iterable<?> values) { d n = new d(); for (Object v : values) n.add(v); return n; }
    }""",
    'com.x.icons.a': 'public final class a { public static final b K5 = new b(); }',
    'com.x.icons.b': 'public final class b {}',
    'com.x.ui.common.sheets.a': """public final class a {
        public final Object a; public final String label;
        public a(Object key, com.x.icons.b icon, String label, int n) { this.a = key; this.label = label; }
    }""",
    'com.x.ui.immersive.chrome.o1': """public final class o1 {
        public final kotlin.jvm.functions.Function0 b; public final String label;
        public o1(com.x.icons.b icon, String l, kotlin.jvm.functions.Function0 f) { this.b = f; this.label = l; }
    }""",
    'com.x.models.r1': 'public class r1 {}',
    'com.x.models.b5': 'public class b5 {}',
    'com.x.models.u4': 'public final class u4 extends b5 { public final String c; public u4(String x) { c = x; } }',
    'com.x.models.x4': 'public final class x4 extends b5 { public final Iterable<?> e; public x4(Iterable<?> x) { e = x; } }',
    'com.x.models.r4': 'public final class r4 extends b5 { public final Iterable<?> d; public r4(Iterable<?> x) { d = x; } }',
    'com.x.models.media.d3': """public final class d3 {
        public final String a, c; public final Integer b;
        public d3(String url, Integer rate, String mime) { a=url; b=rate; c=mime; }
    }""",
    'com.x.urt.items.post.media.d': """public final class d {
        public final String a; public final com.x.models.b5 b;
        public d(com.x.models.b5 media, String expandedUrl) { a=expandedUrl; b=media; }
    }""",
    'com.x.urt.items.post.media.e': """public final class e {
        public final com.x.models.u4 a; public e(com.x.models.u4 x) { a = x; }
    }""",
    'com.x.urt.items.post.media.g': """public final class g {
        public final com.x.models.b5 a; public g(com.x.models.b5 x) { a = x; }
    }""",
    'com.x.media.a4': """public final class a4 implements kotlin.jvm.functions.Function0 {
        public final byte a; public final com.x.models.b5 c; public int saves;
        public a4(com.x.models.b5 selected, int mode) { c=selected; a=(byte)mode; }
        public Object invoke() { saves++; return kotlin.Unit.a; }
    }""",
    'com.x.media.s3': """public final class s3 {
        public final java.util.List<?> b; public final com.x.models.r1 f;
        public s3(java.util.List<?> items, com.x.models.r1 post) { b=items; f=post; }
    }""",
    'app.xfeedcleanup.extension.x1252.NativeBindingContractTest': """public final class NativeBindingContractTest {
        static void check(boolean b, String label) { if (!b) throw new AssertionError(label); }
        static final String FIRST = "https://pbs.twimg.com/media/FIRST?name=large";
        static final String SECOND = "https://pbs.twimg.com/media/SECOND?name=small&format=webp";
        static final String LOW = "https://video.twimg.com/ext_tw_video/sample/small.mp4?tag=1";
        static final String HIGH = "https://video.twimg.com/ext_tw_video/sample/large.mp4?tag=2";
        static final String GIF = "https://video.twimg.com/tweet_video/sample.mp4";
        static final android.content.Context context = new android.content.Context();
        static final com.x.models.u4 first = new com.x.models.u4(FIRST), second = new com.x.models.u4(SECOND);
        static int forwarded = 0;
        static final kotlin.jvm.functions.Function1 nativeSelect = x -> { forwarded++; return kotlin.Unit.a; };
        static final com.x.ui.common.sheets.a other = row("native");
        static com.x.ui.common.sheets.a row(Object id) {
            return new com.x.ui.common.sheets.a(id, com.x.icons.a.K5, "native", 0);
        }
        static Object click(Object[] nativeArgs, int index) {
            return ((kotlin.jvm.functions.Function1)nativeArgs[1]).invoke(((java.util.List<?>)nativeArgs[0]).get(index));
        }
        public static void main(String[] args) {
            Object[] firstMenu = NativeSelectedMedia1252.preparePost(context,
                java.util.Arrays.asList(other, row(new com.x.urt.items.post.media.e(first))), nativeSelect);
            Object[] secondMenu = NativeSelectedMedia1252.preparePost(context,
                java.util.Arrays.asList(other, row(new com.x.urt.items.post.media.e(second)),
                    row(new com.x.urt.items.post.media.g(second))), nativeSelect);
            check(firstMenu != null && secondMenu != null, "valid menus");
            click(secondMenu,0);
            check(forwarded == 1 && context.clipboard.last == null, "native action preserved");
            check(click(secondMenu,3) == kotlin.Unit.a && SECOND.equals(context.clipboard.last.text), "second photo");
            ((kotlin.jvm.functions.Function1)secondMenu[1]).invoke(((java.util.List<?>)firstMenu[0]).get(2));
            check(forwarded == 1 && SECOND.equals(context.clipboard.last.text), "stale row safe");
            check(NativeSelectedMedia1252.preparePost(context, java.util.Arrays.asList(
                row(new com.x.urt.items.post.media.e(first)),row(new com.x.urt.items.post.media.e(second))), nativeSelect) == null,
                "ambiguous selection skipped");

            com.x.models.x4 video = new com.x.models.x4(java.util.Arrays.asList(
                new com.x.models.media.d3(LOW,10,"video/mp4"), new com.x.models.media.d3(HIGH,20,"video/mp4"),
                new com.x.models.media.d3("https://video.twimg.com/foo.mp4?token=synthetic",200,"video/mp4")));
            Object[] videoMenu = NativeSelectedMedia1252.preparePost(context, java.util.Collections.singletonList(
                row(new com.x.urt.items.post.media.d(video,"https://x.com/fictional/status/100/video/1"))), nativeSelect);
            check(videoMenu != null && click(videoMenu,1) == kotlin.Unit.a && HIGH.equals(context.clipboard.last.text),
                "one offered variant, never post URL or credential-like query");
            com.x.models.r4 gif = new com.x.models.r4(java.util.Collections.singletonList(new com.x.models.media.d3(GIF,null,"video/mp4")));

            com.x.media.a4 save = new com.x.media.a4(gif,0);
            Object wrapped = NativeSelectedMedia1252.bindGallerySave(
                new com.x.media.s3(java.util.Arrays.asList(first,gif),new com.x.models.r1()), save);
            check(wrapped != save, "gallery save scoped to observed post plus exact selected item");
            com.x.ui.immersive.chrome.o1 nativeSave = new com.x.ui.immersive.chrome.o1(
                com.x.icons.a.K5,"Save",(kotlin.jvm.functions.Function0)wrapped);
            java.util.ArrayList<Object> gallery = new java.util.ArrayList<>();
            NativeSelectedMedia1252.appendGallery(context,gallery,nativeSave);
            NativeSelectedMedia1252.appendGallery(context,gallery,nativeSave);
            check(gallery.size() == 1, "only one new native row");
            check(((com.x.ui.immersive.chrome.o1)gallery.get(0)).b.invoke() == kotlin.Unit.a
                && GIF.equals(context.clipboard.last.text) && save.saves == 0, "gallery GIF bypasses no save restrictions");
            nativeSave.b.invoke();
            check(save.saves == 1 && GIF.equals(context.clipboard.last.text), "native save unchanged");
            check(NativeSelectedMedia1252.bindGallerySave(new com.x.media.s3(
                java.util.Arrays.asList(first,gif), null),save) == save, "no post source returns unchanged");
            check(NativeSelectedMedia1252.bindGallerySave(new com.x.media.s3(
                java.util.Collections.singletonList(first),new com.x.models.r1()),save) == save, "no fallback attachment");
            System.out.println("PASS post and gallery native binding fixtures: one selection, no stale copy, original callbacks intact");
        }
    }""",
}


def main():
    java_home = os.environ.get('JAVA_HOME', '')
    if not java_home and os.name == 'nt':
        candidate = Path('C:/Program Files/Android/Android Studio/jbr')
        if (candidate / 'bin' / 'javac.exe').is_file():
            java_home = str(candidate)
    exe = '.exe' if os.name == 'nt' else ''
    javac = str(Path(java_home) / 'bin' / ('javac'+exe)) if java_home else 'javac'
    java = str(Path(java_home) / 'bin' / ('java'+exe)) if java_home else 'java'
    sources = []
    for class_name, text in FIXTURES.items():
        package, cls = class_name.rsplit('.', 1)
        path = BUILD / 'sources' / Path(*package.split('.')) / (cls + '.java')
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text('package '+package+';\n'+text, encoding='utf-8')
        sources.append(path)
    production = [SOURCE / n for n in ('SelectedMediaAction.java','SelectedMediaClipboard.java',
                                       'SelectedMediaSheet.java','NativeSelectedMedia1252.java')]
    output = BUILD / 'classes'
    output.mkdir(exist_ok=True)
    subprocess.run([javac,'-encoding','UTF-8','-proc:none','-d',str(output),
                    *map(str,production+sources)],check=True)
    subprocess.run([java,'-cp',str(output),
                    'app.xfeedcleanup.extension.x1252.NativeBindingContractTest'],check=True)


if __name__ == '__main__':
    main()
