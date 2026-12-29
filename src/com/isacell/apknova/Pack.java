package com.isacell.apknova;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** File work, with nothing from Android so it can be tested on a computer. */
final class Pack {
    interface Progress { void add(long bytes) throws IOException; }

    /** A file name that any system accepts: "Mi App: 2" + "1.0" -> "Mi App 2_1.0.apk". */
    static String fileName(String label, String version, String ext) {
        String base = clean(label);
        if (base.isEmpty()) base = "app";
        String v = clean(version);
        if (!v.isEmpty()) base += "_" + v;
        if (base.length() > 80) base = base.substring(0, 80).trim();
        return base + "." + ext;
    }

    private static String clean(String s) {
        return s == null ? "" : s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", " ").replaceAll("\\s+", " ").replaceAll("^[. ]+|[. ]+$", "");
    }

    static long copy(InputStream in, OutputStream out, Progress p) throws IOException {
        byte[] b = new byte[1 << 16];
        long total = 0;
        for (int n; (n = in.read(b)) > 0; total += n) {
            out.write(b, 0, n);
            if (p != null) p.add(n);
        }
        return total;
    }

    /** base.apk and its splits in one .apks (a plain zip; the APKs are already compressed). */
    static void bundle(List<File> apks, OutputStream out, Progress p) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(out, 1 << 16));
        zip.setLevel(Deflater.NO_COMPRESSION);
        for (File f : apks) {
            zip.putNextEntry(new ZipEntry(f.getName()));
            try (InputStream in = new FileInputStream(f)) { copy(in, zip, p); }
            zip.closeEntry();
        }
        zip.finish();
        zip.flush();
    }

    interface Target { OutputStream open(String name) throws IOException; }

    /** Hands every APK inside a .apks to the installer. Returns how many there were. */
    static int unbundle(InputStream in, Target target, Progress p) throws IOException {
        ZipInputStream zip = new ZipInputStream(new BufferedInputStream(in, 1 << 16));
        Set<String> used = new HashSet<>();
        int count = 0;
        for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
            String name = e.getName().substring(e.getName().lastIndexOf('/') + 1);
            if (e.isDirectory() || !name.toLowerCase(Locale.ROOT).endsWith(".apk")) continue;
            name = name.replaceAll("[^A-Za-z0-9._-]", "_");
            while (!used.add(name)) name = "x" + name;
            try (OutputStream out = target.open(name)) { copy(zip, out, p); }
            count++;
        }
        return count;
    }

    static String size(long b) {
        if (b < 1024) return b + " B";
        double v = b;
        String unit = "B";
        for (String u : new String[]{"KB", "MB", "GB"}) {
            if (v < 1024) break;
            v /= 1024;
            unit = u;
        }
        return String.format(Locale.US, v < 10 ? "%.1f %s" : "%.0f %s", v, unit);
    }

    /** Lower case and without accents, so "camara" finds "Cámara". */
    static String fold(String s) {
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
    }
}
