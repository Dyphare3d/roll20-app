package com.roll20app.vttvault;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Carnet de session : notes datées, PNJ / lieux épinglés, quêtes actives et récapitulatif de fin
 * de séance (Markdown). Sérialisé dans la fiche (« campaign »). Pur Java + org.json.
 */
public final class CampaignNotebook {

    public static final int MAX_NOTES = 200;

    public static final String PIN_NPC = "npc";
    public static final String PIN_PLACE = "place";

    public static final class Note {
        public long timestamp;
        public String text;

        public Note(long timestamp, String text) {
            this.timestamp = timestamp;
            this.text = text != null ? text.trim() : "";
        }
    }

    public static final class Pin {
        public String kind;
        public String name;
        public String desc;

        public Pin(String kind, String name, String desc) {
            this.kind = PIN_PLACE.equals(kind) ? PIN_PLACE : PIN_NPC;
            this.name = name != null ? name.trim() : "";
            this.desc = desc != null ? desc.trim() : "";
        }
    }

    public static final class Quest {
        public String title;
        public String desc;
        public boolean done;

        public Quest(String title, String desc, boolean done) {
            this.title = title != null ? title.trim() : "";
            this.desc = desc != null ? desc.trim() : "";
            this.done = done;
        }
    }

    /** Notes, la plus récente en premier. */
    public final List<Note> notes = new ArrayList<>();
    public final List<Pin> pins = new ArrayList<>();
    public final List<Quest> quests = new ArrayList<>();
    /** Numéro de la séance en cours. */
    public int sessionNumber = 1;
    /** Début de la séance en cours (ms) ; les notes postérieures entrent dans le récapitulatif. */
    public long sessionStart = 0;

    public boolean isEmpty() {
        return notes.isEmpty() && pins.isEmpty() && quests.isEmpty();
    }

    public Note addNote(String text, long now) {
        if (text == null || text.trim().isEmpty()) return null;
        Note n = new Note(now, text);
        notes.add(0, n);
        while (notes.size() > MAX_NOTES) notes.remove(notes.size() - 1);
        if (sessionStart == 0) sessionStart = now;
        return n;
    }

    public Pin addPin(String kind, String name, String desc) {
        if (name == null || name.trim().isEmpty()) return null;
        Pin p = new Pin(kind, name, desc);
        pins.add(p);
        return p;
    }

    public Quest addQuest(String title, String desc) {
        if (title == null || title.trim().isEmpty()) return null;
        Quest q = new Quest(title, desc, false);
        quests.add(q);
        return q;
    }

    public List<Quest> activeQuests() {
        List<Quest> out = new ArrayList<>();
        for (Quest q : quests) if (!q.done) out.add(q);
        return out;
    }

    /** Clôt la séance : la suivante commence maintenant. */
    public void startNewSession(long now) {
        sessionNumber++;
        sessionStart = now;
    }

    public static String formatDate(long ts) {
        return new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(new Date(ts));
    }

