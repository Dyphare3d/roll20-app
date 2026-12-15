package com.roll20app.vttvault;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Onglet Compendium complet en mode hors joueur : consultation libre,
 * recherche Open5e et mise à jour lors des importations / synchronisations,
 * sans modifier aucun champ du personnage lors de la lecture.
 */
public class CompendiumTabView extends ScrollView {

    public interface OnSpellAddedListener {
        void onSpellAdded(CharacterSheet.SpellItem spellItem);
    }

    private final OnSpellAddedListener onSpellAddedListener;
    private final Map<String, CompendiumRepository.Entry> entryMap = new LinkedHashMap<>();
    private final List<Button> categoryButtons = new ArrayList<>();
    private final LinearLayout listContainer;
    private final TextView tvCount;

    private CompendiumRepository.Category selectedCategory = CompendiumRepository.Category.ALL;
    private String searchQuery = "";

    public CompendiumTabView(Context context, OnSpellAddedListener onSpellAddedListener) {
        super(context);
        this.onSpellAddedListener = onSpellAddedListener;

        for (CompendiumRepository.Entry e : CompendiumRepository.getAllEntries()) {
            putEntry(e);
        }

        setFillViewport(true);
        setBackgroundColor(0xFF111113);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = R20UiFactory.dp(context, 12);
        root.setPadding(pad, pad, pad, R20UiFactory.dp(context, 24));

        TextView title = new TextView(context);
        title.setText("📖 COMPENDIUM — MODE HORS JOUEUR");
        title.setTextColor(0xFFF87171);
        title.setTextSize(14f);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText("Consultation libre hors joueur. Se met à jour à l'importation et à la synchronisation.");
        subtitle.setTextColor(0xFFA1A1AA);
        subtitle.setTextSize(11.5f);
        subtitle.setPadding(0, R20UiFactory.dp(context, 4), 0, R20UiFactory.dp(context, 8));
        root.addView(subtitle);

        LinearLayout searchBar = new LinearLayout(context);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);

        EditText inputSearch = new EditText(context);
        inputSearch.setHint("Rechercher (sort, classe, race, objet...)");
        inputSearch.setTextColor(Color.WHITE);
        inputSearch.setHintTextColor(0xFF71717A);
        inputSearch.setTextSize(12.5f);
        inputSearch.setBackground(R20UiFactory.roundedBox(context, 0xFF18181B, 0xFF3F3F46, 1, 8));
        int inPad = R20UiFactory.dp(context, 8);
        inputSearch.setPadding(inPad, inPad, inPad, inPad);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sLp.rightMargin = R20UiFactory.dp(context, 6);
        searchBar.addView(inputSearch, sLp);

        Button btnOpen5e = R20UiFactory.createPillButton(
                context, "Open5e", R20UiFactory.COLOR_R20_RED, Color.WHITE, 0xFF52525B);
        btnOpen5e.setOnClickListener(v -> searchOpen5eSpells(inputSearch.getText().toString()));
        LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        oLp.rightMargin = R20UiFactory.dp(context, 6);
        searchBar.addView(btnOpen5e, oLp);

        Button btnReset = R20UiFactory.createPillButton(
                context, "Tout", 0xFF27272A, Color.WHITE, 0xFF52525B);
        btnReset.setOnClickListener(v -> {
            inputSearch.setText("");
            searchQuery = "";
            selectedCategory = CompendiumRepository.Category.ALL;
            refreshCategoryButtons();
            renderList();
        });
        searchBar.addView(btnReset);
        root.addView(searchBar);

        inputSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString() : "";
                renderList();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        HorizontalScrollView catScroll = new HorizontalScrollView(context);
        catScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = R20UiFactory.dp(context, 8);
        cLp.bottomMargin = R20UiFactory.dp(context, 6);

        LinearLayout catRow = new LinearLayout(context);
        catRow.setOrientation(LinearLayout.HORIZONTAL);
        for (CompendiumRepository.Category cat : CompendiumRepository.Category.values()) {
            Button b = R20UiFactory.createPillButton(
                    context,
                    cat.label,
                    selectedCategory == cat ? R20UiFactory.COLOR_R20_RED : 0xFF27272A,
                    Color.WHITE,
                    0xFF3F3F46
            );
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bLp.rightMargin = R20UiFactory.dp(context, 6);
            b.setOnClickListener(v -> {
                selectedCategory = cat;
                refreshCategoryButtons();
                renderList();
            });
            categoryButtons.add(b);
            catRow.addView(b, bLp);
        }
        catScroll.addView(catRow);
        root.addView(catScroll);

