package com.roll20app.vttvault;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

/**
 * Diagnostics de l'app : erreurs réseau récentes (mémoire, bornées) et dernier import PDF
 * (persisté). Méthodes thread-safe ; aucune mise à jour d'interface ici.
 */
public final class AppDiagnostics {

    private static final int MAX_ERRORS = 10;
    private static final LinkedList<String> NETWORK_ERRORS = new LinkedList<>();
    private static final String PREFS = "app_diagnostics";
    private static final String KEY_LAST_PDF = "last_pdf_import";

    private AppDiagnostics() {}

    private static String stamp() {
        return new SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(new Date());
    }

    public static void recordNetworkError(String source, String message) {
        String line = stamp() + " [" + (source != null ? source : "réseau") + "] "
                + (message != null && !message.trim().isEmpty() ? message.trim() : "erreur inconnue");
        synchronized (NETWORK_ERRORS) {
            NETWORK_ERRORS.addFirst(line);
            while (NETWORK_ERRORS.size() > MAX_ERRORS) NETWORK_ERRORS.removeLast();
        }
    }

    public static List<String> getNetworkErrors() {
        synchronized (NETWORK_ERRORS) {
            return new ArrayList<>(NETWORK_ERRORS);
        }
    }

    public static void recordPdfImport(Context ctx, String sheetName, int pages, int warnings, boolean usedOcr) {
        if (ctx == null) return;
        String line = stamp() + " — « " + (sheetName != null ? sheetName : "?") + " », " + pages + " p., "
                + warnings + " avertissement(s)" + (usedOcr ? ", OCR" : "");
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        p.edit().putString(KEY_LAST_PDF, line).apply();
    }

    // ---- Mesures de démarrage (légères, sans effet sur l'interface) ----

    private static final StringBuilder STARTUP = new StringBuilder();
    private static long startupT0 = 0L;
    private static long startupLast = 0L;
    private static long startupTotalMs = -1L;

    /** Début de la mesure du démarrage (à appeler en tête de {@code onCreate}). */
    public static synchronized void startupBegin() {
        startupT0 = android.os.SystemClock.elapsedRealtime();
        startupLast = startupT0;
        STARTUP.setLength(0);
    }

    /** Fin d'une phase : durée depuis la phase précédente, journalisée sous le tag « VTTPerf ». */
    public static synchronized void startupMark(String phase) {
        if (startupT0 == 0L || startupTotalMs >= 0) return;
        long now = android.os.SystemClock.elapsedRealtime();
        if (STARTUP.length() > 0) STARTUP.append(", ");
        STARTUP.append(phase).append(' ').append(now - startupLast).append(" ms");
        startupLast = now;
        android.util.Log.i("VTTPerf", phase + " +" + (now - startupT0) + " ms");
    }

    /** Clôt la mesure (premier affichage) ; les appels suivants sont ignorés. */
    public static synchronized void startupEnd() {
        if (startupT0 == 0L || startupTotalMs >= 0) return;
        startupTotalMs = android.os.SystemClock.elapsedRealtime() - startupT0;
        android.util.Log.i("VTTPerf", "premier affichage : " + startupTotalMs + " ms (" + STARTUP + ")");
    }

    /** Résumé lisible pour le dialogue « État de l'app ». */
    public static synchronized String getStartupSummary() {
        if (startupTotalMs < 0) return "non mesuré";
        return startupTotalMs + " ms (" + STARTUP + ")";
    }

    public static String getLastPdfImport(Context ctx) {
        if (ctx == null) return "aucun";
        SharedPreferences p = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return p.getString(KEY_LAST_PDF, "aucun");
    }
}
