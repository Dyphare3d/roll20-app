package com.roll20app.vttvault;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Objects;

/**
 * Historique d'annulation des points de vie (PV, PV temporaires, jets contre la mort,
 * concentration). Volontairement en mémoire seulement : il ne touche pas au format de sauvegarde
 * JSON et repart à zéro au changement de fiche. Thread principal uniquement.
 */
final class HpHistory {

    /** Nombre d'états conservés (une rafale de ±1 PV reste annulable pas à pas). */
    static final int MAX = 10;

    /** Instantané immuable de l'état vital d'une fiche. */
    static final class State {
        final int hp;
        final int temp;
        final boolean[] success;
        final boolean[] fail;
        final String concentration;

        State(int hp, int temp, boolean[] success, boolean[] fail, String concentration) {
            this.hp = hp;
            this.temp = temp;
            this.success = success != null ? success.clone() : new boolean[3];
            this.fail = fail != null ? fail.clone() : new boolean[3];
            this.concentration = concentration != null ? concentration : "";
        }

        static State of(CharacterSheet s) {
            return new State(s.hpCurrent, s.hpTemp, s.deathSuccess, s.deathFail, s.concentrationSpell);
        }

        void applyTo(CharacterSheet s) {
            s.hpCurrent = hp;
            s.hpTemp = temp;
            System.arraycopy(success, 0, s.deathSuccess, 0, Math.min(success.length, s.deathSuccess.length));
            System.arraycopy(fail, 0, s.deathFail, 0, Math.min(fail.length, s.deathFail.length));
            s.concentrationSpell = concentration;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof State)) return false;
            State x = (State) o;
            return hp == x.hp && temp == x.temp && Arrays.equals(success, x.success)
                    && Arrays.equals(fail, x.fail) && concentration.equals(x.concentration);
        }

        @Override
        public int hashCode() {
            return Objects.hash(hp, temp, Arrays.hashCode(success), Arrays.hashCode(fail), concentration);
        }
    }

    private final ArrayDeque<State> undo = new ArrayDeque<>();
    private State last;

    /** Nouvelle fiche : l'historique repart de son état courant. */
    void reset(State current) {
        undo.clear();
        last = current;
    }

    /** Enregistre l'état courant ; empile l'état précédent s'il a changé. */
    void observe(State current) {
        if (current == null) return;
        if (last != null && !last.equals(current)) {
            undo.push(last);
            while (undo.size() > MAX) undo.removeLast();
        }
        last = current;
    }

    boolean canUndo() {
        return !undo.isEmpty();
    }

    int size() {
        return undo.size();
    }

    /** Dépile l'état précédent (qui redevient l'état de référence) ; null si rien à annuler. */
    State undo() {
        if (undo.isEmpty()) return null;
        last = undo.pop();
        return last;
    }

    /** Libellé court du prochain retour arrière, ex. « PV 7 → 12 ». */
    String undoLabel(State current) {
        State prev = undo.peek();
        if (prev == null || current == null) return "";
        if (prev.hp != current.hp) return "PV " + current.hp + " → " + prev.hp;
        if (prev.temp != current.temp) return "PV temp. " + current.temp + " → " + prev.temp;
        if (!prev.concentration.equals(current.concentration)) return "concentration";
        return "jets contre la mort";
    }
}
