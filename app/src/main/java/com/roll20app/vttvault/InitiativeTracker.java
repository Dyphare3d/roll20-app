package com.roll20app.vttvault;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Tracker d'initiative léger : personnage + PNJ / alliés temporaires, tri croissant ou
 * décroissant, tour courant et compteur de rounds. Sérialisé dans la fiche (« initiativeTracker »).
 */
public final class InitiativeTracker {

    public static final class Combatant {
        public String name;
        public int initiative;
        /** true pour le personnage de la fiche. */
        public boolean isPlayer;
        public String note = "";

        public Combatant(String name, int initiative, boolean isPlayer) {
            this.name = name != null ? name.trim() : "";
            this.initiative = initiative;
            this.isPlayer = isPlayer;
        }
    }

    public final List<Combatant> combatants = new ArrayList<>();
    /** Index du combattant dont c'est le tour (dans l'ordre trié). */
    public int turnIndex = 0;
    /** Round courant (0 = combat non commencé). */
    public int round = 0;
    /** true = initiative la plus haute d'abord (règle 5e). */
    public boolean descending = true;

    public boolean isActive() {
        return round > 0 && !combatants.isEmpty();
    }

    public Combatant add(String name, int initiative, boolean isPlayer) {
        if (name == null || name.trim().isEmpty()) return null;
        Combatant current = current();
        Combatant c = new Combatant(name, initiative, isPlayer);
        combatants.add(c);
        sort();
        restoreTurn(current);
        return c;
    }

    /** Ajoute ou met à jour l'entrée du personnage. */
    public void setPlayer(String name, int initiative) {
        Combatant current = current();
        for (Combatant c : combatants) {
            if (c.isPlayer) {
                c.name = name != null ? name : c.name;
                c.initiative = initiative;
                sort();
                restoreTurn(current);
                return;
            }
        }
        add(name, initiative, true);
    }

    public boolean remove(int index) {
        if (index < 0 || index >= combatants.size()) return false;
        Combatant current = current();
        combatants.remove(index);
        if (combatants.isEmpty()) {
            reset();
            return true;
        }
        if (index < turnIndex) turnIndex--;
        else if (combatants.indexOf(current) < 0 && turnIndex >= combatants.size()) {
            turnIndex = 0;
            if (round > 0) round++;
        }
        turnIndex = Math.max(0, Math.min(turnIndex, combatants.size() - 1));
        return true;
    }

    public void setDescending(boolean desc) {
        Combatant current = current();
        descending = desc;
        sort();
        restoreTurn(current);
    }

    /** Tri stable ; à égalité, le personnage joueur passe en premier. */
    public void sort() {
        Collections.sort(combatants, (a, b) -> {
            int c = descending ? Integer.compare(b.initiative, a.initiative) : Integer.compare(a.initiative, b.initiative);
            if (c != 0) return c;
            return Boolean.compare(b.isPlayer, a.isPlayer);
        });
    }

    private void restoreTurn(Combatant current) {
        if (current == null) return;
        int i = combatants.indexOf(current);
        if (i >= 0) turnIndex = i;
    }

    public Combatant current() {
        if (combatants.isEmpty() || turnIndex < 0 || turnIndex >= combatants.size()) return null;
        return combatants.get(turnIndex);
    }

    /** Démarre (round 1, premier combattant) ou passe au tour suivant (nouveau round en fin de liste). */
    public Combatant nextTurn() {
        if (combatants.isEmpty()) return null;
        if (round == 0) {
            round = 1;
            turnIndex = 0;
        } else {
            turnIndex++;
            if (turnIndex >= combatants.size()) {
                turnIndex = 0;
                round++;
            }
        }
        return current();
    }

    /** Fin du combat : garde la liste, remet tour / round à zéro. */
    public void endCombat() {
        round = 0;
        turnIndex = 0;
    }

    public void reset() {
        combatants.clear();
        round = 0;
        turnIndex = 0;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            JSONArray arr = new JSONArray();
            for (Combatant c : combatants) {
                arr.put(new JSONObject().put("name", c.name).put("initiative", c.initiative)
                        .put("isPlayer", c.isPlayer).put("note", c.note != null ? c.note : ""));
            }
            o.put("combatants", arr);
            o.put("turnIndex", turnIndex);
            o.put("round", round);
            o.put("descending", descending);
        } catch (JSONException ignored) {}
        return o;
    }

    public void readJson(JSONObject o) {
        reset();
        if (o == null) return;
        JSONArray arr = o.optJSONArray("combatants");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject c = arr.optJSONObject(i);
                if (c == null) continue;
                String n = JsonSafe.str(c, "name", "").trim();
                if (n.isEmpty()) continue;
                Combatant cb = new Combatant(n, c.optInt("initiative", 0), c.optBoolean("isPlayer", false));
                cb.note = c.isNull("note") ? "" : JsonSafe.str(c, "note", "");
                combatants.add(cb);
            }
        }
        descending = o.optBoolean("descending", true);
        round = Math.max(0, o.optInt("round", 0));
        turnIndex = combatants.isEmpty() ? 0 : Math.max(0, Math.min(combatants.size() - 1, o.optInt("turnIndex", 0)));
    }
}
