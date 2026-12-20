package com.roll20app.vttvault;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Navigation « Parchemin moderne » : barre du bas Fiche / Sorts (N) / Compendium / Conditions (N),
 * sélecteur Résumé / Combat / Bio dans l'onglet Fiche, bouton flottant d20 (lanceur de dés).
 */
final class NavigationController {

    /** Sous-onglets de la Fiche : clé interne -> libellé. */
    static final String[][] FICHE_TABS = {{"stats", "Résumé"}, {"combat", "Combat"}, {"traits", "Bio"}};

    private final MainActivity a;
    final Map<String, View> navItems = new LinkedHashMap<>();
    final Map<String, TextView> navLabels = new LinkedHashMap<>();
    final Map<String, ImageView> navIcons = new LinkedHashMap<>();
    final Map<String, View> navIndicators = new LinkedHashMap<>();
    final Map<String, Button> ficheChips = new LinkedHashMap<>();
    View ficheTabsBar;
    View fab;
    /** Dernier sous-onglet de la Fiche (retour depuis Sorts / Compendium). */
    String lastFicheTab = "stats";

    NavigationController(MainActivity a) {
        this.a = a;
    }

    private int dp(int v) {
        return R20UiFactory.dp(a, v);
    }

    static boolean isFicheTab(String tab) {
        for (String[] t : FICHE_TABS) if (t[0].equals(tab)) return true;
        return false;
    }

    /** Barre de navigation du bas (4 entrées, icône + libellé, indicateur sur l'entrée active). */
    View buildBottomNav() {
        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(Parchment.CARD);
        View top = new View(a);
        top.setBackgroundColor(Parchment.BORDER);
        wrap.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout nav = new LinearLayout(a);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        // Écran court (paysage) : icônes seules, barre plus basse ; les libellés restent en contentDescription.
        boolean compact = ResponsiveLayout.isShort(ResponsiveLayout.config(a).screenHeightDp);
        Object[][] items = {
                {"fiche", R.string.nav_sheet, R.drawable.ic_nav_sheet},
                {"spells", R.string.nav_spells, R.drawable.ic_nav_spells},
                {"compendium", R.string.nav_compendium, R.drawable.ic_nav_compendium},
                {"conditions", R.string.nav_conditions, R.drawable.ic_nav_conditions}};
        for (Object[] it : items) {
            final String key = (String) it[0];
            LinearLayout item = new LinearLayout(a);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER_HORIZONTAL);
            item.setMinimumHeight(dp(compact ? Parchment.TOUCH_DP : Parchment.TOUCH_DP + 16));
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription("Onglet " + a.getString((Integer) it[1]));

            View indicator = new View(a);
            LinearLayout.LayoutParams indLp = new LinearLayout.LayoutParams(dp(56), dp(3));
            indLp.bottomMargin = dp(compact ? 10 : 6);
            item.addView(indicator, indLp);

            ImageView icon = new ImageView(a);
            icon.setImageResource((Integer) it[2]);
            item.addView(icon, new LinearLayout.LayoutParams(dp(24), dp(24)));

            TextView label = new TextView(a);
            label.setText((Integer) it[1]);
            // Une seule ligne, taille plafonnée : plus de « Compend-ium » coupé avec une grande police.
            ResponsiveLayout.chromeText(label, 11.5f);
            label.setGravity(Gravity.CENTER);
            label.setPadding(dp(2), dp(2), dp(2), dp(6));
            if (compact) label.setVisibility(View.GONE);
            item.addView(label);

            item.setOnClickListener(v -> onNavClick(key));
            navItems.put(key, item);
            navLabels.put(key, label);
            navIcons.put(key, icon);
            navIndicators.put(key, indicator);
            nav.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        wrap.addView(nav);
        return wrap;
    }

    void onNavClick(String key) {
        switch (key) {
            case "fiche":
                a.switchMobileTab(a.playMode == PlayMode.COMBAT_HUD ? CombatHudController.TAB : lastFicheTab);
                break;
            case "conditions":
                EffectsDialogs.showEffectsPanel(a, a.currentCharacter, a::refreshAfterSession);
                break;
            default:
                a.switchMobileTab(key);
                break;
        }
    }

