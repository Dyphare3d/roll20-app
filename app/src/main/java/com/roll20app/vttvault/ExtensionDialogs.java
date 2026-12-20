package com.roll20app.vttvault;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/**
 * Dialogues des fonctionnalités étendues : calculateur de PV, jets contre la mort, initiative,
 * rituels, composantes, bourse, équipement / CA, carnet de campagne, lecture rapide, profils
 * d'affichage, sauvegardes automatiques et pack homebrew. Appels depuis le thread principal ;
 * toute I/O disque passe par l'{@link ExecutorService} fourni.
 */
public final class ExtensionDialogs {

    private ExtensionDialogs() {}

    private static Handler mainHandler;

    /** Handler du thread principal (créé à la demande : la classe reste chargeable en test JVM). */
    private static synchronized Handler main() {
        if (mainHandler == null) mainHandler = new Handler(Looper.getMainLooper());
        return mainHandler;
    }
    private static final Random RNG = new Random();

    private static boolean alive(Activity a) {
        return SessionDialogs.alive(a);
    }

    private static void changed(Runnable r) {
        if (r != null) r.run();
    }

    private static LinearLayout form(Context a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = R20UiFactory.dp(a, 18);
        l.setPadding(p, R20UiFactory.dp(a, 8), p, R20UiFactory.dp(a, 4));
        return l;
    }

    private static ScrollView scroll(Context a, View content) {
        ScrollView sv = new ScrollView(a);
        sv.addView(content);
        return sv;
    }