        tvCount = new TextView(context);
        tvCount.setTextColor(0xFF71717A);
        tvCount.setTextSize(11f);
        tvCount.setPadding(0, 0, 0, R20UiFactory.dp(context, 6));
        root.addView(tvCount);

        listContainer = new LinearLayout(context);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);

        addView(root, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        renderList();
    }

    private void putEntry(CompendiumRepository.Entry entry) {
        if (entry == null) return;
        String key = (entry.id != null && !entry.id.trim().isEmpty())
                ? entry.id.trim()
                : (entry.category.name() + "_" + entry.name.trim().toLowerCase(Locale.ROOT));
        entryMap.put(key, entry);
    }

    public void appendEntries(List<CompendiumRepository.Entry> extraEntries) {
        if (extraEntries == null || extraEntries.isEmpty()) return;
        for (CompendiumRepository.Entry e : extraEntries) {
            putEntry(e);
        }
        renderList();
    }

    public void updateFromCompendiumBundle(OnlineCompendiumSync.CompendiumBundle bundle) {
        if (bundle == null) return;
        List<CompendiumRepository.Entry> additions = new ArrayList<>();

        if (bundle.spells != null) {
            for (Object rawSp : bundle.spells) {
                if (rawSp == null) continue;
                String name = readStringField(rawSp, "name", rawSp.toString()).trim();
                if (name.isEmpty()) continue;
                int level = readIntField(rawSp, "level", 0);
                String school = readStringField(rawSp, "school", "Sort").trim();
                if (school.isEmpty()) school = "Sort";
                String notes = readStringField(rawSp, "notes",
                        readStringField(rawSp, "description", "")).trim();
                String sub = school + " • Niv. " + level;

                additions.add(new CompendiumRepository.Entry(
                        "sync_spell_" + name.toLowerCase(Locale.ROOT).replaceAll("\\W+", "_") + "_" + level,
                        CompendiumRepository.Category.SPELLS,
                        name,
                        sub,
                        level,
                        notes,
                        notes,
                        Arrays.asList("open5e", "sort", "niv" + level)
                ));
            }
        }

        if (bundle.classNames != null) {
            for (String clsName : bundle.classNames) {
                if (clsName == null || clsName.trim().isEmpty()) continue;
                String clean = clsName.trim();
                additions.add(new CompendiumRepository.Entry(
                        "sync_cls_" + clean.toLowerCase(Locale.ROOT).replaceAll("\\W+", "_"),
                        CompendiumRepository.Category.CLASSES,
                        clean,
                        "Classe D&D 5e",
                        1,
                        "Classe synchronisée dans le compendium.",
                        "Consultation libre en mode hors joueur.",
                        Arrays.asList("classe", "open5e")
                ));
            }
        }

        if (bundle.races != null) {
            for (Object rawRace : bundle.races) {
                if (rawRace == null) continue;
                String name = readStringField(rawRace, "name", rawRace.toString()).trim();
                if (name.isEmpty()) continue;
                String speed = readStringField(rawRace, "speed", "").trim();
                String asi = readStringField(rawRace, "asiSummary",
                        readStringField(rawRace, "summary", "")).trim();
                String sub = !speed.isEmpty()
                        ? "Race D&D 5e • Vitesse " + speed
                        : "Race / Historique D&D 5e";
                String sum = !asi.isEmpty()
                        ? asi
                        : "Race ou historique synchronisé dans le compendium.";

                additions.add(new CompendiumRepository.Entry(
                        "sync_race_" + name.toLowerCase(Locale.ROOT).replaceAll("\\W+", "_"),
                        CompendiumRepository.Category.RACES,
                        name,
                        sub,
                        0,
                        sum,
                        "Consultation libre en mode hors joueur.",
                        Arrays.asList("race", "open5e")
                ));
            }
        }

        appendEntries(additions);
    }

    public void appendFromCharacterSheet(CharacterSheet sheet) {
        if (sheet == null) return;
        List<CompendiumRepository.Entry> importedItems = new ArrayList<>();

        if (sheet.spells != null) {
            for (CharacterSheet.SpellItem sp : sheet.spells) {
                if (sp == null || sp.name == null || sp.name.trim().isEmpty()) continue;
                String sub = (sp.school != null && !sp.school.trim().isEmpty())
                        ? sp.school.trim()
                        : ("Niv. " + sp.level);
                String notes = sp.notes != null ? sp.notes.trim() : "";
                importedItems.add(new CompendiumRepository.Entry(
                        "imp_spell_" + sheet.id + "_" + sp.name.toLowerCase(Locale.ROOT).replaceAll("\\W+", "_"),
                        CompendiumRepository.Category.SPELLS,
                        sp.name.trim(),
                        sub,
                        sp.level,
                        notes,
                        notes,
                        Arrays.asList("import", sheet.name)
                ));
            }
        }

        if (sheet.features != null) {
            for (CharacterSheet.FeatureItem f : sheet.features) {
                if (f == null || f.name == null || f.name.trim().isEmpty()) continue;
                String src = f.source != null ? f.source.trim() : "";
                String desc = f.desc != null ? f.desc.trim() : "";
                importedItems.add(new CompendiumRepository.Entry(
                        "imp_feat_" + sheet.id + "_" + f.name.toLowerCase(Locale.ROOT).replaceAll("\\W+", "_"),
                        CompendiumRepository.Category.FEATURES,
                        f.name.trim(),
                        src,
                        0,
                        desc,
                        desc,
                        Arrays.asList("import", sheet.name)
                ));
            }
        }

        if (sheet.equipment != null) {
            for (CharacterSheet.EquipmentItem eq : sheet.equipment) {
                if (eq == null || eq.name == null || eq.name.trim().isEmpty()) continue;
                importedItems.add(new CompendiumRepository.Entry(
                        "imp_eq_" + sheet.id + "_" + eq.name.toLowerCase(Locale.ROOT).replaceAll("\\W+", "_"),
                        CompendiumRepository.Category.EQUIPMENT,
                        eq.name.trim(),
                        "Quantité importée : " + eq.qty,
                        0,
                        eq.name.trim() + " (x" + eq.qty + ")",
                        "Objet présent sur la fiche importée : " + sheet.name,
                        Arrays.asList("import", sheet.name)
                ));
            }
        }

        appendEntries(importedItems);
    }

    private static String readStringField(Object target, String fieldName, String fallback) {
        if (target == null) return fallback;
        try {
            Field f = target.getClass().getField(fieldName);
            Object val = f.get(target);
            return val != null ? String.valueOf(val) : fallback;
        } catch (NoSuchFieldException | IllegalAccessException ignored) {
            return fallback;
        }
    }

    private static int readIntField(Object target, String fieldName, int fallback) {
        if (target == null) return fallback;
        try {
            Field f = target.getClass().getField(fieldName);
            Object val = f.get(target);
            if (val instanceof Number) return ((Number) val).intValue();
            if (val != null) return Integer.parseInt(String.valueOf(val).trim());
            return fallback;
        } catch (NoSuchFieldException | IllegalAccessException | NumberFormatException ignored) {
            return fallback;
        }
    }

    private void refreshCategoryButtons() {
        CompendiumRepository.Category[] cats = CompendiumRepository.Category.values();
        for (int i = 0; i < categoryButtons.size() && i < cats.length; i++) {
            boolean active = selectedCategory == cats[i];
            categoryButtons.get(i).setBackground(R20UiFactory.roundedBox(
                    getContext(),
                    active ? R20UiFactory.COLOR_R20_RED : 0xFF27272A,
                    0xFF3F3F46,
                    1,
                    8
            ));
        }
    }

    private void searchOpen5eSpells(String query) {
        String trimmed = query != null ? query.trim() : "";
        if (trimmed.isEmpty()) {
            Toast.makeText(getContext(), "Saisissez un nom de sort pour Open5e", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(getContext(), "Recherche Open5e...", Toast.LENGTH_SHORT).show();
        Open5eSpellImporter.searchSpellsAsync(trimmed, new Open5eSpellImporter.ImportCallback() {
            @Override
            public void onSuccess(List<Open5eSpellImporter.SpellEntry> apiSpells) {
                List<CompendiumRepository.Entry> mapped = new ArrayList<>();
                for (Open5eSpellImporter.SpellEntry sp : apiSpells) {
                    String sub = (sp.school.isEmpty() ? "Sort" : sp.school) + " • Niv. " + sp.level;
                    String sum = sp.buildMetaSummary();
                    String det = sp.buildFullDetails();
                    String idKey = !sp.slug.isEmpty()
                            ? "open5e_" + sp.slug.toLowerCase(Locale.ROOT).replaceAll("\\W+", "_")
                            : "open5e_" + sp.name.toLowerCase(Locale.ROOT).replaceAll("\\W+", "_") + "_" + sp.level;
                    mapped.add(new CompendiumRepository.Entry(
                            idKey,
                            CompendiumRepository.Category.SPELLS,
                            sp.name,
                            sub,
                            sp.level,
                            sum,
                            det,
                            Arrays.asList("open5e", "sort", "niv" + sp.level)
                    ));
                }
                if (!mapped.isEmpty()) {
                    appendEntries(mapped);
                    selectedCategory = CompendiumRepository.Category.SPELLS;
                    refreshCategoryButtons();
                    renderList();
                }
                Toast.makeText(
                        getContext(),
                        mapped.size() + " sort(s) trouvé(s) sur Open5e",
                        Toast.LENGTH_SHORT
                ).show();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(
                        getContext(),
                        "Erreur Open5e : " + message,
                        Toast.LENGTH_SHORT
                ).show();
            }
        });
    }

    private void renderList() {
        listContainer.removeAllViews();
        List<CompendiumRepository.Entry> all = new ArrayList<>(entryMap.values());
        List<CompendiumRepository.Entry> visible = CompendiumRepository.filter(all, selectedCategory, searchQuery);
        tvCount.setText(visible.size() + " entrée(s) affichée(s) / " + all.size() + " au total");
        int pad = R20UiFactory.dp(getContext(), 10);

        for (CompendiumRepository.Entry item : visible) {
            LinearLayout card = new LinearLayout(getContext());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(pad, pad, pad, pad);
            card.setBackground(R20UiFactory.roundedBox(getContext(), 0xFF18181B, 0xFF3F3F46, 1, 10));
            LayoutParams lp = new LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = R20UiFactory.dp(getContext(), 8);

            TextView tvTitle = new TextView(getContext());
            tvTitle.setText(item.name + "  [" + item.category.label + "]");
            tvTitle.setTextColor(Color.WHITE);
            tvTitle.setTextSize(13.5f);
            tvTitle.setTypeface(null, Typeface.BOLD);
            card.addView(tvTitle);

            if (!item.subtitle.isEmpty()) {
                TextView tvSub = new TextView(getContext());
                tvSub.setText(item.subtitle);
                tvSub.setTextColor(0xFFF87171);
                tvSub.setTextSize(11.5f);
                card.addView(tvSub);
            }

            String summaryText = !item.summary.isEmpty()
                    ? item.summary
                    : (item.category == CompendiumRepository.Category.SPELLS
                    ? "Sort de niveau " + item.level + " • Touchez pour charger toutes les données Open5e"
                    : item.subtitle);

            TextView tvSum = new TextView(getContext());
            tvSum.setText(summaryText);
            tvSum.setTextColor(0xFFE4E4E7);
            tvSum.setTextSize(12f);
            tvSum.setPadding(0, R20UiFactory.dp(getContext(), 4), 0, 0);
            card.addView(tvSum);

            if (!item.details.isEmpty()) {
                TextView tvDet = new TextView(getContext());
                tvDet.setText(item.details);
                tvDet.setTextColor(0xFFA1A1AA);
                tvDet.setTextSize(11.5f);
                tvDet.setPadding(0, R20UiFactory.dp(getContext(), 4), 0, R20UiFactory.dp(getContext(), 6));
                card.addView(tvDet);
            } else if (item.category == CompendiumRepository.Category.SPELLS) {
                card.setOnClickListener(v -> {
                    String cleanName = item.name.replaceAll("\\s*\\(.*?\\)\\s*$", "").trim();
                    searchOpen5eSpells(cleanName.isEmpty() ? item.name : cleanName);
                });
            }

            if (item.isAddableSpell() && onSpellAddedListener != null) {
                Button btnAddSpell = R20UiFactory.createPillButton(
                        getContext(), "+ Ajouter à ma fiche", 0xFF27272A, Color.WHITE, 0xFF52525B);
                btnAddSpell.setOnClickListener(v -> {
                    CharacterSheet.SpellItem spell = new CharacterSheet.SpellItem(
                            item.level,
                            item.name,
                            item.subtitle,
                            !item.details.isEmpty() ? item.details : item.summary
                    );
                    onSpellAddedListener.onSpellAdded(spell);
                    Toast.makeText(getContext(), item.name + " ajouté à la fiche", Toast.LENGTH_SHORT).show();
                });
                card.addView(btnAddSpell);
            }

            listContainer.addView(card, lp);
        }
    }}