package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Adaptation à tous les téléphones : petits écrans (320 dp), standards (360 / 411 dp),
 * grande police (130 %, 200 %), paysage (écran court) et tablettes / pliables.
 */
public class ResponsiveLayoutTest {

    @Test
    public void textBudget_dividesWidthByFontScale() {
        assertEquals(411, ResponsiveLayout.textBudgetDp(411, 1f));
        assertEquals(206, ResponsiveLayout.textBudgetDp(411, 2f));
        assertEquals(316, ResponsiveLayout.textBudgetDp(411, 1.3f));
        // Une police réduite n'agrandit pas le budget ; valeurs aberrantes neutralisées.
        assertEquals(360, ResponsiveLayout.textBudgetDp(360, 0.85f));
        assertEquals(360, ResponsiveLayout.textBudgetDp(360, Float.NaN));
        assertEquals(0, ResponsiveLayout.textBudgetDp(-5, 1f));
    }

    @Test
    public void summaryCards_fourColumnsUnlessTextBudgetIsSmall() {
        assertEquals(4, ResponsiveLayout.summaryStatColumns(320, 1f));
        assertEquals(4, ResponsiveLayout.summaryStatColumns(411, 1.3f));
        assertEquals(2, ResponsiveLayout.summaryStatColumns(411, 2f));
        assertEquals(2, ResponsiveLayout.summaryStatColumns(360, 1.3f));
    }

    @Test
    public void quickActions_twoByTwoOnNarrowOrLargeFont() {
        assertEquals(4, ResponsiveLayout.quickActionColumns(411, 1f));
        assertEquals(4, ResponsiveLayout.quickActionColumns(914, 1f));
        assertEquals(2, ResponsiveLayout.quickActionColumns(360, 1f));
        assertEquals(2, ResponsiveLayout.quickActionColumns(320, 1f));
        assertEquals(2, ResponsiveLayout.quickActionColumns(411, 1.3f));
    }

    @Test
    public void hitDiceAndDeathSaves_stackWhenNarrow() {
        assertTrue(ResponsiveLayout.sideBySide(411, 1f));
        assertFalse(ResponsiveLayout.sideBySide(360, 1f));
        assertFalse(ResponsiveLayout.sideBySide(411, 2f));
    }

    @Test
    public void abilityGrid_adaptsToWidthAndFont() {
        assertEquals(3, ResponsiveLayout.abilityColumns(411));
        assertEquals(6, ResponsiveLayout.abilityColumns(800));
        assertEquals(6, ResponsiveLayout.abilityColumns(800, 2f)); // budget 400 dp : 6 cartes courtes tiennent
        assertEquals(3, ResponsiveLayout.abilityColumns(700, 2f)); // budget 350 dp : retour à 3 colonnes
        assertEquals(3, ResponsiveLayout.abilityColumns(411, 2f));
        assertEquals(2, ResponsiveLayout.abilityColumns(320, 2f));
    }

    @Test
    public void brandTitle_hiddenOnlyWhenItCannotFitOnOneLine() {
        assertFalse(ResponsiveLayout.showBrandTitle(320, 1f));
        assertTrue(ResponsiveLayout.showBrandTitle(360, 1f));
        assertTrue(ResponsiveLayout.showBrandTitle(411, 1.3f));
        assertTrue(ResponsiveLayout.showBrandTitle(411, 2f)); // titre plafonné à 130 %
        assertFalse(ResponsiveLayout.showBrandTitle(340, 2f));
    }

    @Test
    public void shortScreen_isLandscapePhone() {
        assertTrue(ResponsiveLayout.isShort(411));
        assertTrue(ResponsiveLayout.isShort(360));
        assertFalse(ResponsiveLayout.isShort(780));
        assertFalse(ResponsiveLayout.isShort(0)); // valeur inconnue : pas de mode compact
    }

    @Test
    public void cappedSp_limitsChromeAndCaptionsButNotNormalSizes() {
        assertEquals(11.5f, ResponsiveLayout.cappedSp(11.5f, 1f), 0.001f);
        assertEquals(11.5f, ResponsiveLayout.cappedSp(11.5f, 1.3f), 0.001f);
        // 200 % : taille finale = 11.5 × 1.3 (le système multiplie par 2).
        assertEquals(11.5f * 1.3f, ResponsiveLayout.cappedSp(11.5f, 2f) * 2f, 0.001f);
        assertEquals(10f * ResponsiveLayout.CAPTION_FONT_CAP,
                ResponsiveLayout.cappedSp(10f, 2f, ResponsiveLayout.CAPTION_FONT_CAP) * 2f, 0.001f);
        assertEquals(10f, ResponsiveLayout.cappedSp(10f, Float.NaN), 0.001f);
    }

    @Test
    public void sideMargin_centersContentOnlyOnLargeScreens() {
        assertEquals(Parchment.MARGIN_DP, ResponsiveLayout.sideMarginDp(320));
        assertEquals(Parchment.MARGIN_DP, ResponsiveLayout.sideMarginDp(411));
        assertEquals((1280 - ResponsiveLayout.MAX_CONTENT_DP) / 2, ResponsiveLayout.sideMarginDp(1280));
    }
}
