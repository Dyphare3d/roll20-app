package com.roll20app.vttvault;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * « Résumé » en tête de l'onglet Fiche (maquette Parchemin moderne) : carte d'identité, cartes
 * CA / PV / Maîtrise / Sagesse passive, carte « Ressources & emplacements » avec cases cochables.
 */
final class SummaryController {

    private final MainActivity a;

    View identityCard;
    TextView tvName;
    TextView tvIdentity;
    TextView tvSubclass;
    TextView chipConcentration;
    TextView acValue, acSub, hpValue, hpSub, profValue, passiveValue;
    LinearLayout resourcesCard;
    LinearLayout resourcesContent;

    SummaryController(MainActivity a) {
        this.a = a;
    }

    private int dp(int v) {
        return R20UiFactory.dp(a, v);
    }

    /** Carte d'identité : nom (serif), race • classe • niveau, sous-classe, puce de concentration. */
    View buildIdentityCard() {
        LinearLayout card = R20UiFactory.createR20Box(a);
        card.setPadding(dp(16), dp(14), dp(16), dp(14));
        identityCard = card;

        tvName = new TextView(a);
        tvName.setTextSize(24f);
        tvName.setTextColor(Parchment.INK);
        Parchment.serif(tvName);
        card.addView(tvName);

        tvIdentity = new TextView(a);
        tvIdentity.setTextSize(14f);
        tvIdentity.setTextColor(Parchment.MUTED);
        card.addView(tvIdentity);

        tvSubclass = new TextView(a);
        tvSubclass.setTextSize(12f);
        tvSubclass.setTextColor(Parchment.MUTED);
        tvSubclass.setPadding(0, dp(2), 0, 0);
        card.addView(tvSubclass);

        chipConcentration = new TextView(a);
        chipConcentration.setTextSize(12f);
        chipConcentration.setTypeface(null, Typeface.BOLD);
        chipConcentration.setTextColor(Parchment.GOLD_INK);
        chipConcentration.setBackground(R20UiFactory.roundedBox(a, Parchment.GOLD_TINT, Parchment.GOLD_BORDER, 1, 6));
        chipConcentration.setPadding(dp(10), dp(4), dp(10), dp(4));
        chipConcentration.setOnClickListener(v -> EffectsDialogs.showEffectsPanel(a, a.currentCharacter, a::refreshAfterSession));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipLp.topMargin = dp(10);
        card.addView(chipConcentration, chipLp);
        return card;
    }

    /**
     * 4 cartes : CA, PV, Bonus de maîtrise, Sagesse passive — sur une rangée, ou en 2 × 2 quand le
     * budget texte est faible (petit écran ou grande police), pour ne jamais couper les mots.
     */
    View buildStatCards() {
        java.util.List<View> cards = new java.util.ArrayList<>();
        TextView[] ac = statCard(cards, "CA");
        acValue = ac[0];
        acSub = ac[1];
        TextView[] hp = statCard(cards, "PV");
        hpValue = hp[0];
        hpSub = hp[1];
        TextView[] prof = statCard(cards, "Bonus\nMaîtrise");
        profValue = prof[0];
        TextView[] passive = statCard(cards, "Sagesse\npassive");
        passiveValue = passive[0];

        ((View) acValue.getParent()).setOnClickListener(v -> a.switchMobileTab("combat"));
        ((View) hpValue.getParent()).setOnClickListener(v -> {
            if (a.currentCharacter == null) return;
            if (a.uiOptions.isEnabled(UiOptions.Flag.ADVANCED_DAMAGE)) {
                ExtensionDialogs.showHpCalculator(a, a.currentCharacter, false, a.diceTray, a::refreshAfterSession);
            } else {
                SessionDialogs.showDamageDialog(a, a.currentCharacter, a.diceTray, a::refreshAfterSession);
            }
        });
        ((View) hpValue.getParent()).setContentDescription("Points de vie (toucher pour dégâts / soins)");
        LinearLayout grid = ResponsiveLayout.grid(a, cards,
                ResponsiveLayout.summaryStatColumns(ResponsiveLayout.widthDp(a), ResponsiveLayout.fontScale(a)), 8);
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gridLp.bottomMargin = dp(12);
        grid.setLayoutParams(gridLp);
        return grid;
    }

