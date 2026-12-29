package com.isacell.apknova;

import android.app.Activity;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.*;

import java.io.*;
import java.security.MessageDigest;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Main extends Activity {
    private static final int BG = 0xFF05070D, CARD = 0xFF0D1220, LINE = 0xFF1C2540, TEXT = 0xFFEAF2FF, SOFT = 0xFF7F8BAA,
            CYAN = 0xFF22E6FF, VIOLET = 0xFF8B5CF6;
    private static final int PICK = 1, TREE = 2;
    private static final String FOLDER = "Download/IsaCell APK Extractor", APK = "application/vnd.android.package-archive";
    private static final String[] TABS = {"Mías", "Sistema", "Todas"}, ORDERS = {"A–Z", "Tamaño", "Recientes"};

    private static final class App {
        String pkg, label, version, key;
        long size, updated;
        boolean system;
        ApplicationInfo info;
    }

    private final ExecutorService work = Executors.newSingleThreadExecutor(), pictures = Executors.newFixedThreadPool(3);
    private final LruCache<String, Drawable> icons = new LruCache<>(300);
    private final List<App> all = new ArrayList<>(), shown = new ArrayList<>();
    private final LinkedHashSet<String> picked = new LinkedHashSet<>();
    private final Button[] tabs = new Button[3];
    private int tab, order;
    private String query = "";
    private volatile boolean busy, stop;

    private TextView stats, status, empty;
    private ProgressBar bar;
    private LinearLayout actions, working;
    private Button sort, extractMany;
    private final BaseAdapter adapter = new Rows();

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = column();
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);
        root.setPadding(dp(16), dp(10), dp(16), 0);

        LinearLayout head = row();
        LinearLayout names = column();
        TextView title = text("ISACELL APK", 26, TEXT);
        title.setTypeface(Typeface.create("sans-serif-light", Typeface.BOLD));
        title.setLetterSpacing(0.18f);
        title.getPaint().setShader(new LinearGradient(0, 0, dp(190), 0, CYAN, VIOLET, Shader.TileMode.CLAMP));
        names.addView(title);
        stats = text("Leyendo aplicaciones…", 12, SOFT);
        names.addView(stats);
        head.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(chip("Instalar", v -> choose()), margins(-2, -2, 0, 0, 8, 0));
        head.addView(chip("⚙", v -> settings()));
        root.addView(head);

        EditText search = new EditText(this);
        search.setHint("⌕  Buscar app o paquete");
        search.setHintTextColor(SOFT);
        search.setTextColor(TEXT);
        search.setTextSize(15);
        search.setSingleLine();
        search.setPadding(dp(18), dp(13), dp(18), dp(13));
        search.setBackground(box(CARD, LINE, 26));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { query = Pack.fold(s.toString().trim()); filter(); }
            @Override public void afterTextChanged(Editable e) { }
        });
        root.addView(search, margins(-1, -2, 0, 14, 0, 8));

        LinearLayout chips = row();
        for (int i = 0; i < 3; i++) {
            int n = i;
            tabs[i] = chip(TABS[i], v -> { tab = n; filter(); });
            chips.addView(tabs[i], margins(-2, -2, 0, 0, 8, 0));
        }
        chips.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        sort = chip("", v -> { order = (order + 1) % ORDERS.length; filter(); });
        chips.addView(sort);
        root.addView(chips);

        FrameLayout middle = new FrameLayout(this);
        ListView list = new ListView(this);
        list.setAdapter(adapter);
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(dp(8));
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setClipToPadding(false);
        list.setPadding(0, 0, 0, dp(20));
        list.setVerticalFadingEdgeEnabled(true);      // rows fade out under the filters instead of being cut
        list.setFadingEdgeLength(dp(20));
        list.setOnItemClickListener((p, v, i, id) -> { if (picked.isEmpty()) details(shown.get(i)); else toggle(shown.get(i)); });
        list.setOnItemLongClickListener((p, v, i, id) -> { toggle(shown.get(i)); return true; });
        FrameLayout.LayoutParams under = new FrameLayout.LayoutParams(-1, -1);
        under.topMargin = dp(10);
        middle.addView(list, under);
        empty = text("", 14, SOFT);
        empty.setGravity(Gravity.CENTER);
        middle.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        root.addView(middle, new LinearLayout.LayoutParams(-1, 0, 1));

        working = column();
        working.setVisibility(View.GONE);
        LinearLayout line = row();
        status = text("", 13, TEXT);
        status.setSingleLine();
        status.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        line.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        line.addView(chip("Cancelar", v -> stop = true));
        working.addView(line);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setProgressTintList(ColorStateList.valueOf(CYAN));
        working.addView(bar, new LinearLayout.LayoutParams(-1, dp(12)));
        root.addView(working, margins(-1, -2, 0, 6, 0, 8));

        actions = row();
        actions.setVisibility(View.GONE);
        actions.addView(chip("✕", v -> { picked.clear(); selection(); }), margins(-2, -2, 0, 0, 10, 0));
        extractMany = glow("", v -> extract(chosen(), false, false));
        actions.addView(extractMany, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(actions, margins(-1, -2, 0, 6, 0, 10));

        setContentView(root);
        filter();
        if (state == null && (getIntent().getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0) received(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        received(intent);
    }

    @Override protected void onResume() {
        super.onResume();
        load();                                   // apps may have been installed or removed meanwhile
    }

    @Override protected void onDestroy() {
        stop = true;
        work.shutdown();
        pictures.shutdownNow();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (!picked.isEmpty()) { picked.clear(); selection(); }
        else super.onBackPressed();
    }

    // ------------------------------------------------------------ the list

    private void load() {
        if (busy) return;
        work.execute(() -> {
            PackageManager pm = getPackageManager();
            List<App> found = new ArrayList<>();
            for (PackageInfo p : pm.getInstalledPackages(0)) {
                ApplicationInfo i = p.applicationInfo;
                if (i == null || i.sourceDir == null) continue;
                App a = new App();
                a.info = i;
                a.pkg = p.packageName;
                a.label = String.valueOf(i.loadLabel(pm));
                a.version = p.versionName == null ? String.valueOf(p.versionCode) : p.versionName;
                a.key = Pack.fold(a.label + " " + a.pkg);
                for (File f : files(i)) a.size += f.length();
                a.updated = p.lastUpdateTime;
                // "mine": what the person installed, plus preinstalled apps that were updated and can be opened
                a.system = (i.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        && ((i.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0 || pm.getLaunchIntentForPackage(a.pkg) == null);
                found.add(a);
            }
            runOnUiThread(() -> {
                all.clear();
                all.addAll(found);
                Set<String> there = new HashSet<>();
                for (App a : all) there.add(a.pkg);
                picked.retainAll(there);
                filter();
                selection();
            });
        });
    }

    private static List<File> files(ApplicationInfo i) {
        List<File> f = new ArrayList<>();
        f.add(new File(i.sourceDir));
        if (i.splitSourceDirs != null) for (String s : i.splitSourceDirs) f.add(new File(s));
        return f;
    }

    private static boolean split(App a) { return a.info.splitSourceDirs != null && a.info.splitSourceDirs.length > 0; }

    private void filter() {
        for (int i = 0; i < 3; i++) light(tabs[i], i == tab);
        sort.setText("↕ " + ORDERS[order]);
        shown.clear();
        long total = 0;
        for (App a : all) {
            if ((tab == 0 && a.system) || (tab == 1 && !a.system) || !a.key.contains(query)) continue;
            shown.add(a);
            total += a.size;
        }
        Comparator<App> by = (a, b) -> a.label.compareToIgnoreCase(b.label);
        if (order == 1) by = (a, b) -> Long.compare(b.size, a.size);
        if (order == 2) by = (a, b) -> Long.compare(b.updated, a.updated);
        shown.sort(by);
        if (!all.isEmpty()) stats.setText(shown.size() + " apps · " + Pack.size(total));
        empty.setText(all.isEmpty() ? "◌" : shown.isEmpty() ? "Nada con ese nombre" : "");
        adapter.notifyDataSetChanged();
    }

    private void toggle(App a) {
        if (!picked.remove(a.pkg)) picked.add(a.pkg);
        selection();
    }

    private void selection() {
        actions.setVisibility(picked.isEmpty() || busy ? View.GONE : View.VISIBLE);
        extractMany.setText("Extraer " + picked.size() + (picked.size() == 1 ? " app" : " apps"));
        adapter.notifyDataSetChanged();
    }

    private List<App> chosen() {
        List<App> list = new ArrayList<>();
        for (App a : all) if (picked.contains(a.pkg)) list.add(a);
        return list;
    }

    private void icon(App a, ImageView into) {
        into.setTag(a.pkg);
        Drawable d = icons.get(a.pkg);
        into.setImageDrawable(d);
        if (d != null) return;
        pictures.execute(() -> {
            Drawable got = a.info.loadIcon(getPackageManager());
            icons.put(a.pkg, got);
            runOnUiThread(() -> { if (a.pkg.equals(into.getTag())) into.setImageDrawable(got); });
        });
    }

    private final class Rows extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View old, ViewGroup parent) {
            LinearLayout r = (LinearLayout) old;
            if (r == null) {
                r = row();
                r.setPadding(dp(14), dp(12), dp(14), dp(12));
                ImageView image = new ImageView(Main.this);
                r.addView(image, margins(dp(46), dp(46), 0, 0, 14, 0));
                LinearLayout mid = column();
                for (int n = 0; n < 2; n++) {
                    TextView t = text("", n == 0 ? 16 : 11, n == 0 ? TEXT : SOFT);
                    t.setSingleLine();
                    t.setEllipsize(TextUtils.TruncateAt.END);
                    if (n == 1) t.setTypeface(Typeface.MONOSPACE);
                    mid.addView(t);
                }
                r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
                TextView size = text("", 12, CYAN);
                size.setGravity(Gravity.END);
                r.addView(size, margins(-2, -2, 8, 0, 0, 0));
            }
            App a = shown.get(i);
            boolean on = picked.contains(a.pkg);
            r.setBackground(box(on ? 0xFF10203A : CARD, on ? CYAN : LINE, 18));
            icon(a, (ImageView) r.getChildAt(0));
            LinearLayout mid = (LinearLayout) r.getChildAt(1);
            ((TextView) mid.getChildAt(0)).setText(a.label);
            ((TextView) mid.getChildAt(1)).setText(a.pkg);
            ((TextView) r.getChildAt(2)).setText(Pack.size(a.size) + (split(a) ? "\nSPLIT" : ""));
            return r;
        }
    }

    // ------------------------------------------------------------ one app

    private void details(App a) {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = column();
        sheet.setPadding(dp(20), dp(20), dp(20), dp(24));
        sheet.setBackground(box(0xFF0A0F1C, VIOLET, 24));

        LinearLayout head = row();
        ImageView image = new ImageView(this);
        icon(a, image);
        head.addView(image, margins(dp(56), dp(56), 0, 0, 14, 0));
        LinearLayout names = column();
        names.addView(text(a.label, 20, TEXT));
        TextView pkg = text(a.pkg, 12, SOFT);
        pkg.setTypeface(Typeface.MONOSPACE);
        pkg.setTextIsSelectable(true);
        names.addView(pkg);
        head.addView(names);
        sheet.addView(head);

        DateFormat day = DateFormat.getDateInstance(DateFormat.MEDIUM);
        TextView info = text("Versión " + a.version + "\nTamaño " + Pack.size(a.size)
                + (split(a) ? " en " + files(a.info).size() + " archivos (split)" : "")
                + "\nAndroid objetivo: API " + a.info.targetSdkVersion + "\nActualizada: " + day.format(new Date(a.updated))
                + "\nFirma SHA-256: " + certificate(a.pkg), 13, SOFT);
        info.setLineSpacing(0, 1.25f);
        info.setTextIsSelectable(true);
        sheet.addView(info, margins(-1, -2, 0, 14, 0, 14));

        List<App> one = Collections.singletonList(a);
        sheet.addView(glow(split(a) ? "Extraer .apks" : "Extraer APK", v -> { d.dismiss(); extract(one, false, false); }), margins(-1, -2, 0, 0, 0, 8));
        sheet.addView(chip("Extraer y compartir", v -> { d.dismiss(); extract(one, true, false); }), margins(-1, -2, 0, 0, 0, 8));
        if (split(a)) sheet.addView(chip("Solo base.apk (puede no instalar)", v -> { d.dismiss(); extract(one, false, true); }), margins(-1, -2, 0, 0, 0, 8));
        sheet.addView(chip("Guardar icono PNG", v -> { d.dismiss(); saveIcon(a); }), margins(-1, -2, 0, 0, 0, 8));
        sheet.addView(chip("Ajustes de la app", v -> {
            d.dismiss();
            startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.parse("package:" + a.pkg)));
        }));

        sheet(d, sheet);
    }

    /** Shows a panel at the bottom of the screen. */
    private void sheet(Dialog d, View content) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        d.setContentView(scroll);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setGravity(Gravity.BOTTOM);
        w.setDimAmount(0.7f);
        d.show();
        w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    private String certificate(String pkg) {
        try {
            Signature[] s = getPackageManager().getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures;
            StringBuilder out = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(s[0].toByteArray())) out.append(String.format("%02X", b & 255));
            return out.toString();
        } catch (Exception e) {
            return "no disponible";
        }
    }

    // ------------------------------------------------------------ extracting

    private interface Writer { void write(OutputStream out) throws IOException; }

    private Uri tree() {
        String s = getSharedPreferences("cfg", MODE_PRIVATE).getString("tree", null);
        return s == null ? null : Uri.parse(s);
    }

    private String folderName() {
        Uri t = tree();
        if (t == null) return FOLDER;
        String id = DocumentsContract.getTreeDocumentId(t);              // "primary:Copias/APK" or "1A2B-3C4D:APK"
        int colon = id.indexOf(':');
        if (colon < 0) return "la carpeta elegida";
        return (id.startsWith("primary:") ? "Teléfono/" : "Tarjeta o USB/") + id.substring(colon + 1);
    }

    /** A file in the chosen folder; nothing is left behind if it fails. Needs no storage permission. */
    private Uri save(String name, String mime, Writer body) throws IOException {
        Uri chosen = tree(), uri;
        if (chosen == null) {
            ContentValues v = new ContentValues();
            v.put("_display_name", name);
            v.put("mime_type", mime);
            v.put("relative_path", FOLDER);
            v.put("is_pending", 1);
            uri = getContentResolver().insert(Uri.parse("content://media/external/downloads"), v);
        } else {
            try {
                Uri dir = DocumentsContract.buildDocumentUriUsingTree(chosen, DocumentsContract.getTreeDocumentId(chosen));
                uri = DocumentsContract.createDocument(getContentResolver(), dir, mime, name);
            } catch (Exception e) {
                throw new IOException("La carpeta ya no está disponible; elige otra en Ajustes");
            }
        }
        if (uri == null) throw new IOException("Android no dejó crear el archivo");
        boolean done = false;
        try {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) { body.write(out); }
            if (chosen == null) {
                ContentValues ready = new ContentValues();
                ready.put("is_pending", 0);
                getContentResolver().update(uri, ready, null, null);
            }
            done = true;
        } finally {
            if (!done) {
                try {
                    if (chosen == null) getContentResolver().delete(uri, null, null);
                    else DocumentsContract.deleteDocument(getContentResolver(), uri);
                } catch (Exception ignored) { }
            }
        }
        return uri;
    }

    // ------------------------------------------------------------ settings

    private void settings() {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout sheet = column();
        sheet.setPadding(dp(20), dp(20), dp(20), dp(24));
        sheet.setBackground(box(0xFF0A0F1C, VIOLET, 24));
        sheet.addView(text("Ajustes", 20, TEXT));
        sheet.addView(text("Guardar las copias en:\n" + folderName(), 14, SOFT), margins(-1, -2, 0, 12, 0, 14));
        sheet.addView(glow("Elegir otra carpeta", v -> {
            d.dismiss();
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                    .addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), TREE);
        }), margins(-1, -2, 0, 0, 0, 8));
        if (tree() != null) sheet.addView(chip("Volver a " + FOLDER, v -> { d.dismiss(); folder(null); }), margins(-1, -2, 0, 0, 0, 8));
        sheet.addView(text("IsaCell APK Extractor 1.2.0 · sin permiso de internet", 12, SOFT), margins(-1, -2, 0, 10, 0, 0));
        sheet(d, sheet);
    }

    private void folder(Uri chosen) {
        int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        Uri old = tree();
        if (chosen != null) getContentResolver().takePersistableUriPermission(chosen, flags);
        if (old != null && !old.equals(chosen)) {
            try { getContentResolver().releasePersistableUriPermission(old, flags); }
            catch (SecurityException ignored) { }
        }
        getSharedPreferences("cfg", MODE_PRIVATE).edit().putString("tree", chosen == null ? null : chosen.toString()).apply();
        toast("Las copias irán a " + folderName());
    }

    private Pack.Progress progress(long total) {
        long[] done = {0, 0};
        return n -> {
            if (stop) throw new InterruptedIOException("Cancelado");
            done[0] += n;
            int now = (int) (done[0] * 1000 / Math.max(1, total));
            if (now != done[1]) { done[1] = now; runOnUiThread(() -> bar.setProgress(now)); }
        };
    }

    private interface Job { void run() throws Exception; }

    private void start(String first, Job job) {
        if (busy) { toast("Espera a que termine"); return; }
        busy = true;
        stop = false;
        status.setText(first);
        bar.setProgress(0);
        working.setVisibility(View.VISIBLE);
        actions.setVisibility(View.GONE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        work.execute(() -> {
            try { job.run(); }
            catch (InterruptedIOException e) { runOnUiThread(() -> toast("Cancelado")); }
            catch (Exception e) { runOnUiThread(() -> toast("No se pudo: " + e.getMessage())); }
            finally {
                runOnUiThread(() -> {
                    busy = false;
                    working.setVisibility(View.GONE);
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    selection();
                });
            }
        });
    }

    private void extract(List<App> apps, boolean share, boolean onlyBase) {
        start("Preparando…", () -> {
            long total = 0;
            for (App a : apps) total += onlyBase ? new File(a.info.sourceDir).length() : a.size;
            Pack.Progress p = progress(total);
            Uri last = null;
            String type = APK;
            int ok = 0;
            List<String> failed = new ArrayList<>();
            for (App a : apps) {
                if (stop) break;
                boolean many = split(a) && !onlyBase;
                String name = Pack.fileName(a.label + (onlyBase ? " base" : ""), a.version, many ? "apks" : "apk");
                runOnUiThread(() -> status.setText(name));
                try {
                    type = many ? "application/octet-stream" : APK;
                    last = save(name, type, out -> {
                        if (many) Pack.bundle(files(a.info), out, p);
                        else try (InputStream in = new FileInputStream(a.info.sourceDir)) { Pack.copy(in, out, p); }
                    });
                    ok++;
                } catch (InterruptedIOException e) {
                    throw e;
                } catch (IOException e) {
                    failed.add(a.label);
                }
            }
            int saved = ok;
            Uri file = last;
            String mime = type;
            runOnUiThread(() -> {
                picked.clear();
                toast((stop ? "Cancelado. " : "") + saved + (saved == 1 ? " archivo" : " archivos") + " en " + folderName()
                        + (failed.isEmpty() ? "" : "\nFallaron: " + TextUtils.join(", ", failed)));
                if (share && file != null) share(file, mime);
            });
        });
    }

    private void share(Uri file, String mime) {
        Intent send = new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, file)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri("APK", file));
        startActivity(Intent.createChooser(send, "Compartir"));
    }

    private void saveIcon(App a) {
        start("Guardando icono…", () -> {
            Drawable d = a.info.loadIcon(getPackageManager()).mutate();
            Bitmap b = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, 512, 512);
            d.draw(new Canvas(b));
            save(Pack.fileName(a.label + " icono", "", "png"), "image/png", out -> b.compress(Bitmap.CompressFormat.PNG, 100, out));
            runOnUiThread(() -> toast("Icono en " + folderName()));
        });
    }

    // ------------------------------------------------------------ installing a backup

    private boolean allowedToInstall() {
        try {
            // added after the Android version this is built with, so it is asked by name
            if ((Boolean) PackageManager.class.getMethod("canRequestPackageInstalls").invoke(getPackageManager())) return true;
        } catch (ReflectiveOperationException e) {
            return true;
        }
        toast("Permite a IsaCell APK Extractor instalar apps y vuelve a intentarlo");
        startActivity(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES", Uri.parse("package:" + getPackageName())));
        return false;
    }

    private void choose() {
        if (allowedToInstall())
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        if (req == TREE) folder(data.getData());
        else if (req == PICK) offer(data.getData(), false);
    }

    /** A .apks opened from Files, or shared to this app. */
    private void received(Intent i) {
        Uri uri = null;
        if (Intent.ACTION_VIEW.equals(i.getAction())) uri = i.getData();
        else if (Intent.ACTION_SEND.equals(i.getAction())) uri = i.getParcelableExtra(Intent.EXTRA_STREAM);
        if (uri != null && "content".equals(uri.getScheme())) offer(uri, true);
    }

    private void offer(Uri uri, boolean fromOutside) {
        String name = "";
        long length = 0;
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                name = String.valueOf(c.getString(c.getColumnIndex(OpenableColumns.DISPLAY_NAME)));
                length = c.getLong(c.getColumnIndex(OpenableColumns.SIZE));
            }
        } catch (RuntimeException e) {
            toast("No se pudo leer el archivo");
            return;
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".apk") && !lower.endsWith(".apks")) { toast("Elige un archivo .apk o .apks"); return; }
        boolean single = lower.endsWith(".apk");
        long size = length;
        if (!fromOutside) { if (allowedToInstall()) install(uri, single, size); return; }
        new android.app.AlertDialog.Builder(this).setTitle("Instalar").setMessage(name + "\n" + Pack.size(size)
                        + "\n\nInstala solo archivos de origen en el que confíes.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Instalar", (d, w) -> { if (allowedToInstall()) install(uri, single, size); }).show();
    }

    private void install(Uri uri, boolean single, long length) {
        start("Preparando instalación…", () -> {
            PackageInstaller installer = getPackageManager().getPackageInstaller();
            int id = installer.createSession(new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL));
            boolean sent = false;
            try (PackageInstaller.Session session = installer.openSession(id);
                 InputStream in = getContentResolver().openInputStream(uri)) {
                Pack.Progress p = progress(length);
                Pack.Target target = name -> {
                    OutputStream raw = session.openWrite(name, 0, -1);
                    return new FilterOutputStream(raw) {
                        @Override public void write(byte[] b, int o, int n) throws IOException { out.write(b, o, n); }
                        @Override public void close() throws IOException { session.fsync(out); out.close(); }
                    };
                };
                if (single) try (OutputStream out = target.open("base.apk")) { Pack.copy(in, out, p); }
                else if (Pack.unbundle(in, target, p) == 0) throw new IOException("No hay ningún APK dentro");
                // 0x02000000 = FLAG_MUTABLE: Android fills in the result
                PendingIntent report = PendingIntent.getBroadcast(this, id, new Intent(this, Installed.class),
                        PendingIntent.FLAG_UPDATE_CURRENT | 0x02000000);
                session.commit(report.getIntentSender());
                sent = true;
            } finally {
                if (!sent) installer.abandonSession(id);
            }
        });
    }

    // ------------------------------------------------------------ pieces

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout.LayoutParams margins(int w, int h, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return p;
    }

    private TextView text(String s, float size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private GradientDrawable box(int fill, int stroke, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radius));
        g.setStroke(dp(1), stroke);
        return g;
    }

    private Button chip(String s, View.OnClickListener on) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(13);
        b.setStateListAnimator(null);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(dp(40));
        b.setMinimumHeight(0);
        b.setPadding(dp(16), dp(6), dp(16), dp(6));
        light(b, false);
        b.setOnClickListener(on);
        return b;
    }

    private void light(Button b, boolean on) {
        b.setTextColor(on ? CYAN : TEXT);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x3322E6FF), box(on ? 0xFF0C2233 : CARD, on ? CYAN : LINE, 22), null));
    }

    /** The main button: a cyan to violet gradient. */
    private Button glow(String s, View.OnClickListener on) {
        Button b = chip(s, on);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{CYAN, VIOLET});
        g.setCornerRadius(dp(26));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), g, null));
        b.setTextColor(BG);
        b.setTextSize(16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMinHeight(dp(52));
        return b;
    }
}
