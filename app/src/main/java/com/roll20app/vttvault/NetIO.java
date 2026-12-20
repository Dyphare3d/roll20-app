package com.roll20app.vttvault;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/**
 * Lecture réseau bornée et partagée (Open5e). Le décodage gzip est déjà transparent avec
 * {@link java.net.HttpURLConnection} sur Android (en-tête Accept-Encoding ajouté automatiquement) :
 * on ne le force pas, pour ne pas désactiver ce décodage.
 */
public final class NetIO {

    /** Taille maximale d'une réponse JSON acceptée (caractères) : une page Open5e pèse ~100 à 600 Ko. */
    public static final int MAX_RESPONSE_CHARS = 8 * 1024 * 1024;
    /** Longueur maximale d'un corps d'erreur repris dans un message. */
    public static final int MAX_ERROR_SNIPPET = 300;

    private NetIO() {}

    /** Lit tout le flux en UTF-8 par blocs de 8 Ko ; IOException si {@code maxChars} est dépassé. */
    public static String readBounded(InputStream in, int maxChars) throws IOException {
        if (in == null) throw new IOException("flux vide");
        StringBuilder sb = new StringBuilder(16 * 1024);
        char[] buf = new char[8192];
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            int n;
            while ((n = r.read(buf)) != -1) {
                if (sb.length() + n > maxChars) {
                    throw new IOException("réponse trop volumineuse (> " + (maxChars / 1024) + " Ko)");
                }
                sb.append(buf, 0, n);
            }
        }
        return sb.toString();
    }

    /** Extrait court d'un corps d'erreur, sur une ligne. */
    public static String snippet(String body) {
        if (body == null) return "";
        String s = body.replaceAll("\\s+", " ").trim();
        return s.length() > MAX_ERROR_SNIPPET ? s.substring(0, MAX_ERROR_SNIPPET) + "…" : s;
    }
}