    private TextView[] statCard(java.util.List<View> cards, String label) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(dp(4), dp(10), dp(4), dp(10));
        card.setMinimumHeight(dp(104));
        card.setBackground(R20UiFactory.roundedBox(a, Parchment.CARD, Parchment.BORDER, 1, Parchment.RADIUS_DP));

        TextView lbl = new TextView(a);
        lbl.setText(label);
        lbl.setTextSize(12f);
        lbl.setTextColor(Parchment.INK);
        lbl.setGravity(Gravity.CENTER);
        card.addView(lbl);

        TextView value = new TextView(a);
        value.setTextSize(26f);
        value.setTextColor(Parchment.INK);
        value.setGravity(Gravity.CENTER);
        Parchment.serif(value);
        Parchment.tabular(value);
        card.addView(value);

        TextView sub = new TextView(a);
        sub.setTextSize(10f);
        sub.setTextColor(Parchment.MUTED);
        sub.setGravity(Gravity.CENTER);
        sub.setMaxLines(2);
        card.addView(sub);

        cards.add(card);
        return new TextView[]{value, sub};
    }

    /** Carte « Ressources & emplacements » (masquée s'il n'y a rien à suivre). */
    View buildResourcesCard() {
        resourcesCard = R20UiFactory.createR20Box(a);
        resourcesContent = new LinearLayout(a);
        resourcesContent.setOrientation(LinearLayout.VERTICAL);
        resourcesCard.addView(resourcesContent);
        return resourcesCard;
    }

    private boolean refreshPending;

    /**
     * Rafraîchissement regroupé : la liaison d'une fiche déclenche ~5 demandes (PV, sorts, ressources,
     * statistiques, bandeau) ; une seule passe est exécutée, avant la prochaine image.
     */
    void refresh() {
        if (refreshPending) return;
        refreshPending = true;
        a.mainHandler.post(() -> {
            refreshPending = false;
            refreshNow();
        });
    }

    /** Rafraîchissement immédiat (tests, ou quand la valeur doit être lue tout de suite). */
    void refreshNow() {
        CharacterSheet c = a.currentCharacter;
        if (c == null || tvName == null) return;
        tvName.setText(c.name);
        tvIdentity.setText(SheetSummary.identityLine(c));
        String sub = SheetSummary.subclassLine(c);
        tvSubclass.setText(sub);
        tvSubclass.setVisibility(sub.isEmpty() ? View.GONE : View.VISIBLE);
        String conc = c.concentrationSpell != null ? c.concentrationSpell : "";
        int conditions = c.conditions.size();
        if (!conc.isEmpty()) {
            chipConcentration.setText("● Concentration : " + conc);
            chipConcentration.setVisibility(View.VISIBLE);
        } else if (conditions > 0) {
            chipConcentration.setText("⚠ " + conditions + " condition" + (conditions > 1 ? "s" : "") + " active" + (conditions > 1 ? "s" : ""));
            chipConcentration.setVisibility(View.VISIBLE);
        } else {
            chipConcentration.setVisibility(View.GONE);
        }

        int prof = CharacterSheet.getProficiencyBonus(c.getTotalLevel());
        acValue.setText(String.valueOf(c.ac));
        acSub.setText(SheetSummary.armorSubtitle(InventoryRules.computeArmorClass(c)));
        hpValue.setText(hpText(c));
        hpSub.setText(c.hpTemp > 0 ? "+" + c.hpTemp + " PV temp." : "PV max");
        profValue.setText(CharacterSheet.formatSigned(prof));
        int passive = 10 + CharacterSheet.getAbilityMod(c.getAbility("wis")) + c.getSkillRank("perception") * prof;
        passiveValue.setText(String.valueOf(passive));
        refreshResources(c);
        a.nav.refreshCounts();
        a.hud.refresh();
        a.header.refreshEffectsBadge();
    }

    /** « 47 / 47 » : PV actuels en grand, maximum plus discret. */
    private CharSequence hpText(CharacterSheet c) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(String.valueOf(c.hpCurrent));
        int start = sb.length();
        sb.append(" / ").append(String.valueOf(c.hpMax));
        sb.setSpan(new RelativeSizeSpan(0.55f), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(Parchment.MUTED), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private void refreshResources(CharacterSheet c) {
        if (resourcesContent == null) return;
        resourcesContent.removeAllViews();
        boolean any = false;
        for (CharacterSheet.ResourcePool r : c.resources) {
            if (r == null || r.max <= 0) continue;
            addResourceRow(r.label, SheetSummary.resourceLine(r));
            any = true;
        }
        if (c.pactSlotsMax > 0) {
            int left = Math.max(0, c.pactSlotsMax - c.pactSlotsUsed);
            addResourceRow("Magie de pacte (niv. " + c.pactSlotLevel + ")", left + " / " + c.pactSlotsMax + " restants");
            any = true;
        }

        boolean slots = false;
        for (int i = 0; i < 9; i++) if (c.spellSlotsMax[i] > 0) slots = true;
        int limit = c.getPreparedSpellLimit();
        if (slots || limit >= 0) {
            if (any) addDivider();
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout left = new LinearLayout(a);
            left.setOrientation(LinearLayout.VERTICAL);
            if (limit >= 0) {
                left.addView(label("Sorts préparés"));
                TextView n = new TextView(a);
                SpannableStringBuilder sb = new SpannableStringBuilder();
                sb.append(String.valueOf(c.countPreparedAgainstLimit()));
                int s0 = sb.length();
                sb.append(" / ").append(String.valueOf(limit));
                sb.setSpan(new RelativeSizeSpan(0.6f), s0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new ForegroundColorSpan(Parchment.MUTED), s0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                n.setText(sb);
                n.setTextSize(22f);
                n.setTextColor(c.countPreparedAgainstLimit() > limit ? Parchment.ACCENT : Parchment.INK);
                Parchment.serif(n);
                Parchment.tabular(n);
                left.addView(n);
            } else {
                left.addView(label("Emplacements de sorts"));
            }
            row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout grid = new LinearLayout(a);
            grid.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < 9; i++) {
                if (c.spellSlotsMax[i] <= 0) continue;
                grid.addView(slotRow(c, i));
            }
            row.addView(grid);
            resourcesContent.addView(row);
            any = true;
        }
        resourcesCard.setVisibility(any ? View.VISIBLE : View.GONE);
    }

    /** « Niv. 1  ☒ ☒ ☐ ☐ » : chaque case est une cible tactile qui coche / libère un emplacement. */
    private View slotRow(CharacterSheet c, int level) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView lv = new TextView(a);
        lv.setText("Niv. " + (level + 1));
        lv.setTextSize(11f);
        lv.setTextColor(Parchment.MUTED);
        lv.setPadding(0, 0, dp(6), 0);
        r.addView(lv);
        int max = Math.min(9, c.spellSlotsMax[level]);
        for (int k = 0; k < max; k++) {
            final int index = k;
            TextView box = new TextView(a);
            boolean used = k < c.spellSlotsUsed[level];
            box.setText(used ? "☒" : "☐");
            box.setTextSize(18f);
            box.setTextColor(used ? Parchment.ACCENT : Parchment.MUTED);
            box.setGravity(Gravity.CENTER);
            box.setMinWidth(dp(26));
            box.setMinHeight(dp(30));
            box.setContentDescription("Emplacement niveau " + (level + 1) + (used ? " utilisé" : " disponible"));
            box.setOnClickListener(v -> {
                c.spellSlotsUsed[level] = SheetSummary.toggleSlot(c.spellSlotsUsed[level], c.spellSlotsMax[level], index);
                a.refreshAfterSession();
            });
            r.addView(box);
        }
        return r;
    }

    private void addResourceRow(String name, String value) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(2), 0, dp(6));
        row.addView(label(name));
        TextView v = new TextView(a);
        v.setText(value);
        v.setTextSize(16f);
        v.setTextColor(Parchment.INK);
        Parchment.serif(v);
        Parchment.tabular(v);
        row.addView(v);
        resourcesContent.addView(row);
    }

    private TextView label(String text) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(13f);
        t.setTypeface(null, Typeface.BOLD);
        t.setTextColor(Parchment.INK);
        return t;
    }

    private void addDivider() {
        View d = new View(a);
        d.setBackgroundColor(Parchment.BORDER_SOFT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(8);
        resourcesContent.addView(d, lp);
    }
}
