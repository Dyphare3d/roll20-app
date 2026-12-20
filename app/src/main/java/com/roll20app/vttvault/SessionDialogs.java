package com.roll20app.vttvault;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Dialogues de partie en direct : repos court, dégâts / soins / concentration, conditions,
 * jets de sorts (avec surclassement), charges de capacités, revue d'import PDF, journal,
 * partage Markdown et état de l'app. Appels depuis le thread principal uniquement.
 */
public final class SessionDialogs {

    private SessionDialogs() {}

    static boolean alive(Activity a) {
        return a != null && !a.isFinishing() && !a.isDestroyed();
    }

    private static void changed(Runnable r) {
        if (r != null) r.run();
    }

    private static LinearLayout form(Activity a) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = R20UiFactory.dp(a, 18);
        l.setPadding(p, R20UiFactory.dp(a, 8), p, 0);
        return l;
    }

    private static TextView text(Activity a, String s, float size, boolean bold) {
        TextView tv = new TextView(a);
        tv.setText(s);
        tv.setTextSize(size);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, R20UiFactory.dp(a, 4), 0, R20UiFactory.dp(a, 4));
        return tv;
    }

    private static EditText numberField(Activity a, String hint) {
        EditText ed = new EditText(a);
        ed.setHint(hint);
        ed.setInputType(InputType.TYPE_CLASS_NUMBER);
        return ed;
    }

    private static int parsePositive(EditText ed) {
        try {
            return Math.max(0, Integer.parseInt(ed.getText().toString().trim()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static int saveModifier(CharacterSheet s, String ability) {
        int mod = CharacterSheet.getAbilityMod(s.getAbility(ability));
        boolean prof = Boolean.TRUE.equals(s.saveProfs.get(ability));
        return mod + (prof ? CharacterSheet.getProficiencyBonus(s.getTotalLevel()) : 0);
    }

    // ------------------------------------------------------------------------------------------
    // Repos court
    // ------------------------------------------------------------------------------------------

    public static void showShortRest(Activity a, CharacterSheet s, DiceTrayDialog tray, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        LinearLayout root = form(a);
        TextView status = text(a, "", 13f, true);
        root.addView(status);
        root.addView(text(a, "Dépensez des dés de vie (jet réel + mod. CON). À la fin du repos, les capacités "
                + "« repos court » et la magie de pacte sont rechargées.", 12f, false));

        final int[] spent = {0};
        final int[] healed = {0};
        Runnable refresh = () -> status.setText("PV " + s.hpCurrent + " / " + s.hpMax
                + " • Dés de vie " + s.getAvailableHitDice() + " / " + s.getTotalHitDice()
                + (spent[0] > 0 ? "\n" + spent[0] + " dé(s) dépensé(s), +" + healed[0] + " PV" : ""));
        refresh.run();

        Map<Integer, Integer> pool = RulesEngine.parseHitDicePool(s.hitDiceTotal);
        if (pool.isEmpty()) {
            pool = new LinkedHashMap<>();
            pool.put(RulesEngine.largestHitDie(s.hitDiceTotal, 8), s.getTotalHitDice());
        }
        int conMod = CharacterSheet.getAbilityMod(s.getAbility("con"));
        for (Integer sides : pool.keySet()) {
            Button b = R20UiFactory.createPillButton(a, "🎲 Dépenser 1 d" + sides + " (" + CharacterSheet.formatSigned(conMod) + " CON)",
                    R20UiFactory.COLOR_R20_RED_TINT, Parchment.ACCENT_INK, Parchment.ACCENT_SOFT);
            b.setOnClickListener(v -> {
                if (s.getAvailableHitDice() <= 0) {
                    Toast.makeText(a, "Plus aucun dé de vie disponible", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (s.hpCurrent >= s.hpMax) {
                    Toast.makeText(a, "PV déjà au maximum", Toast.LENGTH_SHORT).show();
                    return;
                }
                int roll = tray != null ? tray.rollSilently(sides) : 1 + (int) (Math.random() * sides);
                int heal = RulesEngine.shortRestHeal(roll, conMod);
                int gained = s.spendHitDie(roll);
                if (gained < 0) return;
                spent[0]++;
                healed[0] += gained;
                if (tray != null) {
                    tray.record("Dé de vie d" + sides + " : " + roll + " " + CharacterSheet.formatSigned(conMod) + " = " + heal + " PV");
                }
                refresh.run();
                changed(onChanged);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = R20UiFactory.dp(a, 6);
            root.addView(b, lp);
        }

        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle("☕ Repos court")
                .setView(root)
                .setCancelable(false)
                .setPositiveButton("Terminer le repos court", (d, w) -> {
                    int recharged = s.finishShortRest();
                    String summary = "Repos court : " + spent[0] + " dé(s) de vie dépensé(s), +" + healed[0] + " PV, "
                            + recharged + " capacité(s) rechargée(s)" + (s.pactSlotsMax > 0 ? ", magie de pacte restaurée" : "");
                    s.addLog(summary);
                    if (alive(a)) Toast.makeText(a, summary, Toast.LENGTH_LONG).show();
                    changed(onChanged);
                })
                .create();
        if (alive(a)) dialog.show();
    }

    // ------------------------------------------------------------------------------------------
    // Dégâts, soins, concentration
    // ------------------------------------------------------------------------------------------

    public static void showDamageDialog(Activity a, CharacterSheet s, DiceTrayDialog tray, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        LinearLayout root = form(a);
        root.addView(text(a, "PV " + s.hpCurrent + "/" + s.hpMax + (s.hpTemp > 0 ? " • " + s.hpTemp + " PV temporaires (absorbés en premier)" : ""), 12.5f, false));
        EditText ed = numberField(a, "Dégâts subis");
        root.addView(ed);
        new AlertDialog.Builder(a)
                .setTitle("💥 Subir des dégâts")
                .setView(root)
                .setPositiveButton("Appliquer", (d, w) -> {
                    int dmg = parsePositive(ed);
                    if (dmg <= 0) return;
                    applyDamage(a, s, dmg, tray, onChanged);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    /** Applique des dégâts (PV temporaires d'abord) et propose le JS de concentration si besoin. */
    public static void applyDamage(Activity a, CharacterSheet s, int dmg, DiceTrayDialog tray, Runnable onChanged) {
        if (s == null || dmg <= 0) return;
        int[] r = RulesEngine.applyDamage(s.hpCurrent, s.hpTemp, dmg);
        s.hpCurrent = r[0];
        s.hpTemp = r[1];
        s.addLog("Dégâts : " + dmg + (r[2] > 0 ? " (" + r[2] + " absorbés par les PV temporaires)" : "")
                + " → PV " + s.hpCurrent + "/" + s.hpMax);
        boolean concentrating = s.concentrationSpell != null && !s.concentrationSpell.isEmpty();
        if (s.hpCurrent == 0) {
            if (concentrating) {
                s.addLog("Concentration perdue (" + s.concentrationSpell + ") : 0 PV");
                s.concentrationSpell = "";
            }
            if (alive(a)) Toast.makeText(a, "0 PV : inconscient, jets contre la mort !", Toast.LENGTH_LONG).show();
            changed(onChanged);
            return;
        }
        changed(onChanged);
        if (concentrating) promptConcentrationSave(a, s, dmg, tray, onChanged);
    }

    public static void promptConcentrationSave(Activity a, CharacterSheet s, int damage, DiceTrayDialog tray, Runnable onChanged) {
        if (!alive(a) || s == null || s.concentrationSpell == null || s.concentrationSpell.isEmpty()) return;
        int dc = RulesEngine.concentrationDc(damage);
        int mod = saveModifier(s, "con");
        new AlertDialog.Builder(a)
                .setTitle("🧠 Concentration : " + s.concentrationSpell)
                .setMessage(damage + " dégâts subis. Jet de sauvegarde de Constitution DD " + dc
                        + " (max(10, dégâts / 2)), modificateur " + CharacterSheet.formatSigned(mod) + ".")
                .setPositiveButton("🎲 JDS Constitution (DD " + dc + ")", (d, w) -> {
                    if (tray == null) return;
                    RulesEngine.RollAdjust adj = RulesEngine.conditionAdjust(s.conditions, RulesEngine.RollKind.SAVE, "con");
                    DiceTrayDialog.RollResult res = tray.rollD20("JS Concentration (DD " + dc + ")", mod, adj);
                    boolean success = s.resolveConcentrationSave(res.total, res.autoFail, dc);
                    if (alive(a)) {
                        Toast.makeText(a, success ? "Concentration maintenue" : "Concentration perdue", Toast.LENGTH_SHORT).show();
                    }
                    changed(onChanged);
                })
                .setNeutralButton("✋ Briser la concentration", (d, w) -> {
                    s.breakConcentration("arrêt volontaire");
                    changed(onChanged);
                })
                .setNegativeButton("Ignorer", null)
                .show();
    }

    public static void showHealDialog(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        LinearLayout root = form(a);
        root.addView(text(a, "PV " + s.hpCurrent + "/" + s.hpMax + " (les soins ne rendent pas de PV temporaires)", 12.5f, false));
        EditText ed = numberField(a, "PV soignés");
        root.addView(ed);
        new AlertDialog.Builder(a)
                .setTitle("💚 Soins")
                .setView(root)
                .setPositiveButton("Appliquer", (d, w) -> {
                    int heal = parsePositive(ed);
                    if (heal <= 0) return;
                    int before = s.hpCurrent;
                    s.hpCurrent = RulesEngine.applyHealing(s.hpCurrent, s.hpMax, heal);
                    if (before == 0 && s.hpCurrent > 0) {
                        java.util.Arrays.fill(s.deathSuccess, false);
                        java.util.Arrays.fill(s.deathFail, false);
                    }
                    s.addLog("Soins : +" + (s.hpCurrent - before) + " → PV " + s.hpCurrent + "/" + s.hpMax);
                    changed(onChanged);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    public static void showSetConcentration(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        List<String> names = new ArrayList<>();
        for (CharacterSheet.SpellItem sp : s.spells) {
            if (sp != null && sp.name != null && !sp.name.trim().isEmpty() && !names.contains(sp.name.trim())) {
                names.add(sp.name.trim());
            }
        }
        names.add("✕ Mettre fin à la concentration");
        String[] items = names.toArray(new String[0]);
        new AlertDialog.Builder(a)
                .setTitle("🧠 Sort concentré")
                .setItems(items, (d, which) -> {
                    String previous = s.concentrationSpell != null ? s.concentrationSpell : "";
                    if (which == items.length - 1) {
                        if (!previous.isEmpty()) s.addLog("Fin de concentration (" + previous + ")");
                        s.concentrationSpell = "";
                    } else {
                        s.concentrationSpell = items[which];
                        s.addLog("Concentration : " + items[which] + (previous.isEmpty() ? "" : " (remplace " + previous + ")"));
                    }
                    changed(onChanged);
                })
                .show();
    }

    // ------------------------------------------------------------------------------------------
    // Conditions
    // ------------------------------------------------------------------------------------------

    public static void showConditionsPicker(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        RulesEngine.Condition[] all = RulesEngine.Condition.values();
        String[] labels = new String[all.length];
        boolean[] checked = new boolean[all.length];
        for (int i = 0; i < all.length; i++) {
            labels[i] = all[i].label + " — " + all[i].reminder;
            checked[i] = s.hasCondition(all[i].name());
        }
        new AlertDialog.Builder(a)
                .setTitle("⚠️ Conditions")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Appliquer", (d, w) -> {
                    List<String> added = new ArrayList<>();
                    List<String> removed = new ArrayList<>();
                    for (int i = 0; i < all.length; i++) {
                        boolean had = s.hasCondition(all[i].name());
                        if (checked[i] && !had) added.add(all[i].label);
                        if (!checked[i] && had) removed.add(all[i].label);
                    }
                    s.conditions.clear();
                    for (int i = 0; i < all.length; i++) if (checked[i]) s.conditions.add(all[i].name());
                    if (!added.isEmpty()) s.addLog("Conditions + " + String.join(", ", added));
                    if (!removed.isEmpty()) s.addLog("Conditions − " + String.join(", ", removed));
                    changed(onChanged);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    public static void showConditionReminder(Activity a, RulesEngine.Condition c) {
        if (!alive(a) || c == null) return;
        new AlertDialog.Builder(a).setTitle(c.label).setMessage(c.reminder).setPositiveButton("OK", null).show();
    }

    // ------------------------------------------------------------------------------------------
    // Jets de sorts
    // ------------------------------------------------------------------------------------------

    public static void showSpellRoll(Activity a, CharacterSheet s, CharacterSheet.SpellItem sp, DiceTrayDialog tray, Runnable onChanged) {
        if (!alive(a) || s == null || sp == null || tray == null) return;
        String notes = ((sp.school != null ? sp.school : "") + " " + (sp.notes != null ? sp.notes : "")).trim();
        RulesEngine.DiceSpec base = RulesEngine.parseFirstDice(notes);
        int spellLevel = Math.max(0, Math.min(9, sp.level));
        int charLevel = s.getTotalLevel();
        String name = sp.name != null && !sp.name.trim().isEmpty() ? sp.name.trim() : "Sort";

        LinearLayout root = form(a);
        root.addView(text(a, base != null
                ? "Dés détectés dans les notes : " + base + (spellLevel == 0 ? " (mis à l'échelle du niveau " + charLevel + ")" : "")
                : "Aucun jet de dés trouvé dans les notes du sort (ex. « 8d6 feu »).", 12.5f, false));
        SpellCasting.Components comp = SpellCasting.componentsOf(sp);
        if (!comp.isEmpty()) {
            TextView ct = text(a, "Composantes : " + comp.badge() + (comp.costGp > 0 ? " — focaliseur insuffisant" : ""), 11.5f, comp.costGp > 0);
            if (comp.costGp > 0) ct.setTextColor(Parchment.GOLD_INK);
            ct.setOnClickListener(v -> ExtensionDialogs.showComponentsInfo(a, sp));
            root.addView(ct);
        }

        List<SpellCasting.SlotOption> options = SpellCasting.slotOptions(s, spellLevel);
        Spinner spinner = null;
        CheckBox cbSpend = null;
        CheckBox cbRitual = null;
        TextView upcast = null;
        if (!s.isSpellUsable(sp)) {
            TextView np = text(a, "⚠️ Sort non préparé aujourd'hui : préparez-le (repos long) avant de le lancer.", 11.5f, true);
            np.setTextColor(Parchment.GOLD_INK);
            root.addView(np);
        } else if (sp.alwaysPrepared) {
            root.addView(text(a, "Toujours préparé (" + sp.getSourceSubclass() + ") — un emplacement reste nécessaire.", 11f, false));
        }
        if (spellLevel >= 1) {
            if (options.isEmpty()) {
                TextView none = text(a, "⛔ Aucun emplacement de niveau " + spellLevel + "+ (ni de pacte) : ce sort ne peut pas "
                        + "être lancé avec un emplacement. Un sort de sous-classe préparé n'accorde pas d'emplacement.", 11.5f, true);
                none.setTextColor(Parchment.ACCENT);
                root.addView(none);
            }
            List<String> labels = new ArrayList<>();
            for (SpellCasting.SlotOption o : options) labels.add(o.label());
            spinner = new Spinner(a);
            spinner.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, labels));
            if (!options.isEmpty()) spinner.setSelection(SpellCasting.firstAvailable(options));
            root.addView(text(a, "Niveau de lancement (surclassement)", 11.5f, true));
            root.addView(spinner);
            upcast = text(a, "", 11f, false);
            upcast.setTextColor(Parchment.INFO_INK);
            root.addView(upcast);
            cbSpend = new CheckBox(a);
            cbSpend.setText("Dépenser l'emplacement");
            cbSpend.setChecked(!options.isEmpty());
            cbSpend.setEnabled(!options.isEmpty());
            root.addView(cbSpend);
            if (SpellCasting.canCastAsRitual(s, sp)) {
                cbRitual = new CheckBox(a);
                cbRitual.setText("🕯 Lancer en rituel (+10 min, sans emplacement)");
                root.addView(cbRitual);
                final CheckBox fSpendR = cbSpend;
                final Spinner fSpinR = spinner;
                cbRitual.setOnCheckedChangeListener((v, c) -> {
                    if (fSpendR != null) fSpendR.setEnabled(!c && !options.isEmpty());
                    if (fSpinR != null) fSpinR.setEnabled(!c);
                });
            }
            final TextView fUp = upcast;
            spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override
                public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                    if (position < 0 || position >= options.size()) return;
                    String r = SpellCasting.upcastReminder(sp, options.get(position).level, charLevel);
                    fUp.setText(r);
                    fUp.setVisibility(r.isEmpty() ? View.GONE : View.VISIBLE);
                }

                @Override
                public void onNothingSelected(android.widget.AdapterView<?> parent) {}
            });
            upcast.setVisibility(View.GONE);
        }
        CheckBox cbConc = new CheckBox(a);
        cbConc.setText("Se concentrer sur ce sort");
        cbConc.setChecked(sp.isConcentration());
        root.addView(cbConc);

        final Spinner fSpinner = spinner;
        final CheckBox fSpend = cbSpend;
        final CheckBox fRitual = cbRitual;
        // Dépense l'emplacement choisi ; retourne {niveau effectif, pacte ? 1 : 0} ou null si refusé.
        java.util.function.Supplier<int[]> cast = () -> {
            if (spellLevel == 0) return new int[]{0, 0};
            if (fRitual != null && fRitual.isChecked()) {
                s.addLog("Lance " + name + " en rituel (+10 min, sans emplacement)");
                return new int[]{spellLevel, 0};
            }
            int idx = fSpinner != null ? Math.max(0, fSpinner.getSelectedItemPosition()) : -1;
            SpellCasting.SlotOption opt = idx >= 0 && idx < options.size() ? options.get(idx) : null;
            int lvl = opt != null ? opt.level : spellLevel;
            boolean pact = opt != null && opt.pact;
            if (fSpend != null && fSpend.isChecked() && opt != null) {
                int effective = SpellCasting.consumeSpellSlot(s, spellLevel, opt.level, opt.pact);
                if (effective < 0) {
                    if (alive(a)) Toast.makeText(a, pact ? "Plus d'emplacement de pacte disponible"
                            : "Plus d'emplacement de niveau " + lvl + " disponible", Toast.LENGTH_SHORT).show();
                    return null;
                }
                lvl = effective;
            }
            s.addLog("Lance " + name + " (emplacement niv. " + lvl + (pact ? ", pacte" : "") + ")"
                    + (comp.consumed && comp.costGp > 0 ? " — composante de " + comp.costGp + " po consommée" : ""));
            return new int[]{lvl, pact ? 1 : 0};
        };
        ScrollView sv = new ScrollView(a);
        sv.addView(root);
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle("✨ " + name + (spellLevel == 0 ? " (tour de magie)" : " (niv. " + spellLevel + ")"))
                .setView(sv)
                .setNeutralButton("🎯 Attaque", (d, w) -> {
                    int[] res = cast.get();
                    if (res == null) return;
                    int mod = spellAttackBonus(s);
                    RulesEngine.RollAdjust adj = RulesEngine.conditionAdjust(s.conditions, RulesEngine.RollKind.ATTACK, null);
                    tray.rollD20("Jet d'attaque — " + name, mod, adj);
                    applyConcentration(s, cbConc.isChecked(), name);
                    changed(onChanged);
                })
                .setNegativeButton("Fermer", null);
        b.setPositiveButton(base != null ? "🎲 Lancer + dés" : "✨ Lancer", (d, w) -> {
            int[] res = cast.get();
            if (res == null) return;
            if (base != null) {
                int slot = spellLevel >= 1 ? res[0] : 0;
                RulesEngine.DiceSpec dice = RulesEngine.scaleSpellDice(base, spellLevel, Math.max(spellLevel, slot), charLevel);
                tray.rollDice("Sort — " + name + (spellLevel >= 1 ? " (niv. " + slot + (res[1] == 1 ? ", pacte" : "") + ")" : ""),
                        dice.count, dice.sides, dice.bonus);
            } else if (alive(a)) {
                Toast.makeText(a, "✨ " + name + " lancé" + (spellLevel >= 1 ? " (niv. " + res[0] + ")" : ""), Toast.LENGTH_SHORT).show();
            }
            applyConcentration(s, cbConc.isChecked(), name);
            changed(onChanged);
        });
        b.show();
    }

    private static void applyConcentration(CharacterSheet s, boolean concentrate, String name) {
        if (!concentrate || name.equals(s.concentrationSpell)) return;
        String previous = s.concentrationSpell != null ? s.concentrationSpell : "";
        s.concentrationSpell = name;
        s.addLog("Concentration : " + name + (previous.isEmpty() ? "" : " (remplace " + previous + ")"));
    }

    static int spellAttackBonus(CharacterSheet s) {
        int prof = CharacterSheet.getProficiencyBonus(s.getTotalLevel());
        if (s.spellAbility == null || "none".equals(s.spellAbility)) return prof;
        return prof + CharacterSheet.getAbilityMod(s.getAbility(s.spellAbility));
    }

    // ------------------------------------------------------------------------------------------
    // Charges de capacités
    // ------------------------------------------------------------------------------------------

    public static void showFeatureChargesEditor(Activity a, CharacterSheet.FeatureItem f, Runnable onChanged) {
        if (!alive(a) || f == null) return;
        LinearLayout root = form(a);
        EditText edMax = numberField(a, "Charges maximum (0 = aucune)");
        edMax.setText(String.valueOf(f.usesMax));
        root.addView(text(a, "Charges maximum", 12f, true));
        root.addView(edMax);
        EditText edCur = numberField(a, "Charges restantes");
        edCur.setText(String.valueOf(f.usesCurrent));
        root.addView(text(a, "Charges restantes", 12f, true));
        root.addView(edCur);
        Spinner sp = new Spinner(a);
        String[] labels = {"Aucune recharge automatique", "Repos court (et long)", "Repos long"};
        sp.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, labels));
        sp.setSelection(CharacterSheet.FeatureItem.RECHARGE_SHORT.equals(f.recharge) ? 1
                : CharacterSheet.FeatureItem.RECHARGE_LONG.equals(f.recharge) ? 2 : 0);
        root.addView(text(a, "Recharge", 12f, true));
        root.addView(sp);
        new AlertDialog.Builder(a)
                .setTitle("⚙ Charges : " + (f.name != null ? f.name : ""))
                .setView(root)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    int max = Math.max(0, Math.min(99, parsePositive(edMax)));
                    int cur = parsePositive(edCur);
                    f.usesMax = max;
                    f.usesCurrent = Math.max(0, Math.min(max, cur < 0 ? max : cur));
                    int pos = sp.getSelectedItemPosition();
                    f.recharge = pos == 1 ? CharacterSheet.FeatureItem.RECHARGE_SHORT
                            : pos == 2 ? CharacterSheet.FeatureItem.RECHARGE_LONG : "";
                    changed(onChanged);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    // ------------------------------------------------------------------------------------------
    // Revue d'import PDF
    // ------------------------------------------------------------------------------------------

    /**
     * Modale de revue après un import PDF : points à vérifier (faible confiance / manquants) et
     * choix des sorts, capacités et objets à ajouter au Compendium.
     */
    public static void showImportReview(Activity a, PdfCharacterImporter.ImportResult res, CompendiumTabView compendium) {
        showImportReview(a, res, compendium, null);
    }

    /**
     * Revue de l'import PDF : avertissements, puis pour chaque élément détecté le choix « garder sur la
     * fiche » et « ajouter au Compendium ». {@code onSheetChanged} est appelé si la fiche est modifiée.
     */
    public static void showImportReview(Activity a, PdfCharacterImporter.ImportResult res, CompendiumTabView compendium,
                                        Runnable onSheetChanged) {
        if (!alive(a) || res == null || res.sheet == null) return;
        CharacterSheet sheet = res.sheet;
        LinearLayout root = form(a);

        root.addView(text(a, "Points à vérifier (" + res.warnings.size() + ")", 13f, true));
        if (res.warnings.isEmpty()) {
            root.addView(text(a, "Aucun champ manquant ni douteux détecté.", 12f, false));
        } else {
            StringBuilder w = new StringBuilder();
            for (String s : res.warnings) w.append("• ").append(s).append('\n');
            TextView tw = text(a, w.toString().trim(), 12f, false);
            tw.setTextColor(Parchment.GOLD_INK);
            root.addView(tw);
        }

        List<CheckBox> spellBoxes = new ArrayList<>();
        List<CheckBox> featBoxes = new ArrayList<>();
        List<CheckBox> eqBoxes = new ArrayList<>();
        List<CheckBox> spellKeep = new ArrayList<>();
        List<CheckBox> featKeep = new ArrayList<>();
        List<CheckBox> eqKeep = new ArrayList<>();
        root.addView(text(a, "Éléments détectés : « Fiche » = garder sur le personnage, « Compendium » = ajouter "
                + "à la bibliothèque hors joueur.", 11.5f, false));
        if (!sheet.spells.isEmpty()) {
            root.addView(text(a, "Sorts (" + sheet.spells.size() + ")", 13f, true));
            for (CharacterSheet.SpellItem sp : sheet.spells) {
                reviewRow(a, root, (sp.level == 0 ? "Tour" : "Niv." + sp.level) + " — " + sp.name, spellKeep, spellBoxes);
            }
        }
        if (!sheet.features.isEmpty()) {
            root.addView(text(a, "Capacités (" + sheet.features.size() + ")", 13f, true));
            for (CharacterSheet.FeatureItem f : sheet.features) reviewRow(a, root, f.name, featKeep, featBoxes);
        }
        if (!sheet.equipment.isEmpty()) {
            root.addView(text(a, "Équipement (" + sheet.equipment.size() + ")", 13f, true));
            for (CharacterSheet.EquipmentItem e : sheet.equipment) reviewRow(a, root, e.name + " (x" + e.qty + ")", eqKeep, eqBoxes);
        }
        boolean hasItems = !spellBoxes.isEmpty() || !featBoxes.isEmpty() || !eqBoxes.isEmpty();

        ScrollView scroll = new ScrollView(a);
        scroll.addView(root);
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle("Revue de l'import : « " + sheet.name + " »")
                .setView(scroll)
                .setNegativeButton(hasItems ? "Tout garder sur la fiche" : "Fermer", null);
        if (hasItems) {
            b.setPositiveButton("Appliquer la sélection", (d, w) -> {
                int toCompendium = 0;
                if (compendium != null) {
                    CharacterSheet selection = new CharacterSheet("review_" + System.currentTimeMillis());
                    selection.name = sheet.name;
                    for (int i = 0; i < spellBoxes.size(); i++) if (spellBoxes.get(i).isChecked()) selection.spells.add(sheet.spells.get(i));
                    for (int i = 0; i < featBoxes.size(); i++) if (featBoxes.get(i).isChecked()) selection.features.add(sheet.features.get(i));
                    for (int i = 0; i < eqBoxes.size(); i++) if (eqBoxes.get(i).isChecked()) selection.equipment.add(sheet.equipment.get(i));
                    toCompendium = selection.spells.size() + selection.features.size() + selection.equipment.size();
                    if (toCompendium > 0) compendium.appendFromCharacterSheet(selection);
                }
                int removed = 0;
                for (int i = spellKeep.size() - 1; i >= 0; i--) if (!spellKeep.get(i).isChecked()) { sheet.spells.remove(i); removed++; }
                for (int i = featKeep.size() - 1; i >= 0; i--) if (!featKeep.get(i).isChecked()) { sheet.features.remove(i); removed++; }
                for (int i = eqKeep.size() - 1; i >= 0; i--) if (!eqKeep.get(i).isChecked()) { sheet.equipment.remove(i); removed++; }
                if (removed > 0) {
                    sheet.addLog("Revue d'import : " + removed + " élément(s) retiré(s) de la fiche");
                    changed(onSheetChanged);
                }
                Toast.makeText(a, toCompendium + " élément(s) ajouté(s) au Compendium, " + removed
                        + " retiré(s) de la fiche", Toast.LENGTH_SHORT).show();
            });
        }
        b.show();
    }

    /** Ligne de revue : libellé + cases « Fiche » (garder) et « Compendium » (ajouter), cochées par défaut. */
    private static void reviewRow(Activity a, LinearLayout root, String label, List<CheckBox> keep, List<CheckBox> toCompendium) {
        root.addView(text(a, label, 12f, false));
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        CheckBox k = new CheckBox(a);
        k.setText("Fiche");
        k.setChecked(true);
        CheckBox c = new CheckBox(a);
        c.setText("Compendium");
        c.setChecked(true);
        row.addView(k);
        row.addView(c);
        root.addView(row);
        keep.add(k);
        toCompendium.add(c);
    }

    // ------------------------------------------------------------------------------------------
    // Journal, partage, état de l'app
    // ------------------------------------------------------------------------------------------


    /**
     * Choix / correction des sous-classes (une par classe). Une sous-classe verrouillée n'est
     * remplacée qu'après un avertissement explicite ; les capacités déjà présentes sont conservées.
     */
    public static void showSubclassEditor(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        if (s.classLevels.isEmpty()) {
            Toast.makeText(a, "Aucune classe sur la fiche.", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout root = form(a);
        root.addView(text(a, "Une seule sous-classe par classe ; les sous-classes de classes différentes se cumulent. "
                + "Palier officiel : niv. 1 Clerc / Ensorceleur / Occultiste, niv. 2 Druide / Magicien, niv. 3 les autres.", 11.5f, false));
        final List<CharacterSheet.ClassLevelEntry> entries = new ArrayList<>(s.classLevels);
        final List<Spinner> spinners = new ArrayList<>();
        final List<List<String>> names = new ArrayList<>();
        for (CharacterSheet.ClassLevelEntry e : entries) {
            int unlock = Dnd5eCompendium.getSubclassUnlockLevel(e.className);
            String header = e.className + " niv. " + e.level + (e.subclassLocked ? "  🔒 verrouillée" : "")
                    + " — déblocage niv. " + unlock
                    + (Dnd5eCompendium.isOfficialClass(e.className) ? "" : " (homebrew / non-SRD)");
            root.addView(text(a, header, 12.5f, true));
            List<String> opts = new ArrayList<>();
            opts.add("");
            List<String> labels = new ArrayList<>();
            labels.add("Aucune");
            int sel = 0;
            for (Dnd5eCompendium.SubclassDefinition d : Dnd5eCompendium.getSubclassesForClass(e.className)) {
                opts.add(d.name);
                labels.add(d.name + (d.isSrd() ? "" : " (" + d.source + ")"));
                if (e.hasSubclass() && d.matches(e.subclassName)) sel = opts.size() - 1;
            }
            if (e.hasSubclass() && sel == 0) {
                opts.add(e.subclassName.trim());
                labels.add(e.subclassName.trim() + " (hors compendium)");
                sel = opts.size() - 1;
            }
            Spinner sp = new Spinner(a);
            sp.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, labels));
            sp.setSelection(sel);
            boolean reachable = e.level >= unlock || e.hasSubclass();
            sp.setEnabled(reachable);
            root.addView(sp);
            if (!reachable) root.addView(text(a, "Pas encore débloquée (niveau " + unlock + " de " + e.className + ").", 11f, false));
            spinners.add(sp);
            names.add(opts);
        }
        ScrollView scroll = new ScrollView(a);
        scroll.addView(root);
        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle("🧬 Sous-classes")
                .setView(scroll)
                .setPositiveButton("Enregistrer", null)
                .setNegativeButton("Annuler", null)
                .create();
        dialog.setOnShowListener(di -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            final List<CharacterSheet.ClassLevelEntry> changedEntries = new ArrayList<>();
            final List<String> newNames = new ArrayList<>();
            boolean touchesLocked = false;
            for (int i = 0; i < entries.size(); i++) {
                CharacterSheet.ClassLevelEntry e = entries.get(i);
                int pos = Math.max(0, spinners.get(i).getSelectedItemPosition());
                String chosen = names.get(i).get(pos);
                String current = e.hasSubclass() ? e.subclassName.trim() : "";
                if (CompendiumRepository.fold(chosen).equals(CompendiumRepository.fold(current))) continue;
                changedEntries.add(e);
                newNames.add(chosen);
                if (e.subclassLocked) touchesLocked = true;
            }
            if (changedEntries.isEmpty()) {
                dialog.dismiss();
                return;
            }
            Runnable apply = () -> {
                for (int i = 0; i < changedEntries.size(); i++) {
                    CharacterSheet.ClassLevelEntry e = changedEntries.get(i);
                    String previous = e.hasSubclass() ? e.subclassName.trim() : "";
                    if (!s.chooseSubclass(e.className, newNames.get(i), true)) continue;
                    if (e.hasSubclass()) {
                        s.addSubclassFeatures(e, Dnd5eCompendium.getSubclassUnlockLevel(e.className), e.level);
                        s.addSubclassBonusSpells(e);
                        s.addSubclassProficiencies(e);
                    }
                    s.addLog("Sous-classe " + (previous.isEmpty() ? "choisie" : "corrigée") + " (" + e.className + ") : "
                            + (previous.isEmpty() ? "" : previous + " → ") + (e.hasSubclass() ? e.subclassName : "aucune"));
                }
                dialog.dismiss();
                changed(onChanged);
            };
            if (!touchesLocked) {
                apply.run();
                return;
            }
            new AlertDialog.Builder(a)
                    .setTitle("Modifier une sous-classe verrouillée ?")
                    .setMessage("Une sous-classe validée à son palier va être remplacée. C'est une correction de fiche : "
                            + "les capacités, sorts et maîtrises déjà ajoutés ne seront pas retirés automatiquement.")
                    .setPositiveButton("Corriger", (d2, w2) -> apply.run())
                    .setNegativeButton("Annuler", null)
                    .show();
        }));
        dialog.show();
    }


    // ------------------------------------------------------------------------------------------
    // PV temporaires, ressources, sorts préparés
    // ------------------------------------------------------------------------------------------

    public static void showTempHpDialog(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        LinearLayout root = form(a);
        root.addView(text(a, "PV temporaires actuels : " + s.hpTemp + ". Ils ne se cumulent pas : la valeur la plus "
                + "élevée est conservée. Ils absorbent les dégâts en premier.", 12f, false));
        EditText ed = numberField(a, "PV temporaires gagnés");
        root.addView(ed);
        new AlertDialog.Builder(a)
                .setTitle("🛡 PV temporaires")
                .setView(root)
                .setPositiveButton("Appliquer", (d, w) -> {
                    int gain = parsePositive(ed);
                    int before = s.hpTemp;
                    s.gainTempHp(gain);
                    if (s.hpTemp == before && gain > 0) {
                        Toast.makeText(a, "Non cumulatif : " + before + " PV temporaires conservés", Toast.LENGTH_SHORT).show();
                    } else if (s.hpTemp != before) {
                        s.addLog("PV temporaires : " + before + " → " + s.hpTemp);
                    }
                    changed(onChanged);
                })
                .setNeutralButton("Retirer", (d, w) -> {
                    s.hpTemp = 0;
                    changed(onChanged);
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    /** Création (pool == null) ou modification d'une ressource. */
    public static void showResourceEditor(Activity a, CharacterSheet s, CharacterSheet.ResourcePool pool, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        LinearLayout root = form(a);
        EditText edLabel = new EditText(a);
        edLabel.setHint("Nom (ex. Chance, Points de discipline)");
        edLabel.setText(pool != null ? pool.label : "");
        edLabel.setEnabled(pool == null || !pool.autoManaged);
        root.addView(edLabel);
        EditText edMax = numberField(a, "Maximum");
        edMax.setText(pool != null ? String.valueOf(pool.max) : "");
        edMax.setEnabled(pool == null || !pool.autoManaged);
        root.addView(edMax);
        EditText edCur = numberField(a, "Actuel");
        edCur.setText(pool != null ? String.valueOf(pool.current) : "");
        root.addView(edCur);
        final String[] resets = {CharacterSheet.ResourcePool.SHORT_REST, CharacterSheet.ResourcePool.LONG_REST,
                CharacterSheet.ResourcePool.DAWN, CharacterSheet.ResourcePool.MANUAL};
        String[] labels = new String[resets.length];
        int sel = 1;
        for (int i = 0; i < resets.length; i++) {
            labels[i] = "Recharge : " + CharacterSheet.ResourcePool.resetLabel(resets[i]);
            if (pool != null && resets[i].equals(pool.resetOn)) sel = i;
        }
        Spinner sp = new Spinner(a);
        sp.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, labels));
        sp.setSelection(sel);
        sp.setEnabled(pool == null || !pool.autoManaged);
        root.addView(sp);
        if (pool != null && pool.autoManaged) {
            root.addView(text(a, "Ressource de classe (" + pool.sourceClassOrSubclass + ") : le maximum suit le niveau.", 11f, false));
        }
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(pool == null ? "Nouvelle ressource" : pool.label)
                .setView(root)
                .setPositiveButton("Enregistrer", (d, w) -> {
                    String label = edLabel.getText().toString().trim();
                    if (label.isEmpty()) {
                        Toast.makeText(a, "Nom obligatoire", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    CharacterSheet.ResourcePool p = pool;
                    if (p == null) {
                        p = new CharacterSheet.ResourcePool("res_custom_" + System.currentTimeMillis(), label,
                                parsePositive(edMax), resets[Math.max(0, sp.getSelectedItemPosition())], "Personnalisée", false);
                        s.resources.add(p);
                    } else if (!p.autoManaged) {
                        p.label = label;
                        p.max = parsePositive(edMax);
                        p.resetOn = resets[Math.max(0, sp.getSelectedItemPosition())];
                    }
                    if (!edCur.getText().toString().trim().isEmpty()) p.current = parsePositive(edCur);
                    else if (pool == null) p.current = p.max;
                    p.clamp();
                    changed(onChanged);
                })
                .setNegativeButton("Annuler", null);
        if (pool != null && !pool.autoManaged) {
            b.setNeutralButton("Supprimer", (d, w) -> {
                s.resources.remove(pool);
                changed(onChanged);
            });
        }
        b.show();
    }

    /** Choix des sorts préparés (repos long), borné par le plafond des classes à préparation. */
    public static void showPreparedSpellsPicker(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        final int limit = s.getPreparedSpellLimit();
        if (limit < 0) {
            new AlertDialog.Builder(a)
                    .setTitle("Sorts préparés")
                    .setMessage("Les classes de cette fiche connaissent leurs sorts (Barde, Ensorceleur, Occultiste, Rôdeur…) : "
                            + "pas de préparation quotidienne.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        final List<CharacterSheet.SpellItem> candidates = new ArrayList<>();
        for (CharacterSheet.SpellItem sp : s.spells) {
            if (sp != null && sp.level > 0 && !sp.alwaysPrepared) candidates.add(sp);
        }
        if (candidates.isEmpty()) {
            Toast.makeText(a, "Aucun sort de niveau 1+ à préparer (les sorts de sous-classe sont toujours préparés).", Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[candidates.size()];
        final boolean[] checked = new boolean[candidates.size()];
        int count = 0;
        for (int i = 0; i < candidates.size(); i++) {
            CharacterSheet.SpellItem sp = candidates.get(i);
            labels[i] = "Niv." + sp.level + " — " + sp.name + (sp.isRitual() ? " (rituel)" : "") + (sp.isConcentration() ? " (C)" : "");
            checked[i] = sp.prepared;
            if (sp.prepared) count++;
        }
        final int[] selected = {count};
        final AlertDialog[] holder = new AlertDialog[1];
        holder[0] = new AlertDialog.Builder(a)
                .setTitle("Préparés : " + count + " / " + limit + " (hors sorts toujours préparés)")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> {
                    if (isChecked && selected[0] >= limit) {
                        checked[which] = false;
                        holder[0].getListView().setItemChecked(which, false);
                        Toast.makeText(a, "Plafond atteint : " + limit + " sorts préparés", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    checked[which] = isChecked;
                    selected[0] += isChecked ? 1 : -1;
                    holder[0].setTitle("Préparés : " + selected[0] + " / " + limit + " (hors sorts toujours préparés)");
                })
                .setPositiveButton("Valider", (d, w) -> {
                    List<String> names = new ArrayList<>();
                    for (int i = 0; i < candidates.size(); i++) if (checked[i]) names.add(candidates.get(i).name);
                    if (!s.applyPreparedSelection(names)) {
                        Toast.makeText(a, "Sélection refusée : plafond de " + limit + " dépassé", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    changed(onChanged);
                })
                .setNegativeButton("Annuler", null)
                .create();
        holder[0].show();
    }

    public static void showSessionLog(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        String body = s.sessionLog.isEmpty() ? "Journal vide." : String.join("\n", s.sessionLog);
        ScrollView scroll = new ScrollView(a);
        TextView tv = text(a, body, 12f, false);
        int p = R20UiFactory.dp(a, 18);
        tv.setPadding(p, p / 2, p, 0);
        tv.setTextIsSelectable(true);
        scroll.addView(tv);
        new AlertDialog.Builder(a)
                .setTitle("📜 Journal de session — " + s.name)
                .setView(scroll)
                .setPositiveButton("Fermer", null)
                .setNeutralButton("Vider", (d, w) -> {
                    s.sessionLog.clear();
                    changed(onChanged);
                })
                .show();
    }

    public static void shareMarkdown(Activity a, CharacterSheet s) {
        if (!alive(a) || s == null) return;
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "Fiche " + s.name);
        send.putExtra(Intent.EXTRA_TEXT, SheetMarkdownExporter.toMarkdown(s));
        try {
            a.startActivity(Intent.createChooser(send, "Partager le résumé (Markdown)"));
        } catch (android.content.ActivityNotFoundException e) {
            copyText(a, "Résumé " + s.name, SheetMarkdownExporter.toMarkdown(s));
        }
    }

    /** Copie le JSON complet de la fiche dans le presse-papiers (sauvegarde rapide / transfert). */
    public static void copyJsonToClipboard(Activity a, CharacterSheet s) {
        if (!alive(a) || s == null) return;
        try {
            copyText(a, "Fiche " + s.name + " (JSON)", s.toJson().toString(2));
        } catch (org.json.JSONException e) {
            copyText(a, "Fiche " + s.name + " (JSON)", s.toJson().toString());
        }
    }

    static void copyText(Activity a, String label, String text) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) a.getSystemService(Activity.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text));
        Toast.makeText(a, label + " copié dans le presse-papiers", Toast.LENGTH_SHORT).show();
    }

    public static void showRenameDialog(Activity a, CharacterSheet s, Runnable onChanged) {
        if (!alive(a) || s == null) return;
        LinearLayout root = form(a);
        EditText ed = new EditText(a);
        ed.setSingleLine(true);
        ed.setText(s.name);
        ed.setSelectAllOnFocus(true);
        root.addView(ed);
        new AlertDialog.Builder(a)
                .setTitle("✏️ Renommer le personnage")
                .setView(root)
                .setPositiveButton("Renommer", (d, w) -> {
                    if (s.rename(ed.getText().toString())) changed(onChanged);
                    else if (alive(a)) Toast.makeText(a, "Nom vide ou inchangé", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    public static void showDiagnostics(
            Activity a,
            OnlineCompendiumSync.CompendiumBundle bundle,
            CompendiumTabView compendium,
            int characterCount
    ) {
        if (!alive(a)) return;
        StringBuilder sb = new StringBuilder();
        try {
            PackageInfo pi = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            sb.append("Application : ").append(pi.versionName).append('\n');
        } catch (Exception e) {
            sb.append("Application : version inconnue\n");
        }
        sb.append("Réseau : ").append(CompendiumStore.isOnline(a) ? "en ligne" : "hors ligne").append("\n\n");
        if (bundle != null) {
            sb.append("Cache Open5e : schéma v").append(bundle.schemaVersion)
                    .append(" • source ").append(bundle.source)
                    .append(" • synchro ").append(CompendiumStore.formatAge(bundle.lastSyncTimestamp, System.currentTimeMillis()))
                    .append('\n');
            java.util.Map<String, Integer> counts = bundle.entriesCountByCategory();
            sb.append("  ").append(counts.get("classes")).append(" classes, ").append(counts.get("races"))
                    .append(" races, ").append(counts.get("spells")).append(" sorts, ")
                    .append(counts.get("archetypes")).append(" archétypes\n");
        }
        sb.append("Stockage utilisateur : schéma v").append(CompendiumStore.SCHEMA_VERSION).append('\n');
        if (compendium != null) {
            int total = 0;
            List<String> parts = new ArrayList<>();
            for (Map.Entry<CompendiumRepository.Category, Integer> e : compendium.countByCategory().entrySet()) {
                total += e.getValue();
                parts.add(e.getKey().label + " " + e.getValue());
            }
            sb.append("Compendium : ").append(total).append(" entrées (").append(String.join(", ", parts)).append(")\n");
            sb.append("  Favoris ").append(compendium.getFavoriteCount())
                    .append(" • Homebrew ").append(compendium.getHomebrewCount()).append('\n');
        }
        sb.append("Personnages enregistrés : ").append(characterCount).append("\n\n");
        sb.append("Dernier import PDF : ").append(AppDiagnostics.getLastPdfImport(a)).append('\n');
        sb.append("Démarrage (dernier lancement) : ").append(AppDiagnostics.getStartupSummary()).append("\n\n");
        List<String> errors = AppDiagnostics.getNetworkErrors();
        sb.append("Erreurs réseau récentes : ").append(errors.isEmpty() ? "aucune" : "").append('\n');
        for (String e : errors) sb.append("• ").append(e).append('\n');

        ScrollView scroll = new ScrollView(a);
        TextView tv = text(a, sb.toString().trim(), 12f, false);
        int p = R20UiFactory.dp(a, 18);
        tv.setPadding(p, p / 2, p, 0);
        tv.setTextIsSelectable(true);
        scroll.addView(tv);
        new AlertDialog.Builder(a)
                .setTitle("🩺 État de l'app")
                .setView(scroll)
                .setPositiveButton("Fermer", null)
                .show();
    }

    /** Visibilité utilitaire pour les vues optionnelles. */
    static void setVisible(View v, boolean visible) {
        if (v != null) v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
