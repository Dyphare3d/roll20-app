package com.roll20app.vttvault;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ListFoldingTest {

    @Test
    public void shortLists_areNeverFolded() {
        assertEquals(5, ListFolding.visibleCount(5, true, false, false));
        // 10 éléments : n'en masquer que 2 ne vaut pas un bouton
        assertEquals(10, ListFolding.visibleCount(10, true, false, false));
        assertFalse(ListFolding.needsToggle(10, true, false));
    }

    @Test
    public void longLists_foldToLimit_unlessExpandedFilteringOrDisabled() {
        assertEquals(ListFolding.LIMIT, ListFolding.visibleCount(25, true, false, false));
        assertTrue(ListFolding.needsToggle(25, true, false));
        assertEquals(25, ListFolding.visibleCount(25, true, true, false));
        assertEquals(25, ListFolding.visibleCount(25, true, false, true));
        assertEquals(25, ListFolding.visibleCount(25, false, false, false));
        assertFalse(ListFolding.needsToggle(25, false, false));
        assertFalse(ListFolding.needsToggle(25, true, true));
    }

    @Test
    public void toggleLabel_countsHiddenItems() {
        assertEquals("▾ Afficher les 17 autres objets", ListFolding.toggleLabel(25, false, "objets"));
        assertEquals("▴ Réduire la liste", ListFolding.toggleLabel(25, true, "objets"));
    }

    @Test
    public void newDeclutterOptions_defaultOn() {
        UiOptions o = new UiOptions();
        assertFalse("maquette : pas de barre de raccourcis par défaut", o.isEnabled(UiOptions.Flag.HEADER_ACTIONS));
        assertTrue(o.isEnabled(UiOptions.Flag.COLLAPSE_LONG_LISTS));
    }
}
