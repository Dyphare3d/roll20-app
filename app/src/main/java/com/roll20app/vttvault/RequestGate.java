package com.roll20app.vttvault;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Jeton de génération pour ignorer les réponses réseau périmées : chaque nouvelle requête (ou
 * annulation) invalide les précédentes ; une réponse n'est appliquée que si son jeton est courant.
 * Thread-safe.
 */
public final class RequestGate {

    private final AtomicInteger generation = new AtomicInteger();

    /** Invalide toutes les requêtes en cours et retourne le nouveau jeton courant. */
    public int next() {
        return generation.incrementAndGet();
    }

    /** Jeton courant (à capturer au lancement d'une requête). */
    public int current() {
        return generation.get();
    }

    /** Vrai si la réponse portant ce jeton est toujours d'actualité. */
    public boolean isCurrent(int token) {
        return generation.get() == token;
    }
}