    /**
     * Récapitulatif de fin de séance en Markdown : notes de la séance (ordre chronologique),
     * quêtes actives / terminées, PNJ et lieux épinglés, puis l'état du personnage.
     */
    public String buildRecapMarkdown(CharacterSheet s, long now) {
        StringBuilder md = new StringBuilder();
        String who = s != null && s.name != null ? s.name : "Personnage";
        md.append("# Récapitulatif — séance ").append(sessionNumber).append(" (").append(who).append(")\n\n");
        md.append("_").append(formatDate(now)).append("_\n\n");
        List<Note> session = new ArrayList<>();
        for (Note n : notes) if (n.timestamp >= sessionStart) session.add(0, n);
        md.append("## Notes de séance\n\n");
        if (session.isEmpty()) md.append("_Aucune note._\n");
        for (Note n : session) md.append("- **").append(formatDate(n.timestamp)).append("** — ").append(n.text.replace("\n", " ")).append('\n');
        md.append("\n## Quêtes actives\n\n");
        List<Quest> active = activeQuests();
        if (active.isEmpty()) md.append("_Aucune._\n");
        for (Quest q : active) md.append("- [ ] **").append(q.title).append("**").append(q.desc.isEmpty() ? "" : " — " + q.desc).append('\n');
        boolean anyDone = false;
        for (Quest q : quests) {
            if (!q.done) continue;
            if (!anyDone) {
                md.append("\n## Quêtes terminées\n\n");
                anyDone = true;
            }
            md.append("- [x] ").append(q.title).append('\n');
        }
        appendPins(md, PIN_NPC, "PNJ épinglés");
        appendPins(md, PIN_PLACE, "Lieux épinglés");
        if (s != null) {
            md.append("\n## État du personnage\n\n");
            md.append("- PV ").append(s.hpCurrent).append('/').append(s.hpMax);
            if (s.hpTemp > 0) md.append(" (+").append(s.hpTemp).append(" temp.)");
            md.append('\n');
            md.append("- Dés de vie : ").append(s.getAvailableHitDice()).append('/').append(s.getTotalHitDice()).append('\n');
            md.append("- Bourse : ").append(CoinPurse.summary(s.coins)).append('\n');
            if (s.isConcentrating()) md.append("- Concentration : ").append(s.concentrationSpell).append('\n');
        }
        return md.toString();
    }

    private void appendPins(StringBuilder md, String kind, String title) {
        boolean any = false;
        for (Pin p : pins) {
            if (!kind.equals(p.kind)) continue;
            if (!any) {
                md.append("\n## ").append(title).append("\n\n");
                any = true;
            }
            md.append("- **").append(p.name).append("**").append(p.desc.isEmpty() ? "" : " — " + p.desc).append('\n');
        }
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            JSONArray na = new JSONArray();
            for (Note n : notes) na.put(new JSONObject().put("ts", n.timestamp).put("text", n.text));
            JSONArray pa = new JSONArray();
            for (Pin p : pins) pa.put(new JSONObject().put("kind", p.kind).put("name", p.name).put("desc", p.desc));
            JSONArray qa = new JSONArray();
            for (Quest q : quests) qa.put(new JSONObject().put("title", q.title).put("desc", q.desc).put("done", q.done));
            o.put("notes", na).put("pins", pa).put("quests", qa)
                    .put("sessionNumber", sessionNumber).put("sessionStart", sessionStart);
        } catch (JSONException ignored) {}
        return o;
    }

    public void readJson(JSONObject o) {
        notes.clear();
        pins.clear();
        quests.clear();
        sessionNumber = 1;
        sessionStart = 0;
        if (o == null) return;
        JSONArray na = o.optJSONArray("notes");
        if (na != null) for (int i = 0; i < na.length() && notes.size() < MAX_NOTES; i++) {
            JSONObject n = na.optJSONObject(i);
            if (n != null && !JsonSafe.str(n, "text", "").trim().isEmpty()) notes.add(new Note(n.optLong("ts", 0), JsonSafe.str(n, "text")));
        }
        JSONArray pa = o.optJSONArray("pins");
        if (pa != null) for (int i = 0; i < pa.length(); i++) {
            JSONObject p = pa.optJSONObject(i);
            if (p != null && !JsonSafe.str(p, "name", "").trim().isEmpty()) pins.add(new Pin(JsonSafe.str(p, "kind"), JsonSafe.str(p, "name"), JsonSafe.str(p, "desc", "")));
        }
        JSONArray qa = o.optJSONArray("quests");
        if (qa != null) for (int i = 0; i < qa.length(); i++) {
            JSONObject q = qa.optJSONObject(i);
            if (q != null && !JsonSafe.str(q, "title", "").trim().isEmpty()) quests.add(new Quest(JsonSafe.str(q, "title"), JsonSafe.str(q, "desc", ""), q.optBoolean("done", false)));
        }
        sessionNumber = Math.max(1, o.optInt("sessionNumber", 1));
        sessionStart = Math.max(0, o.optLong("sessionStart", 0));
    }
}
