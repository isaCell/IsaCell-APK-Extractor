package com.isacell.apknova;

import java.io.*;
import java.nio.file.*;
import java.util.*;

public class T {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); System.out.println("ok " + what); }

    public static void main(String[] args) throws Exception {
        check(Pack.fileName("Mi App: 2/3", "1.0", "apk").equals("Mi App 2 3_1.0.apk"), "nombre limpio");
        check(Pack.fileName("..", null, "apks").equals("app.apks"), "nombre vacio");
        check(Pack.size(500).equals("500 B") && Pack.size(1536).equals("1.5 KB") && Pack.size(200L << 20).equals("200 MB"), "tamanos");
        check(Pack.fold("Cámara").contains("camara"), "busqueda sin acentos");
        Path dir = Files.createTempDirectory("nova");
        byte[] a = new byte[300_000], b = new byte[1234];
        new Random(1).nextBytes(a);
        new Random(2).nextBytes(b);
        Files.write(dir.resolve("base.apk"), a);
        Files.write(dir.resolve("split_config.es.apk"), b);
        ByteArrayOutputStream apks = new ByteArrayOutputStream();
        long[] seen = {0};
        Pack.bundle(Arrays.asList(dir.resolve("base.apk").toFile(), dir.resolve("split_config.es.apk").toFile()), apks, n -> seen[0] += n);
        check(seen[0] == a.length + b.length, "progreso");
        Files.write(dir.resolve("app.apks"), apks.toByteArray());
        Map<String, ByteArrayOutputStream> got = new LinkedHashMap<>();
        int n = Pack.unbundle(new ByteArrayInputStream(apks.toByteArray()), name -> got.computeIfAbsent(name, k -> new ByteArrayOutputStream()), null);
        check(n == 2 && Arrays.equals(got.get("base.apk").toByteArray(), a) && Arrays.equals(got.get("split_config.es.apk").toByteArray(), b), "ida y vuelta .apks");
        System.out.println(dir);
    }
}
