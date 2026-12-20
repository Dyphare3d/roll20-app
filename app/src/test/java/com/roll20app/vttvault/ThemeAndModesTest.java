package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import androidx.appcompat.app.AppCompatDelegate;

import org.junit.After;
import org.junit.Test;

/** Thèmes (Sombre / Clair / Système), palettes, modes de jeu, densité, responsive et HUD de combat. */
public class ThemeAndModesTest {

    @After
    public void restoreLightPalette() {
        Parchment.apply(false);
    }

    @Test
    public void themeMode_defaultIsDarkAndUnknownKeysFallBack() {
        assertEquals(ThemeMode.DARK, ThemeMode.DEFAULT);
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey(null));
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("NEON"));
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("LIGHT"));
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("SYSTEM"));
    }

    @Test
    public void themeMode_resolvesDarkness() {
        assertTrue(ThemeMode.DARK.resolveDark(false));
        assertFalse(ThemeMode.LIGHT.resolveDark(true));
        assertTrue(ThemeMode.SYSTEM.resolveDark(true));
        assertFalse(ThemeMode.SYSTEM.resolveDark(false));
    }

    @Test
    public void themeMode_mapsToAppCompatNightModes() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, ThemeMode.DARK.nightMode);
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, ThemeMode.LIGHT.nightMode);
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, ThemeMode.SYSTEM.nightMode);
    }

    @Test
    public void palette_switchesAndSyncsFactoryColors() {
        Parchment.apply(false);
        assertEquals(0xFFF4EFE6, Parchment.BG);
        assertEquals(0xFF8B2635, Parchment.ACCENT);
        assertEquals(Parchment.BG, R20UiFactory.COLOR_BG_DARK);
        Parchment.apply(true);
        assertTrue(Parchment.dark);
        assertEquals(0xFF141210, Parchment.BG);
        assertEquals(Parchment.BG, R20UiFactory.COLOR_BG_DARK);
        assertEquals(Parchment.CARD, R20UiFactory.COLOR_CARD);
        assertEquals(Parchment.INK, R20UiFactory.COLOR_INK);
        assertEquals(Parchment.ACCENT, R20UiFactory.COLOR_R20_RED);
        assertNotEquals(0xFFF4EFE6, R20UiFactory.COLOR_PAPER);
    }

    /** Contraste WCAG du texte principal et secondaire sur les cartes, dans les deux thèmes. */
    @Test
    public void palette_textContrastIsReadableInBothThemes() {
        for (boolean dark : new boolean[]{false, true}) {
            Parchment.apply(dark);
            assertTrue("encre / carte (" + dark + ")", contrast(Parchment.INK, Parchment.CARD) >= 7.0);
            assertTrue("sépia / carte (" + dark + ")", contrast(Parchment.MUTED, Parchment.CARD) >= 4.5);
            assertTrue("vert / carte (" + dark + ")", contrast(Parchment.GREEN, Parchment.CARD) >= 4.5);
            assertTrue("blanc / accent (" + dark + ")", contrast(0xFFFFFFFF, Parchment.ACCENT) >= 4.5);
            assertTrue("ambre / teinte ambre (" + dark + ")", contrast(Parchment.GOLD_INK, Parchment.GOLD_TINT) >= 4.5);
            assertTrue("accent / teinte accent (" + dark + ")", contrast(Parchment.ACCENT_INK, Parchment.ACCENT_TINT) >= 4.5);
            assertTrue("bleu / teinte bleue (" + dark + ")", contrast(Parchment.INFO_INK, Parchment.INFO_TINT) >= 4.5);
            assertTrue("violet / teinte violette (" + dark + ")", contrast(Parchment.MAGIC_INK, Parchment.MAGIC_TINT) >= 4.5);
        }
    }

    @Test
    public void playMode_defaultsToStandard() {
        assertEquals(PlayMode.STANDARD, PlayMode.fromKey(null));
        assertEquals(PlayMode.STANDARD, PlayMode.fromKey("?"));
        assertEquals(PlayMode.COMBAT_HUD, PlayMode.fromKey("COMBAT_HUD"));
    }

    @Test
    public void densityProfiles_keepKeysAndTouchTargets() {
        assertEquals(DisplayProfile.STANDARD, DisplayProfile.fromKey("STANDARD"));
        assertEquals(DisplayProfile.COMFORT, DisplayProfile.fromKey("COMFORT"));
        assertTrue(DisplayProfile.COMFORT.label.startsWith("Texte agrandi"));
        assertTrue(DisplayProfile.STANDARD.label.startsWith("Confort"));
        assertTrue(DisplayProfile.COMPACT.fontScale < 1f);
        for (DisplayProfile p : DisplayProfile.values()) assertTrue(p.minTouchDp >= 48);
    }

    @Test
    public void responsive_rules() {
        assertEquals(3, ResponsiveLayout.abilityColumns(411));
        assertEquals(6, ResponsiveLayout.abilityColumns(600));
        assertEquals(16, ResponsiveLayout.sideMarginDp(411));
        assertEquals(16, ResponsiveLayout.sideMarginDp(800));
        assertEquals(220, ResponsiveLayout.sideMarginDp(1280));
    }

    @Test
    public void antiOverload_defaults() {
        UiOptions o = new UiOptions();
        assertTrue(o.isEnabled(UiOptions.Flag.CONDITIONS_TAB));
        assertTrue(o.isEnabled(UiOptions.Flag.HEADER_EFFECTS_BADGE));
        assertFalse("les malus ne s'empilent pas sur la fiche", o.isEnabled(UiOptions.Flag.CONDITIONS_ON_SHEET));
        assertEquals("", HeaderController.headerBadgeText(0));
        assertEquals("⚠️ 2", HeaderController.headerBadgeText(2));
    }

    @Test
    public void hudTexts() {
        assertEquals("🧠 Aucune concentration", SheetSummary.hudConcentrationLine(" "));
        assertEquals("🧠 Concentration : Bénédiction", SheetSummary.hudConcentrationLine("Bénédiction"));
        assertTrue(SheetSummary.concentrationDcHint(true).contains("DD 10"));
        assertFalse(SheetSummary.concentrationDcHint(false).contains("DD"));
        assertEquals(10, RulesEngine.concentrationDc(12));
        assertEquals(15, RulesEngine.concentrationDc(31));
    }

    @Test
    public void hudTab_isNotAFicheSubTab() {
        assertFalse(NavigationController.isFicheTab(CombatHudController.TAB));
    }

    private static double luminance(int argb) {
        double[] c = {((argb >> 16) & 0xFF) / 255.0, ((argb >> 8) & 0xFF) / 255.0, (argb & 0xFF) / 255.0};
        for (int i = 0; i < 3; i++) c[i] = c[i] <= 0.03928 ? c[i] / 12.92 : Math.pow((c[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * c[0] + 0.7152 * c[1] + 0.0722 * c[2];
    }

    private static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }
}
