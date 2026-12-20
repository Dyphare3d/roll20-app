package com.roll20app.vttvault;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Sauvegardes automatiques anti-perte : instantanés horodatés de toutes les fiches (JSON) dans
 * {@code files/backups/}, les {@value #MAX_SNAPSHOTS} plus récents conservés.
 * <p><b>I/O disque : à appeler hors du thread principal.</b></p>
 */
public final class BackupStore {

    private BackupStore() {}

    public static final int MAX_SNAPSHOTS = 5;
    private static final String DIR = "backups";
    private static final String PREFIX = "sheets_";
    private static final String SUFFIX = ".json";

    /** Un instantané disponible. */
    public static final class Snapshot {
        public final File file;
        public final long timestamp;
        public final String reason;

        Snapshot(File file, long timestamp, String reason) {
            this.file = file;
            this.timestamp = timestamp;
            this.reason = reason;
        }

        public String label() {
            return new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.FRANCE).format(new Date(timestamp))
                    + " — " + reason + " (" + Math.max(1, file.length() / 1024) + " Ko)";
        }
    }

    private static File dir(Context ctx) {
        File d = new File(ctx.getFilesDir(), DIR);
        if (!d.isDirectory()) //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        return d;
    }

    /** Raison encodée dans le nom de fichier (lettres, chiffres, tirets). */
    static String slugReason(String reason) {
        String f = TextNormalizer.fold(reason != null ? reason : "auto").replaceAll("[^a-z0-9]+", "-");
        f = f.replaceAll("^-+|-+$", "");
        if (f.isEmpty()) f = "auto";
        return f.length() > 40 ? f.substring(0, 40) : f;
    }

    /**
     * Écrit un instantané si le JSON est un tableau valide et non vide ; purge les plus anciens.
     * @return le fichier écrit, ou null
     */
    public static File snapshot(Context ctx, String sheetsJson, String reason) {
        if (ctx == null || sheetsJson == null || sheetsJson.trim().isEmpty()) return null;
        if (!isValidSheetsJson(sheetsJson)) return null;
        long now = System.currentTimeMillis();
        File out = new File(dir(ctx), PREFIX + now + "_" + slugReason(reason) + SUFFIX);
        try (Writer w = new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8)) {
            w.write(sheetsJson);
        } catch (IOException e) {
            return null;
        }
        prune(ctx);
        return out;
    }

    /** Copie brute (même invalide) d'une sauvegarde corrompue, pour ne jamais la perdre. */
    public static File keepCorrupted(Context ctx, String raw) {
        if (ctx == null || raw == null || raw.isEmpty()) return null;
        File out = new File(dir(ctx), "corrupted_" + System.currentTimeMillis() + ".txt");
        try (Writer w = new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8)) {
            w.write(raw);
            return out;
        } catch (IOException e) {
            return null;
        }
    }

    public static boolean isValidSheetsJson(String json) {
        try {
            JSONArray arr = new JSONArray(json);
            return arr.length() > 0 && arr.optJSONObject(0) != null;
        } catch (JSONException e) {
            return false;
        }
    }

    /** Instantanés, du plus récent au plus ancien. */
    public static List<Snapshot> list(Context ctx) {
        List<Snapshot> out = new ArrayList<>();
        if (ctx == null) return out;
        File[] files = dir(ctx).listFiles((d, n) -> n.startsWith(PREFIX) && n.endsWith(SUFFIX));
        if (files == null) return out;
        for (File f : files) {
            Snapshot s = parse(f);
            if (s != null) out.add(s);
        }
        out.sort((a, b) -> Long.compare(b.timestamp, a.timestamp));
        return out;
    }

    static Snapshot parse(File f) {
        String n = f.getName();
        String core = n.substring(PREFIX.length(), n.length() - SUFFIX.length());
        int us = core.indexOf('_');
        String tsPart = us > 0 ? core.substring(0, us) : core;
        String reason = us > 0 ? core.substring(us + 1).replace('-', ' ') : "auto";
        try {
            return new Snapshot(f, Long.parseLong(tsPart), reason);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String read(Snapshot s) throws IOException {
        StringBuilder sb = new StringBuilder();
        try (Reader r = new InputStreamReader(new FileInputStream(s.file), StandardCharsets.UTF_8)) {
            char[] buf = new char[8192];
            int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        }
        return sb.toString();
    }

    private static void prune(Context ctx) {
        List<Snapshot> all = list(ctx);
        for (int i = MAX_SNAPSHOTS; i < all.size(); i++) //noinspection ResultOfMethodCallIgnored
            all.get(i).file.delete();
        File[] corrupted = dir(ctx).listFiles((d, n) -> n.startsWith("corrupted_"));
        if (corrupted != null && corrupted.length > 3) {
            Arrays.sort(corrupted, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (int i = 3; i < corrupted.length; i++) //noinspection ResultOfMethodCallIgnored
                corrupted[i].delete();
        }
    }
}