    /** Sélecteur Résumé / Combat / Bio (en tête de l'onglet Fiche). */
    View buildFicheTabs() {
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        bar.setBackground(R20UiFactory.roundedBox(a, Parchment.SURFACE, Parchment.BORDER, 1, 999));
        for (String[] t : FICHE_TABS) {
            final String key = t[0];
            Button b = new Button(a);
            b.setText(t[1]);
            b.setAllCaps(false);
            // Libellé d'interface : une ligne, taille plafonnée ; hauteur minimale tactile, jamais rognée.
            ResponsiveLayout.chromeText(b, 13.5f);
            b.setTypeface(null, Typeface.BOLD);
            b.setMinHeight(dp(Parchment.TOUCH_DP - 4));
            b.setMinimumHeight(dp(Parchment.TOUCH_DP - 4));
            b.setPadding(0, 0, 0, 0);
            b.setStateListAnimator(null);
            b.setOnClickListener(v -> a.switchMobileTab(key));
            ficheChips.put(key, b);
            bar.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        // Écran court (paysage) : moins d'espace perdu au-dessus du contenu.
        lp.bottomMargin = dp(ResponsiveLayout.isShort(ResponsiveLayout.config(a).screenHeightDp) ? 6 : 12);
        bar.setLayoutParams(lp);
        ficheTabsBar = bar;
        return bar;
    }

    /** Bouton flottant d20 (56 dp) : ouvre le lanceur de dés. */
    View buildDiceFab() {
        ImageView b = new ImageView(a);
        b.setImageResource(R.drawable.ic_d20);
        b.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        b.setScaleType(ImageView.ScaleType.CENTER);
        b.setBackground(R20UiFactory.roundedBox(a, Parchment.ACCENT, Parchment.ACCENT_DARK, 1, 999));
        b.setElevation(dp(6));
        b.setContentDescription(a.getString(R.string.action_dice));
        b.setOnClickListener(v -> a.diceTray.show());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(Parchment.FAB_DP), dp(Parchment.FAB_DP));
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.setMargins(0, 0, dp(Parchment.MARGIN_DP), dp(Parchment.MARGIN_DP));
        b.setLayoutParams(lp);
        fab = b;
        return b;
    }

    /** Met en évidence l'entrée active (bas) et le sous-onglet de la Fiche. */
    void updateSelection(String tab) {
        boolean fiche = isFicheTab(tab);
        if (fiche) lastFicheTab = tab;
        String navKey = fiche || CombatHudController.TAB.equals(tab) ? "fiche" : tab;
        for (String key : navItems.keySet()) {
            boolean active = key.equals(navKey);
            int color = active ? Parchment.ACCENT : Parchment.MUTED;
            navLabels.get(key).setTextColor(color);
            navLabels.get(key).setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            navIcons.get(key).setImageTintList(ColorStateList.valueOf(color));
            navIndicators.get(key).setBackgroundColor(active ? Parchment.ACCENT : Color.TRANSPARENT);
            navItems.get(key).setSelected(active);
        }
        if (ficheTabsBar != null) ficheTabsBar.setVisibility(fiche ? View.VISIBLE : View.GONE);
        for (Map.Entry<String, Button> e : ficheChips.entrySet()) {
            boolean active = e.getKey().equals(tab);
            e.getValue().setBackground(active
                    ? R20UiFactory.roundedBox(a, Parchment.CARD, Parchment.BORDER, 1, 999)
                    : R20UiFactory.roundedBox(a, Color.TRANSPARENT, Color.TRANSPARENT, 0, 999));
            e.getValue().setTextColor(active ? Parchment.ACCENT : Parchment.MUTED);
        }
        if (fab != null) fab.setVisibility("compendium".equals(tab) ? View.GONE : View.VISIBLE);
    }

    /** Options : onglet « Conditions » dédié (désactivable : le panneau reste dans ⋮ → Partie). */
    void applyOptions(UiOptions o) {
        View cond = navItems.get("conditions");
        if (cond != null && o != null) cond.setVisibility(EffectsDialogs.visibleIf(o.isEnabled(UiOptions.Flag.CONDITIONS_TAB)));
    }

    /** « Sorts (11) », « Conditions (0) ». */
    void refreshCounts() {
        CharacterSheet c = a.currentCharacter;
        if (c == null) return;
        TextView spells = navLabels.get("spells");
        if (spells != null) spells.setText(navCountLabel(a.getString(R.string.nav_spells), c.spells.size()));
        TextView cond = navLabels.get("conditions");
        if (cond != null) cond.setText(navCountLabel(a.getString(R.string.nav_conditions), c.conditions.size()));
    }

    static String navCountLabel(String label, int count) {
        return label + " (" + count + ")";
    }
}