    private static TextView text(Context a, String s, float size, boolean bold) {
        TextView tv = new TextView(a);
        tv.setText(s);
        tv.setTextSize(size);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, R20UiFactory.dp(a, 3), 0, R20UiFactory.dp(a, 3));
        return tv;
    }

    private static Button pill(Context a, String label) {
        return R20UiFactory.createPillButton(a, label, Parchment.SURFACE, R20UiFactory.COLOR_INK, Parchment.BORDER);
    }

    private static LinearLayout row(Context a) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        return r;
    }

    private static LinearLayout.LayoutParams weight(Context a) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 2), R20UiFactory.dp(a, 2));
        return lp;
    }

    private static EditText field(Context a, String hint, int inputType) {
        EditText ed = new EditText(a);
        ed.setHint(hint);
        ed.setInputType(inputType);
        ed.setSingleLine(inputType != (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE));
        return ed;
    }

    private static int parseInt(EditText ed, int fallback) {
        try {
            return Integer.parseInt(ed.getText().toString().trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static void toast(Activity a, String msg) {
        if (alive(a)) Toast.makeText(a, msg, Toast.LENGTH_SHORT).show();
    }

    private static void show(Activity a, AlertDialog d) {
        if (alive(a)) d.show();
    }

    // ==========================================================================================
    // COMBAT
    // ==========================================================================================

    /**
     * Calculateur de dégâts / soins : « -12 », « +8 », « 2d6+3 ». PV temporaires consommés avant
     * les PV, résistance / vulnérabilité / immunité, JS de concentration proposé si besoin.
     */
    public static void showHpCalculator(Activity a, CharacterSheet s, boolean healDefault, DiceTrayDialog tray, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        LinearLayout root = form(a);
        root.addView(text(a, "PV " + s.hpCurrent + "/" + s.hpMax + (s.hpTemp > 0 ? " • " + s.hpTemp + " PV temporaires (absorbés en premier)" : "")
                + (s.isConcentrating() ? "\n🧠 Concentration : " + s.concentrationSpell : ""), 12.5f, false));
        EditText ed = field(a, "Valeur ou formule : -12, +8, 2d6+3", InputType.TYPE_CLASS_TEXT);
        root.addView(ed);
        root.addView(text(a, "Sans signe : " + (healDefault ? "soins" : "dégâts") + ". « + » = soins, « - » = dégâts.", 11f, false));
        root.addView(text(a, "Type de dégâts (applique résistances / vulnérabilités / immunités de la fiche)", 11.5f, true));
        Spinner dmgType = new Spinner(a);
        List<String> types = new ArrayList<>();
        types.add("— type non précisé —");
        for (String t : CombatMath.DAMAGE_TYPES) types.add(t);
        dmgType.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, types));
        root.addView(dmgType);
        root.addView(text(a, "Modificateur", 11.5f, true));
        Spinner mod = new Spinner(a);
        List<String> mods = new ArrayList<>();
        for (CombatMath.DamageModifier m : CombatMath.DamageModifier.values()) mods.add(m.label);
        mod.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, mods));
        root.addView(mod);
        dmgType.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (position <= 0) return;
                mod.setSelection(CombatMath.modifierFor(s, CombatMath.DAMAGE_TYPES[position - 1]).ordinal());
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        if (s.hasCondition("PETRIFIED")) mod.setSelection(CombatMath.DamageModifier.RESISTANCE.ordinal());
        CheckBox crit = new CheckBox(a);
        crit.setText("Coup critique (à 0 PV : deux échecs de jet contre la mort)");
        root.addView(crit);
        new AlertDialog.Builder(a)
                .setTitle(healDefault ? "💚 Soins / dégâts" : "💥 Dégâts / soins")
                .setView(scroll(a, root))
                .setPositiveButton("Appliquer", (d, w) -> {
                    CombatMath.HpChange ch = CombatMath.parseHpChange(ed.getText().toString(), healDefault, RNG);
                    if (ch == null || ch.amount <= 0) {
                        toast(a, "Saisie invalide (ex. -12, +8, 2d6+3)");
                        return;
                    }
                    if (tray != null && ch.detail.contains("d")) tray.record((ch.heal ? "Soins " : "Dégâts ") + ch.detail);
                    if (ch.heal) {
                        boolean wasDown = s.hpCurrent <= 0;
                        int gained = s.heal(ch.amount);
                        s.addLog("Soins : +" + gained + " (" + ch.detail + ") → PV " + s.hpCurrent + "/" + s.hpMax
                                + (wasDown && s.hpCurrent > 0 ? " — jets contre la mort réinitialisés" : ""));
                        toast(a, "+" + gained + " PV → " + s.hpCurrent + "/" + s.hpMax);
                        changed(onChanged);
                        return;
                    }
                    CombatMath.DamageModifier m = CombatMath.DamageModifier.values()[Math.max(0, mod.getSelectedItemPosition())];
                    CombatMath.DamageOutcome o = CombatMath.applyDamage(s, ch.amount, m, crit.isChecked());
                    StringBuilder log = new StringBuilder("Dégâts : ").append(ch.detail);
                    if (dmgType.getSelectedItemPosition() > 0) log.append(' ').append(CombatMath.DAMAGE_TYPES[dmgType.getSelectedItemPosition() - 1]);
                    if (m != CombatMath.DamageModifier.NORMAL) log.append(" ").append(m.label).append(" → ").append(o.effective);
                    if (o.absorbedByTemp > 0) log.append(" (").append(o.absorbedByTemp).append(" absorbés par les PV temporaires)");
                    log.append(" → PV ").append(s.hpCurrent).append('/').append(s.hpMax);
                    if (o.deathFailuresAdded > 0) log.append(" — ").append(o.deathFailuresAdded).append(" échec(s) de jet contre la mort");
                    if (o.dead) log.append(" — MORT");
                    s.addLog(log.toString());
                    if (o.dead) toast(a, "☠️ Le personnage meurt (3 échecs ou dégâts massifs)");
                    else if (o.droppedToZero) toast(a, "0 PV : inconscient — jets contre la mort !");
                    else toast(a, "-" + o.effective + " PV → " + s.hpCurrent + "/" + s.hpMax);
                    changed(onChanged);
                    if (o.concentrationCheckNeeded) SessionDialogs.promptConcentrationSave(a, s, o.effective, tray, onChanged);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    /** Jets contre la mort : 3 succès / 3 échecs, jet de d20 direct. */
    public static void showDeathSaves(Activity a, CharacterSheet s, DiceTrayDialog tray, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        StringBuilder msg = new StringBuilder();
        msg.append("Succès : ").append(boxes(s.getDeathSuccessCount())).append("\nÉchecs : ").append(boxes(s.getDeathFailureCount())).append("\n\n");
        if (s.hpCurrent > 0) msg.append("Le personnage a ").append(s.hpCurrent).append(" PV : pas de jet contre la mort nécessaire.");
        else if (s.isDead()) msg.append("☠️ 3 échecs : le personnage est mort.");
        else if (s.isStable()) msg.append("🩹 Stabilisé (0 PV, inconscient). Récupère 1 PV après 1d4 heures.");
        else msg.append("d20 : 10+ = succès • 2-9 = échec • 1 = deux échecs • 20 = reprend 1 PV.\n"
                    + "Des dégâts à 0 PV ajoutent un échec (deux sur un critique).");
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle("💀 Jets contre la mort")
                .setMessage(msg.toString())
                .setNegativeButton("Fermer", null)
                .setNeutralButton("Réinitialiser", (d, w) -> {
                    s.resetDeathSaves();
                    s.addLog("Jets contre la mort réinitialisés");
                    changed(onChanged);
                });
        if (s.hpCurrent <= 0 && !s.isDead() && !s.isStable()) {
            b.setPositiveButton("🎲 Lancer le d20", (d, w) -> {
                int n = tray != null ? tray.rollSilently(20) : RNG.nextInt(20) + 1;
                CombatMath.DeathSaveResult r = s.recordDeathSave(n);
                String label;
                switch (r) {
                    case REVIVED: label = "20 naturel ! 1 PV, le personnage reprend conscience"; break;
                    case DOUBLE_FAILURE: label = "1 naturel : deux échecs"; break;
                    case SUCCESS: label = "Succès"; break;
                    case FAILURE: label = "Échec"; break;
                    case STABILIZED: label = "Troisième succès : stabilisé"; break;
                    case DEAD: label = "Troisième échec : mort"; break;
                    default: label = "—"; break;
                }
                if (tray != null) tray.record("Jet contre la mort : d20 = " + n + " → " + label);
                toast(a, "d20 = " + n + " → " + label);
                changed(onChanged);
                if (r != CombatMath.DeathSaveResult.REVIVED) showDeathSaves(a, s, tray, onChanged);
            });
        }
        show(a, b.create());
    }

    private static String boxes(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 3; i++) sb.append(i < n ? "● " : "○ ");
        return sb.toString().trim();
    }

    /** Tracker d'initiative (personnage + PNJ / alliés temporaires). */
    public static void showInitiativeTracker(Activity a, CharacterSheet s, DiceTrayDialog tray, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        InitiativeTracker t = s.initiativeTracker;
        LinearLayout root = form(a);
        TextView status = text(a, "", 14f, true);
        root.addView(status);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        LinearLayout addRow = row(a);
        EditText name = field(a, "PNJ / allié", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText init = field(a, "Init.", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        Button add = pill(a, "➕");
        add.setContentDescription("Ajouter le combattant");
        addRow.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addRow.addView(init, new LinearLayout.LayoutParams(R20UiFactory.dp(a, 64), ViewGroup.LayoutParams.WRAP_CONTENT));
        addRow.addView(add);
        root.addView(addRow);

        LinearLayout tools = row(a);
        Button mine = pill(a, "🎲 Mon init.");
        Button order = pill(a, "⇅ Tri");
        Button end = pill(a, "⏹ Fin");
        Button clear = pill(a, "🗑 Vider");
        tools.addView(mine, weight(a));
        tools.addView(order, weight(a));
        tools.addView(end, weight(a));
        tools.addView(clear, weight(a));
        root.addView(tools);

        int dexMod = CharacterSheet.getAbilityMod(s.getAbility("dex"));
        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            InitiativeTracker.Combatant cur = t.current();
            status.setText(t.isActive()
                    ? "Round " + t.round + " — tour de " + (cur != null ? cur.name : "?")
                    : t.combatants.isEmpty() ? "Aucun combattant : ajoutez votre initiative et les PNJ." : "Combat non commencé : « Tour suivant » pour démarrer.");
            order.setText(t.descending ? "⇅ Décroissant" : "⇅ Croissant");
            list.removeAllViews();
            for (int i = 0; i < t.combatants.size(); i++) {
                final int idx = i;
                InitiativeTracker.Combatant c = t.combatants.get(i);
                LinearLayout r = row(a);
                boolean isTurn = t.isActive() && i == t.turnIndex;
                TextView tv = text(a, (isTurn ? "▶ " : "   ") + c.initiative + "  " + c.name + (c.isPlayer ? " (vous)" : ""), 13.5f, isTurn);
                if (isTurn) tv.setTextColor(R20UiFactory.COLOR_R20_RED);
                r.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                Button del = R20UiFactory.createPillButton(a, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
                del.setContentDescription("Retirer " + c.name);
                del.setOnClickListener(v -> {
                    t.remove(idx);
                    changed(onChanged);
                    render[0].run();
                });
                r.addView(del);
                list.addView(r);
            }
        };
        add.setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                toast(a, "Nom requis");
                return;
            }
            int value = init.getText().toString().trim().isEmpty() ? RNG.nextInt(20) + 1 : parseInt(init, 0);
            t.add(n, value, false);
            name.setText("");
            init.setText("");
            changed(onChanged);
            render[0].run();
        });
        mine.setOnClickListener(v -> {
            int d20 = tray != null ? tray.rollSilently(20) : RNG.nextInt(20) + 1;
            int total = d20 + dexMod;
            t.setPlayer(s.name, total);
            if (tray != null) tray.record("Initiative : d20 (" + d20 + ") " + CharacterSheet.formatSigned(dexMod) + " = " + total);
            s.addLog("Initiative : " + total);
            changed(onChanged);
            render[0].run();
        });
        order.setOnClickListener(v -> {
            t.setDescending(!t.descending);
            changed(onChanged);
            render[0].run();
        });
        end.setOnClickListener(v -> {
            if (t.round > 0) s.addLog("Fin du combat (" + t.round + " round(s))");
            t.endCombat();
            changed(onChanged);
            render[0].run();
        });
        clear.setOnClickListener(v -> {
            t.reset();
            changed(onChanged);
            render[0].run();
        });
        render[0].run();

        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle("⚔️ Initiative")
                .setView(scroll(a, root))
                .setPositiveButton("Tour suivant ▶", null)
                .setNegativeButton("Fermer", null)
                .create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int before = t.round;
            InitiativeTracker.Combatant c = t.nextTurn();
            if (c == null) {
                toast(a, "Ajoutez au moins un combattant");
                return;
            }
            if (t.round != before) s.addLog("Initiative : round " + t.round);
            if (c.isPlayer) toast(a, "🎯 À vous de jouer !");
            changed(onChanged);
            render[0].run();
        }));
        show(a, d);
    }

    // ==========================================================================================
    // MAGIE
    // ==========================================================================================

    /** Rituels lançables sans emplacement (+10 minutes). */
    public static void showRitualCaster(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        List<CharacterSheet.SpellItem> rituals = SpellCasting.ritualSpells(s);
        LinearLayout root = form(a);
        root.addView(text(a, SpellCasting.RITUAL_RULE, 11.5f, false));
        if (rituals.isEmpty()) {
            root.addView(text(a, "Aucun sort rituel sur la fiche (badge « Rituel » ou mention « rituel » dans les notes).", 12.5f, true));
        }
        AlertDialog[] holder = new AlertDialog[1];
        for (CharacterSheet.SpellItem sp : rituals) {
            boolean ok = SpellCasting.canCastAsRitual(s, sp);
            Button b = pill(a, (ok ? "🕯 " : "⛔ ") + sp.name + " (niv. " + sp.level + ")"
                    + (ok ? "" : " — non préparé"));
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setEnabled(ok);
            b.setOnClickListener(v -> {
                s.addLog("Lance " + sp.name + " en rituel (+10 min, sans emplacement)");
                if (sp.isConcentration()) {
                    String prev = s.concentrationSpell != null ? s.concentrationSpell : "";
                    s.concentrationSpell = sp.name;
                    if (!prev.isEmpty() && !prev.equals(sp.name)) s.addLog("Concentration : " + sp.name + " (remplace " + prev + ")");
                }
                SpellCasting.Components c = SpellCasting.componentsOf(sp);
                toast(a, "🕯 " + sp.name + " : rituel lancé (temps d'incantation +10 min)"
                        + (c.costGp > 0 ? " — composante " + c.costGp + " po requise" : ""));
                changed(onChanged);
                if (holder[0] != null) holder[0].dismiss();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = R20UiFactory.dp(a, 4);
            root.addView(b, lp);
        }
        holder[0] = new AlertDialog.Builder(a)
                .setTitle("🕯 Rituels lançables sans emplacement")
                .setView(scroll(a, root))
                .setNegativeButton("Fermer", null)
                .create();
        show(a, holder[0]);
    }

    /** Infobulle des composantes V/S/M d'un sort. */
    public static void showComponentsInfo(Activity a, CharacterSheet.SpellItem sp) {
        if (!alive(a) || sp == null) return;
        SpellCasting.Components c = SpellCasting.componentsOf(sp);
        new AlertDialog.Builder(a)
                .setTitle("Composantes — " + (sp.name != null ? sp.name : "sort") + (c.isEmpty() ? "" : " (" + c.code() + ")"))
                .setMessage(c.isEmpty() ? "Composantes inconnues : ajoutez « Composantes : V, S, M (…) » dans les notes du sort." : c.tooltip())
                .setPositiveButton("OK", null)
                .show();
    }

    // ==========================================================================================
    // INVENTAIRE
    // ==========================================================================================

    /** Bourse : conversion, regroupement automatique, ajout / paiement, poids des pièces. */
    public static void showCoinPurse(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        LinearLayout root = form(a);
        TextView summary = text(a, CoinPurse.summary(s.coins), 13f, true);
        root.addView(summary);
        Runnable refresh = () -> summary.setText(CoinPurse.summary(s.coins));

        root.addView(text(a, "Convertir", 12f, true));
        LinearLayout conv = row(a);
        EditText amount = field(a, "Qté", InputType.TYPE_CLASS_NUMBER);
        Spinner from = new Spinner(a);
        Spinner to = new Spinner(a);
        from.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, CoinPurse.LABELS));
        to.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, CoinPurse.LABELS));
        from.setSelection(1);
        to.setSelection(3);
        conv.addView(amount, new LinearLayout.LayoutParams(R20UiFactory.dp(a, 70), ViewGroup.LayoutParams.WRAP_CONTENT));
        conv.addView(from, weight(a));
        conv.addView(text(a, "→", 14f, true));
        conv.addView(to, weight(a));
        root.addView(conv);
        LinearLayout convBtns = row(a);
        Button doConv = pill(a, "💱 Convertir");
        Button auto = pill(a, "🔁 Regrouper (10 PC→1 PA, 10 PA→1 PO)");
        convBtns.addView(doConv, weight(a));
        convBtns.addView(auto, weight(a));
        root.addView(convBtns);
        doConv.setOnClickListener(v -> {
            String f = CoinPurse.KEYS[from.getSelectedItemPosition()];
            String tk = CoinPurse.KEYS[to.getSelectedItemPosition()];
            int n = parseInt(amount, s.coins.getOrDefault(f, 0));
            int made = CoinPurse.convert(s.coins, f, tk, n);
            if (made <= 0) {
                toast(a, "Conversion impossible (quantité insuffisante ou identique)");
                return;
            }
            s.addLog("Bourse : conversion → +" + made + " " + CoinPurse.label(tk));
            refresh.run();
            changed(onChanged);
        });
        auto.setOnClickListener(v -> {
            int saved = CoinPurse.consolidate(s.coins);
            toast(a, saved > 0 ? saved + " pièce(s) en moins à porter" : "Rien à regrouper");
            refresh.run();
            changed(onChanged);
        });

        root.addView(text(a, "Recevoir / payer", 12f, true));
        LinearLayout pay = row(a);
        EditText payAmt = field(a, "Montant", InputType.TYPE_CLASS_NUMBER);
        Spinner payCoin = new Spinner(a);
        payCoin.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, CoinPurse.LABELS));
        payCoin.setSelection(3);
        pay.addView(payAmt, new LinearLayout.LayoutParams(R20UiFactory.dp(a, 90), ViewGroup.LayoutParams.WRAP_CONTENT));
        pay.addView(payCoin, weight(a));
        root.addView(pay);
        LinearLayout payBtns = row(a);
        Button gain = pill(a, "➕ Recevoir");
        Button spend = pill(a, "➖ Payer (monnaie rendue)");
        payBtns.addView(gain, weight(a));
        payBtns.addView(spend, weight(a));
        root.addView(payBtns);
        gain.setOnClickListener(v -> {
            int n = parseInt(payAmt, 0);
            if (n <= 0) return;
            String k = CoinPurse.KEYS[payCoin.getSelectedItemPosition()];
            CoinPurse.add(s.coins, k, n);
            s.addLog("Bourse : +" + n + " " + CoinPurse.label(k));
            refresh.run();
            changed(onChanged);
        });
        spend.setOnClickListener(v -> {
            int n = parseInt(payAmt, 0);
            if (n <= 0) return;
            String k = CoinPurse.KEYS[payCoin.getSelectedItemPosition()];
            if (!CoinPurse.add(s.coins, k, -n)) {
                toast(a, "Fonds insuffisants");
                return;
            }
            s.addLog("Bourse : -" + n + " " + CoinPurse.label(k));
            refresh.run();
            changed(onChanged);
        });
        root.addView(text(a, "1 PP = 10 PO • 1 PO = 2 PE = 10 PA = 100 PC • 50 pièces = 1 lb", 10.5f, false));
        new AlertDialog.Builder(a)
                .setTitle("💰 Bourse")
                .setView(scroll(a, root))
                .setPositiveButton("Fermer", null)
                .show();
    }

    /** Éditeur d'un objet : équipé, harmonisation (3 max), poids, catégorie, armure / CA. */
    public static void showEquipmentEditor(Activity a, CharacterSheet s, CharacterSheet.EquipmentItem it, Runnable onChanged) {
        if (!alive(a) || s == null || it == null) return;
        LinearLayout root = form(a);
        EditText nameEd = field(a, "Nom", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        nameEd.setText(it.name);
        root.addView(nameEd);
        CheckBox equipped = new CheckBox(a);
        equipped.setText("Équipé / porté");
        equipped.setChecked(it.equipped);
        root.addView(equipped);
        CheckBox requires = new CheckBox(a);
        requires.setText("Nécessite une harmonisation");
        requires.setChecked(it.requiresAttunement);
        root.addView(requires);
        CheckBox attuned = new CheckBox(a);
        attuned.setText("Harmonisé (" + InventoryRules.countAttuned(s.equipment) + "/" + InventoryRules.MAX_ATTUNED + ")");
        attuned.setChecked(it.attuned);
        root.addView(attuned);

        LinearLayout r1 = row(a);
        EditText weightEd = field(a, "Poids (lb)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (it.weight > 0) weightEd.setText(String.format(Locale.ROOT, "%s", trimDouble(it.weight)));
        EditText catEd = field(a, "Catégorie", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        catEd.setText(it.category);
        r1.addView(weightEd, weight(a));
        r1.addView(catEd, weight(a));
        root.addView(r1);

        root.addView(text(a, "Armure", 11.5f, true));
        String[] types = {"Aucune", "Légère", "Intermédiaire", "Lourde", "Bouclier"};
        String[] typeKeys = {InventoryRules.ARMOR_NONE, InventoryRules.ARMOR_LIGHT, InventoryRules.ARMOR_MEDIUM, InventoryRules.ARMOR_HEAVY, InventoryRules.ARMOR_SHIELD};
        Spinner type = new Spinner(a);
        type.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, types));
        String effType = InventoryRules.effectiveArmorType(it);
        for (int i = 0; i < typeKeys.length; i++) if (typeKeys[i].equals(effType)) type.setSelection(i);
        root.addView(type);
        LinearLayout r2 = row(a);
        EditText baseEd = field(a, "CA de base", InputType.TYPE_CLASS_NUMBER);
        if (InventoryRules.effectiveAcBase(it) > 0) baseEd.setText(String.valueOf(InventoryRules.effectiveAcBase(it)));
        EditText bonusEd = field(a, "Bonus CA (+1…)", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        if (InventoryRules.effectiveAcBonus(it) != 0) bonusEd.setText(String.valueOf(InventoryRules.effectiveAcBonus(it)));
        r2.addView(baseEd, weight(a));
        r2.addView(bonusEd, weight(a));
        root.addView(r2);
        Button detect = pill(a, "🔎 Détecter depuis le nom (armures SRD)");
        detect.setOnClickListener(v -> {
            Object[] dt = InventoryRules.detectArmor(nameEd.getText().toString());
            String k = (String) dt[0];
            for (int i = 0; i < typeKeys.length; i++) if (typeKeys[i].equals(k)) type.setSelection(i);
            baseEd.setText((Integer) dt[1] > 0 ? String.valueOf(dt[1]) : "");
            int mb = InventoryRules.detectMagicBonus(nameEd.getText().toString());
            bonusEd.setText(mb != 0 ? String.valueOf(mb) : "");
            if (k.isEmpty()) toast(a, "Aucune armure SRD reconnue");
        });
        root.addView(detect);
        root.addView(text(a, "Objet non-armure avec bonus de CA (Anneau de protection…) : laissez « Aucune » et indiquez le bonus.", 10.5f, false));

        new AlertDialog.Builder(a)
                .setTitle("🎒 " + (it.name != null ? it.name : "Objet"))
                .setView(scroll(a, root))
                .setPositiveButton("Enregistrer", (d, w) -> {
                    String n = nameEd.getText().toString().trim();
                    if (!n.isEmpty()) it.name = n;
                    it.equipped = equipped.isChecked();
                    it.requiresAttunement = requires.isChecked();
                    try {
                        String wt = weightEd.getText().toString().trim().replace(',', '.');
                        it.weight = wt.isEmpty() ? 0 : Math.max(0, Double.parseDouble(wt));
                    } catch (NumberFormatException ignored) {}
                    it.category = catEd.getText().toString().trim();
                    it.armorType = typeKeys[Math.max(0, type.getSelectedItemPosition())];
                    it.acBase = Math.max(0, parseInt(baseEd, 0));
                    if (InventoryRules.ARMOR_SHIELD.equals(it.armorType) && it.acBase <= 0) it.acBase = 2;
                    it.acBonus = parseInt(bonusEd, 0);
                    if (!InventoryRules.setAttuned(s.equipment, it, attuned.isChecked())) {
                        toast(a, "Harmonisation impossible : " + InventoryRules.MAX_ATTUNED + " objets déjà harmonisés");
                    }
                    changed(onChanged);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private static String trimDouble(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    /** CA calculée depuis l'équipement (avec bouton « Appliquer »). */
    public static void showArmorClass(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        InventoryRules.ArmorClassResult r = InventoryRules.computeArmorClass(s);
        String msg = "CA calculée : " + r.total + "\n" + r.formula
                + (r.stealthDisadvantage ? "\n\n⚠️ Armure lourde : désavantage possible aux jets de Discrétion (selon l'armure)." : "")
                + "\n\nCA actuelle de la fiche : " + s.ac
                + "\nHarmonisation : " + InventoryRules.countAttuned(s.equipment) + "/" + InventoryRules.MAX_ATTUNED
                + "\n\nÉquipez armure / bouclier via ⚙ sur chaque objet. Les autres bonus (sorts, dons, style de combat Défense) restent à ajouter à la main.";
        new AlertDialog.Builder(a)
                .setTitle("🛡 Classe d'armure")
                .setMessage(msg)
                .setPositiveButton("Appliquer (" + r.total + ")", (d, w) -> {
                    if (s.ac != r.total) {
                        s.addLog("CA : " + s.ac + " → " + r.total + " (calculée)");
                        s.ac = r.total;
                        changed(onChanged);
                    }
                })
                .setNegativeButton("Fermer", null)
                .show();
    }

    // ==========================================================================================
    // CAMPAGNE
    // ==========================================================================================

    /** Carnet de session : notes datées, PNJ / lieux épinglés, quêtes, récapitulatif Markdown. */
    public static void showCampaignNotebook(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        CampaignNotebook nb = s.campaign;
        LinearLayout root = form(a);
        TextView header = text(a, "", 12.5f, true);
        root.addView(header);

        EditText noteEd = field(a, "Nouvelle note…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        noteEd.setMinLines(2);
        root.addView(noteEd);
        LinearLayout addBtns = row(a);
        Button addNote = pill(a, "📝 Note");
        Button addNpc = pill(a, "👤 PNJ");
        Button addPlace = pill(a, "📍 Lieu");
        Button addQuest = pill(a, "🎯 Quête");
        addBtns.addView(addNote, weight(a));
        addBtns.addView(addNpc, weight(a));
        addBtns.addView(addPlace, weight(a));
        addBtns.addView(addQuest, weight(a));
        root.addView(addBtns);
        root.addView(text(a, "PNJ / lieu / quête : « Nom — description ». Appui long sur un élément pour le supprimer.", 10.5f, false));

        LinearLayout content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content);

        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            header.setText("Séance " + nb.sessionNumber + (nb.sessionStart > 0 ? " (depuis le " + CampaignNotebook.formatDate(nb.sessionStart) + ")" : "")
                    + " • " + nb.activeQuests().size() + " quête(s) active(s)");
            content.removeAllViews();
            content.addView(text(a, "🎯 Quêtes", 13f, true));
            if (nb.quests.isEmpty()) content.addView(text(a, "—", 11.5f, false));
            for (CampaignNotebook.Quest q : new ArrayList<>(nb.quests)) {
                CheckBox cb = new CheckBox(a);
                cb.setText(q.title + (q.desc.isEmpty() ? "" : " — " + q.desc));
                cb.setChecked(q.done);
                cb.setOnCheckedChangeListener((v, c) -> {
                    q.done = c;
                    if (c) s.addLog("Quête terminée : " + q.title);
                    changed(onChanged);
                });
                cb.setOnLongClickListener(v -> {
                    nb.quests.remove(q);
                    changed(onChanged);
                    render[0].run();
                    return true;
                });
                content.addView(cb);
            }
            content.addView(text(a, "📌 PNJ & lieux épinglés", 13f, true));
            if (nb.pins.isEmpty()) content.addView(text(a, "—", 11.5f, false));
            for (CampaignNotebook.Pin p : new ArrayList<>(nb.pins)) {
                TextView tv = text(a, (CampaignNotebook.PIN_PLACE.equals(p.kind) ? "📍 " : "👤 ") + p.name + (p.desc.isEmpty() ? "" : " — " + p.desc), 12.5f, false);
                tv.setOnLongClickListener(v -> {
                    nb.pins.remove(p);
                    changed(onChanged);
                    render[0].run();
                    return true;
                });
                content.addView(tv);
            }
            content.addView(text(a, "🗒 Notes (" + nb.notes.size() + ")", 13f, true));
            if (nb.notes.isEmpty()) content.addView(text(a, "—", 11.5f, false));
            int shown = 0;
            for (CampaignNotebook.Note n : new ArrayList<>(nb.notes)) {
                if (shown++ >= 40) {
                    content.addView(text(a, "… notes plus anciennes dans le récapitulatif / l'export JSON", 10.5f, false));
                    break;
                }
                TextView tv = text(a, CampaignNotebook.formatDate(n.timestamp) + " — " + n.text, 12f, false);
                tv.setOnLongClickListener(v -> {
                    nb.notes.remove(n);
                    changed(onChanged);
                    render[0].run();
                    return true;
                });
                content.addView(tv);
            }
        };
        View.OnClickListener adder = v -> {
            String raw = noteEd.getText().toString().trim();
            if (raw.isEmpty()) {
                toast(a, "Saisissez un texte");
                return;
            }
            String[] parts = raw.split("\\s+[—–-]\\s+", 2);
            String title = parts[0].trim();
            String desc = parts.length > 1 ? parts[1].trim() : "";
            if (v == addNote) nb.addNote(raw, System.currentTimeMillis());
            else if (v == addNpc) nb.addPin(CampaignNotebook.PIN_NPC, title, desc);
            else if (v == addPlace) nb.addPin(CampaignNotebook.PIN_PLACE, title, desc);
            else nb.addQuest(title, desc);
            noteEd.setText("");
            changed(onChanged);
            render[0].run();
        };
        addNote.setOnClickListener(adder);
        addNpc.setOnClickListener(adder);
        addPlace.setOnClickListener(adder);
        addQuest.setOnClickListener(adder);
        render[0].run();

        AlertDialog d = new AlertDialog.Builder(a)
                .setTitle("📓 Carnet de session")
                .setView(scroll(a, root))
                .setPositiveButton("📤 Récapitulatif", null)
                .setNeutralButton("Nouvelle séance", null)
                .setNegativeButton("Fermer", null)
                .create();
        d.setOnShowListener(x -> {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v ->
                    shareText(a, "Récapitulatif séance " + nb.sessionNumber + " — " + s.name, nb.buildRecapMarkdown(s, System.currentTimeMillis())));
            d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                nb.startNewSession(System.currentTimeMillis());
                s.addLog("Début de la séance " + nb.sessionNumber);
                changed(onChanged);
                render[0].run();
                toast(a, "Séance " + nb.sessionNumber + " commencée");
            });
        });
        show(a, d);
    }

    static void shareText(Activity a, String subject, String body) {
        if (!alive(a)) return;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, subject);
        send.putExtra(Intent.EXTRA_TEXT, body);
        try {
            a.startActivity(Intent.createChooser(send, subject));
        } catch (android.content.ActivityNotFoundException e) {
            SessionDialogs.copyText(a, subject, body);
        }
    }

    /**
     * Mode lecture rapide : CA, PV, Perception passive, concentration, emplacements et ressources
     * en grand texte ; écran maintenu allumé (et affiché par-dessus l'écran verrouillé, API 27+).
     */
    public static void showQuickView(Activity a, CharacterSheet s) {
        if (!alive(a) || s == null) return;
        Dialog dlg = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        int p = R20UiFactory.dp(a, 20);
        root.setPadding(p, p, p, p);

        root.addView(big(a, s.name != null ? s.name : "Personnage", 22f, 0xFFFCA5A5));
        LinearLayout r1 = row(a);
        r1.addView(stat(a, "CA", String.valueOf(s.ac), Color.WHITE), weight(a));
        String hp = s.hpCurrent + "/" + s.hpMax + (s.hpTemp > 0 ? " +" + s.hpTemp : "");
        int hpColor = s.hpCurrent <= 0 ? 0xFFF87171 : s.hpCurrent * 2 <= s.hpMax ? 0xFFFBBF24 : 0xFF86EFAC;
        r1.addView(stat(a, "PV", hp, hpColor), weight(a));
        root.addView(r1);
        LinearLayout r2 = row(a);
        r2.addView(stat(a, "Perception passive", String.valueOf(s.getPassivePerception()), Color.WHITE), weight(a));
        r2.addView(stat(a, "Initiative", CharacterSheet.formatSigned(CharacterSheet.getAbilityMod(s.getAbility("dex"))), Color.WHITE), weight(a));
        root.addView(r2);
        root.addView(big(a, s.isConcentrating() ? "🧠 Concentration : " + s.concentrationSpell : "🧠 Aucune concentration", 18f,
                s.isConcentrating() ? 0xFFC4B5FD : 0xFFA1A1AA));
        if (s.hpCurrent <= 0) {
            root.addView(big(a, "💀 Mort : " + s.getDeathSuccessCount() + " succès / " + s.getDeathFailureCount() + " échec(s)", 18f, 0xFFF87171));
        }
        StringBuilder slots = new StringBuilder();
        for (int i = 0; i < 9; i++) {
            if (s.spellSlotsMax[i] <= 0) continue;
            slots.append(slots.length() > 0 ? "   " : "").append("N").append(i + 1).append(" ")
                    .append(Math.max(0, s.spellSlotsMax[i] - s.spellSlotsUsed[i])).append('/').append(s.spellSlotsMax[i]);
        }
        if (s.pactSlotsMax > 0) {
            slots.append(slots.length() > 0 ? "   " : "").append("Pacte N").append(s.pactSlotLevel).append(" ")
                    .append(Math.max(0, s.pactSlotsMax - s.pactSlotsUsed)).append('/').append(s.pactSlotsMax);
        }
        if (slots.length() > 0) {
            root.addView(big(a, "Emplacements restants", 14f, 0xFFA1A1AA));
            root.addView(big(a, slots.toString(), 20f, Color.WHITE));
        }
        StringBuilder res = new StringBuilder();
        for (CharacterSheet.ResourcePool rp : s.resources) {
            if (rp == null || rp.max <= 0) continue;
            res.append(res.length() > 0 ? "\n" : "").append(rp.label).append(" : ").append(rp.current).append('/').append(rp.max);
        }
        for (CharacterSheet.FeatureItem f : s.features) {
            if (f == null || f.usesMax <= 0) continue;
            res.append(res.length() > 0 ? "\n" : "").append(f.name).append(" : ").append(f.usesCurrent).append('/').append(f.usesMax);
        }
        if (res.length() > 0) {
            root.addView(big(a, "Ressources", 14f, 0xFFA1A1AA));
            root.addView(big(a, res.toString(), 18f, Color.WHITE));
        }
        if (!s.conditions.isEmpty()) {
            StringBuilder cs = new StringBuilder();
            for (String k : s.conditions) {
                RulesEngine.Condition c = RulesEngine.Condition.fromKey(k);
                cs.append(cs.length() > 0 ? ", " : "").append(c != null ? c.label : k);
            }
            root.addView(big(a, "⚠️ " + cs, 18f, 0xFFFBBF24));
        }
        root.addView(big(a, "Toucher pour fermer", 12f, 0xFF71717A));
        ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(Color.BLACK);
        sv.addView(root);
        root.setOnClickListener(v -> dlg.dismiss());
        dlg.setContentView(sv);
        if (dlg.getWindow() != null) {
            dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        boolean lockScreen = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1;
        if (lockScreen) a.setShowWhenLocked(true);
        dlg.setOnDismissListener(x -> {
            if (lockScreen && !a.isDestroyed()) a.setShowWhenLocked(false);
        });
        if (alive(a)) dlg.show();
    }

    private static TextView big(Context a, String s, float size, int color) {
        TextView tv = text(a, s, size, true);
        tv.setTextColor(color);
        tv.setPadding(0, R20UiFactory.dp(a, 6), 0, R20UiFactory.dp(a, 6));
        return tv;
    }

    private static View stat(Context a, String label, String value, int color) {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(0, R20UiFactory.dp(a, 8), 0, R20UiFactory.dp(a, 8));
        col.setBackground(R20UiFactory.roundedBox(a, 0xFF18181B, 0xFF3F3F46, 1, 10));
        TextView l = text(a, label, 13f, false);
        l.setTextColor(0xFFA1A1AA);
        l.setGravity(Gravity.CENTER);
        TextView v = text(a, value, 40f, true);
        v.setTextColor(color);
        v.setGravity(Gravity.CENTER);
        col.addView(l);
        col.addView(v);
        return col;
    }

    // ==========================================================================================
    // ERGONOMIE
    // ==========================================================================================

    /** Choix du profil d'affichage (appliqué par recreate()). */
    public static void showDisplayProfilePicker(Activity a, Runnable beforeRecreate) {
        if (!alive(a)) return;
        DisplayProfile current = DisplayProfile.load(a);
        DisplayProfile[] values = DisplayProfile.values();
        String[] labels = new String[values.length];
        for (int i = 0; i < values.length; i++) labels[i] = values[i].label;
        new AlertDialog.Builder(a)
                .setTitle("🎨 Profil d'affichage")
                .setSingleChoiceItems(labels, current.ordinal(), (d, which) -> {
                    d.dismiss();
                    DisplayProfile chosen = values[which];
                    if (chosen == current) return;
                    DisplayProfile.save(a, chosen);
                    if (beforeRecreate != null) beforeRecreate.run();
                    if (alive(a)) a.recreate();
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    /** Liste les instantanés (hors thread UI) puis propose d'en restaurer un. */
    public static void showBackups(Activity a, ExecutorService io, Consumer<String> onRestore) {
        if (!alive(a) || io == null) return;
        io.execute(() -> {
            List<BackupStore.Snapshot> snaps = BackupStore.list(a.getApplicationContext());
            main().post(() -> {
                if (!alive(a)) return;
                if (snaps.isEmpty()) {
                    new AlertDialog.Builder(a)
                            .setTitle("🗂 Sauvegardes automatiques")
                            .setMessage("Aucun instantané pour l'instant. Un instantané horodaté est pris avant chaque import "
                                    + "(PDF / JSON) et chaque restauration (" + BackupStore.MAX_SNAPSHOTS + " conservés).")
                            .setPositiveButton("OK", null)
                            .show();
                    return;
                }
                String[] labels = new String[snaps.size()];
                for (int i = 0; i < snaps.size(); i++) labels[i] = snaps.get(i).label();
                new AlertDialog.Builder(a)
                        .setTitle("🗂 Restaurer un instantané")
                        .setItems(labels, (d, which) -> confirmRestore(a, io, snaps.get(which), onRestore))
                        .setNegativeButton("Fermer", null)
                        .show();
            });
        });
    }

    private static void confirmRestore(Activity a, ExecutorService io, BackupStore.Snapshot snap, Consumer<String> onRestore) {
        if (!alive(a)) return;
        new AlertDialog.Builder(a)
                .setTitle("Restaurer ?")
                .setMessage("Toutes les fiches seront remplacées par l'instantané du " + snap.label()
                        + ".\nL'état actuel est d'abord sauvegardé dans un nouvel instantané.")
                .setPositiveButton("Restaurer", (d, w) -> io.execute(() -> {
                    String json;
                    try {
                        json = BackupStore.read(snap);
                    } catch (java.io.IOException e) {
                        json = null;
                    }
                    final String fJson = json;
                    main().post(() -> {
                        if (!alive(a)) return;
                        if (fJson == null || !BackupStore.isValidSheetsJson(fJson)) {
                            toast(a, "Instantané illisible");
                            return;
                        }
                        if (onRestore != null) onRestore.accept(fJson);
                    });
                }))
                .setNegativeButton("Annuler", null)
                .show();
    }

    public static final String HOMEBREW_PACK_TYPE = "vttvault-homebrew-pack";

    /** Construit le JSON d'un pack homebrew (pur, testable). */
    static String buildHomebrewPack(List<CompendiumRepository.Entry> entries) {
        JSONObject pack = new JSONObject();
        try {
            JSONArray arr = new JSONArray();
            for (CompendiumRepository.Entry e : entries) if (e != null) arr.put(CompendiumRepository.entryToJson(e));
            pack.put("type", HOMEBREW_PACK_TYPE).put("version", 1).put("exportedAt", System.currentTimeMillis()).put("entries", arr);
            return pack.toString(2);
        } catch (JSONException e) {
            return pack.toString();
        }
    }

    /** Lit un pack homebrew (objet {@code {type, entries}} ou simple tableau d'entrées). */
    static List<CompendiumRepository.Entry> parseHomebrewPack(String raw) throws JSONException {
        List<CompendiumRepository.Entry> out = new ArrayList<>();
        String t = raw != null ? raw.trim() : "";
        JSONArray arr;
        if (t.startsWith("[")) {
            arr = new JSONArray(t);
        } else {
            JSONObject o = new JSONObject(t);
            arr = o.optJSONArray("entries");
            if (arr == null) arr = o.optJSONArray("homebrew");
            if (arr == null) throw new JSONException("Pack homebrew sans « entries »");
        }
        for (int i = 0; i < arr.length(); i++) {
            CompendiumRepository.Entry e = CompendiumRepository.entryFromJson(arr.optJSONObject(i));
            if (e != null && !e.id.isEmpty()) out.add(e);
        }
        return out;
    }

    /** Exporte le pack homebrew (partage texte ou presse-papiers). */
    public static void exportHomebrewPack(Activity a, ExecutorService io) {
        if (!alive(a) || io == null) return;
        io.execute(() -> {
            List<CompendiumRepository.Entry> hb = CompendiumStore.loadHomebrew(a.getApplicationContext());
            String json = buildHomebrewPack(hb);
            main().post(() -> {
                if (!alive(a)) return;
                if (hb.isEmpty()) {
                    toast(a, "Aucune entrée homebrew à exporter");
                    return;
                }
                new AlertDialog.Builder(a)
                        .setTitle("📦 Pack homebrew (" + hb.size() + " entrée(s))")
                        .setMessage("Format JSON « " + HOMEBREW_PACK_TYPE + " », réimportable sur un autre appareil.")
                        .setPositiveButton("Partager", (d, w) -> shareText(a, "Pack homebrew D&D Sheet", json))
                        .setNeutralButton("Copier", (d, w) -> SessionDialogs.copyText(a, "Pack homebrew", json))
                        .setNegativeButton("Annuler", null)
                        .show();
            });
        });
    }

    /** Importe un pack homebrew collé (fusion par id), puis {@code onDone} sur le thread UI. */
    public static void showHomebrewImport(Activity a, ExecutorService io, Runnable onDone) {
        if (!alive(a) || io == null) return;
        LinearLayout root = form(a);
        root.addView(text(a, "Collez le JSON d'un pack homebrew (les entrées de même id sont remplacées).", 12f, false));
        EditText ed = field(a, "{ \"type\": \"" + HOMEBREW_PACK_TYPE + "\", \"entries\": [...] }",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        ed.setMinLines(4);
        ed.setMaxLines(10);
        root.addView(ed);
        new AlertDialog.Builder(a)
                .setTitle("📥 Importer un pack homebrew")
                .setView(root)
                .setPositiveButton("Importer", (d, w) -> {
                    String raw = ed.getText().toString();
                    Context app = a.getApplicationContext();
                    io.execute(() -> {
                        String msg;
                        try {
                            List<CompendiumRepository.Entry> entries = parseHomebrewPack(raw);
                            for (CompendiumRepository.Entry e : entries) CompendiumStore.saveHomebrew(app, e);
                            CompendiumStore.registerHomebrewSubclasses(app);
                            msg = entries.size() + " entrée(s) homebrew importée(s)";
                        } catch (JSONException | RuntimeException e) {
                            msg = "Pack invalide : " + e.getMessage();
                        }
                        final String fMsg = msg;
                        main().post(() -> {
                            toast(a, fMsg);
                            if (alive(a) && onDone != null) onDone.run();
                        });
                    });
                })
                .setNegativeButton("Annuler", null)
                .show();
    }
}
