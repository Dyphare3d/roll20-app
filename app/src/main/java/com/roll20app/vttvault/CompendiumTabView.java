package com.roll20app.vttvault;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;

/**
 * Onglet Compendium « hors joueur » : consultation hors ligne (favoris épinglés, homebrew,
 * cache Open5e), filtres multicritères mémorisés par fiche et recherche hybride
 * (résultats locaux immédiats, enrichis par Open5e en arrière-plan avec debounce et annulation).
 * Toutes les méthodes publiques doivent être appelées depuis le thread principal.
 */
public class CompendiumTabView extends ScrollView {

    public interface OnSpellAddedListener {
        void onSpellAdded(CharacterSheet.SpellItem spellItem);
    }

    /** Hôte (MainActivity) : resynchronisation forcée et persistance de l'état des filtres. */
    public interface Host {
        void onForceResync();
        void onCompendiumStateChanged();
    }

    static final int MAX_RENDERED = 150;
    /** Rendu incrémental : 40 cartes par page (≈ 45 ms) au lieu de 150 d'un coup (≈ 170 ms). */
    static final int PAGE_SIZE = 40;
    private int renderLimit = PAGE_SIZE;
    private List<CompendiumRepository.Entry> lastVisible = java.util.Collections.emptyList();
    /** Cartes actuellement affichées (lu par les tests instrumentés). */
    int renderedCards = 0;
    private View moreFooter;
    private static final long SEARCH_DEBOUNCE_MS = 350;
    /** Rendu local regroupé : une seule passe filtre + cartes par rafale de frappes. */
    static final long LOCAL_RENDER_DELAY_MS = 120;
    /** Nombre de rendus de liste (diagnostic de performance, lu par les tests instrumentés). */
    int renderCount = 0;
    private final Runnable localRender = () -> {
        renderList();
        persistState();
    };
    private static final int MIN_REMOTE_QUERY = 3;

    private final OnSpellAddedListener onSpellAddedListener;
    private final Map<String, CompendiumRepository.Entry> entryMap = new LinkedHashMap<>();
    private final Map<String, CompendiumRepository.Entry> homebrewMap = new LinkedHashMap<>();
    private final Map<String, CompendiumRepository.Entry> favorites = new LinkedHashMap<>();
    private final List<Button> categoryButtons = new ArrayList<>();
    private final LinearLayout listContainer;
    private final TextView tvCount;
    private final TextView tvStatus;
    private final TextView tvFreshness;
    private final EditText inputSearch;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());

    private Button chipFavorites;
    private Button chipLevel;
    private Button chipSchool;
    private Button chipConcentration;
    private Button chipRitual;
    private Button chipMyClass;
    private Button chipOrigin;

    private CompendiumRepository.Category selectedCategory = CompendiumRepository.Category.ALL;
    private String searchQuery = "";
    private int levelFilter = -1;
    private String schoolFilter = "";
    private boolean concentrationOnly = false;
    private boolean ritualOnly = false;
    private boolean classCompatibleOnly = false;
    private boolean favoritesOnly = false;
    private final Set<String> originFilters = new LinkedHashSet<>();

    private Host host;
    private CharacterSheet activeSheet;
    private boolean suppressWatcher = false;
    private long lastSyncTimestamp = 0L;
    private String syncSource = OnlineCompendiumSync.SOURCE_FALLBACK;

    private Runnable pendingDebounce;
    private Future<?> pendingSearch;
    /** Jeton de génération : les réponses Open5e périmées sont ignorées (voir RequestGate). */
    private final RequestGate searchGate = new RequestGate();

    /** Constructeur utilisé par les outils (aperçu) : sans ajout de sort vers la fiche. */
    public CompendiumTabView(Context context) {
        this(context, null);
    }

    /** I/O de l'onglet (relecture du homebrew après import d'un pack) hors du thread UI. */
    private static final java.util.concurrent.ExecutorService DISK = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "compendium-disk");
        t.setDaemon(true);
        return t;
    });

    public CompendiumTabView(Context context, OnSpellAddedListener onSpellAddedListener) {
        super(context);
        this.onSpellAddedListener = onSpellAddedListener;

        for (CompendiumRepository.Entry e : CompendiumRepository.getAllEntries()) {
            putEntry(e);
        }
        appendSubclassEntries();
        favorites.putAll(CompendiumStore.loadFavorites(context));
        // Les favoris (copie complète) restent consultables sans réseau.
        for (CompendiumRepository.Entry e : favorites.values()) putEntry(e);
        reloadHomebrew();

        setFillViewport(true);
        setBackgroundColor(Parchment.BG);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = R20UiFactory.dp(context, 12);
        root.setPadding(pad, pad, pad, R20UiFactory.dp(context, 24));

        TextView title = new TextView(context);
        title.setText("📖 COMPENDIUM — MODE HORS JOUEUR");
        title.setTextColor(Parchment.ACCENT);
        title.setTextSize(14f);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(context);
        subtitle.setText("Consultation libre hors joueur. Se met à jour à l'importation et à la synchronisation.");
        subtitle.setTextColor(Parchment.MUTED);
        subtitle.setTextSize(11.5f);
        subtitle.setPadding(0, R20UiFactory.dp(context, 4), 0, R20UiFactory.dp(context, 4));
        root.addView(subtitle);

        LinearLayout freshRow = new LinearLayout(context);
        freshRow.setOrientation(LinearLayout.HORIZONTAL);
        freshRow.setGravity(Gravity.CENTER_VERTICAL);
        tvFreshness = new TextView(context);
        tvFreshness.setTextColor(Parchment.HINT);
        tvFreshness.setTextSize(11f);
        freshRow.addView(tvFreshness, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button btnResync = R20UiFactory.createPillButton(context, "⟳ Forcer la resynchro", Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
        btnResync.setTextSize(10.5f);
        btnResync.setOnClickListener(v -> {
            if (!CompendiumStore.isOnline(getContext())) {
                Toast.makeText(getContext(), "Hors ligne : resynchronisation impossible, cache conservé", Toast.LENGTH_SHORT).show();
                return;
            }
            if (host != null) {
                tvFreshness.setText("⏳ Synchronisation Open5e en cours…");
                host.onForceResync();
            }
        });
        freshRow.addView(btnResync);
        root.addView(freshRow);

        LinearLayout searchBar = new LinearLayout(context);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setPadding(0, R20UiFactory.dp(context, 6), 0, 0);

        inputSearch = new EditText(context);
        inputSearch.setHint("Rechercher (sort, classe, race, objet...)");
        inputSearch.setTextColor(Parchment.INK);
        inputSearch.setHintTextColor(Parchment.HINT);
        inputSearch.setTextSize(12.5f);
        inputSearch.setSingleLine(true);
        inputSearch.setBackground(R20UiFactory.roundedBox(context, Parchment.CARD, Parchment.BORDER, 1, 8));
        int inPad = R20UiFactory.dp(context, 8);
        inputSearch.setPadding(inPad, inPad, inPad, inPad);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sLp.rightMargin = R20UiFactory.dp(context, 6);
        searchBar.addView(inputSearch, sLp);

        Button btnOpen5e = R20UiFactory.createPillButton(context, "Open5e", R20UiFactory.COLOR_R20_RED, Color.WHITE, Parchment.ACCENT_DARK);
        btnOpen5e.setOnClickListener(v -> searchOpen5eSpells(inputSearch.getText().toString()));
        LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        oLp.rightMargin = R20UiFactory.dp(context, 6);
        searchBar.addView(btnOpen5e, oLp);

        Button btnReset = R20UiFactory.createPillButton(context, "Tout", Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
        btnReset.setOnClickListener(v -> resetFilters());
        searchBar.addView(btnReset);
        root.addView(searchBar);

        tvStatus = new TextView(context);
        tvStatus.setTextColor(Parchment.GOLD_INK);
        tvStatus.setTextSize(11f);
        tvStatus.setVisibility(View.GONE);
        tvStatus.setPadding(0, R20UiFactory.dp(context, 4), 0, 0);
        root.addView(tvStatus);

        inputSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (suppressWatcher) return;
                searchQuery = s != null ? s.toString() : "";
                // Une frappe = un report du rendu : « boule de feu » (12 frappes) = 1 rendu au lieu de 12.
                uiHandler.removeCallbacks(localRender);
                uiHandler.postDelayed(localRender, LOCAL_RENDER_DELAY_MS);
                scheduleRemoteSearch();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        // Catégories
        HorizontalScrollView catScroll = new HorizontalScrollView(context);
        catScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout catRow = new LinearLayout(context);
        catRow.setOrientation(LinearLayout.HORIZONTAL);
        for (CompendiumRepository.Category cat : CompendiumRepository.Category.values()) {
            Button b = R20UiFactory.createPillButton(context, cat.label, Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
            Parchment.styleChip(context, b, selectedCategory == cat);
            b.setOnClickListener(v -> {
                selectedCategory = cat;
                onFiltersChanged();
            });
            categoryButtons.add(b);
            catRow.addView(b, chipLp(context));
        }
        catScroll.addView(catRow);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = R20UiFactory.dp(context, 8);
        root.addView(catScroll, cLp);

        // Filtres combinables
        HorizontalScrollView filterScroll = new HorizontalScrollView(context);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filterRow = new LinearLayout(context);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        chipFavorites = addChip(filterRow, "★ Favoris", v -> {
            favoritesOnly = !favoritesOnly;
            onFiltersChanged();
        });
        chipLevel = addChip(filterRow, "Niveau", v -> pickLevel());
        chipSchool = addChip(filterRow, "École", v -> pickSchool());
        chipConcentration = addChip(filterRow, "Concentration", v -> {
            concentrationOnly = !concentrationOnly;
            onFiltersChanged();
        });
        chipRitual = addChip(filterRow, "Rituel", v -> {
            ritualOnly = !ritualOnly;
            onFiltersChanged();
        });
        chipMyClass = addChip(filterRow, "Ma classe", v -> {
            if (!classCompatibleOnly && sheetClassAliases().isEmpty()) {
                Toast.makeText(getContext(), "Aucune classe sur la fiche active", Toast.LENGTH_SHORT).show();
                return;
            }
            classCompatibleOnly = !classCompatibleOnly;
            onFiltersChanged();
        });
        chipOrigin = addChip(filterRow, "Origine", v -> pickOrigins());
        filterScroll.addView(filterRow);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.topMargin = R20UiFactory.dp(context, 6);
        root.addView(filterScroll, fLp);

        Button btnCreate = R20UiFactory.createDashedAddButton(context, "+ Créer une entrée (Homebrew)", Parchment.ACCENT);
        btnCreate.setOnClickListener(v -> showHomebrewEditor(null));
        root.addView(btnCreate);

        tvCount = new TextView(context);
        tvCount.setTextColor(Parchment.HINT);
        tvCount.setTextSize(11f);
        tvCount.setPadding(0, R20UiFactory.dp(context, 6), 0, R20UiFactory.dp(context, 6));
        root.addView(tvCount);

        listContainer = new LinearLayout(context);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(listContainer);

        addView(root, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        refreshFreshness();
        refreshFilterChips();
        renderList();
    }

    // ------------------------------------------------------------------------------------------
    // Liaison avec l'hôte et la fiche active
    // ------------------------------------------------------------------------------------------

    public void setHost(Host host) {
        this.host = host;
    }

    /** Fiche active : ses filtres sont restaurés, et chaque changement y est mémorisé. */
    public void bindSheet(CharacterSheet sheet) {
        this.activeSheet = sheet;
        syncStateFromSheet(sheet);
    }

    /** Métadonnées du cache Open5e (affichage « Synchro il y a … • Hors ligne »). */
    public void setSyncInfo(long lastSyncTimestamp, String source) {
        this.lastSyncTimestamp = Math.max(0L, lastSyncTimestamp);
        this.syncSource = source != null ? source : OnlineCompendiumSync.SOURCE_FALLBACK;
        refreshFreshness();
    }

    /** Rétablit l'indicateur de fraîcheur (ex. après un échec de resynchronisation). */
    public void refreshFreshness() {
        boolean online = CompendiumStore.isOnline(getContext());
        String age = CompendiumStore.formatAge(lastSyncTimestamp, System.currentTimeMillis());
        String src = OnlineCompendiumSync.SOURCE_OPEN5E.equals(syncSource) ? "" : " • données embarquées";
        tvFreshness.setText("Synchro " + age + " • " + (online ? "En ligne" : "Hors ligne") + src);
    }

    /**
     * Recopie l'état courant de l'onglet (catégorie, recherche, filtres) dans la fiche, pour qu'un
     * {@link #syncStateFromSheet(CharacterSheet)} ultérieur ne réinitialise pas les filtres actifs
     * (ex. fiche fraîchement importée dont l'état est par défaut).
     */
    public void exportStateToSheet(CharacterSheet sheet) {
        if (sheet == null || sheet.compendiumState == null) return;
        CharacterSheet.CompendiumBrowserState st = sheet.compendiumState;
        st.searchQuery = searchQuery != null ? searchQuery : "";
        CharacterSheet.CompendiumCategory mapped = CharacterSheet.CompendiumCategory.ALL;
        if (selectedCategory != null) {
            try {
                mapped = CharacterSheet.CompendiumCategory.valueOf(selectedCategory.name());
            } catch (IllegalArgumentException ignored) {}
        }
        st.activeCategory = mapped;
        st.levelFilter = levelFilter;
        st.schoolFilter = schoolFilter;
        st.concentrationOnly = concentrationOnly;
        st.ritualOnly = ritualOnly;
        st.classCompatibleOnly = classCompatibleOnly;
        st.favoritesOnly = favoritesOnly;
        st.originFilters.clear();
        st.originFilters.addAll(originFilters);
    }

    public void syncStateFromSheet(CharacterSheet sheet) {
        if (sheet == null || sheet.compendiumState == null) return;
        CharacterSheet.CompendiumBrowserState st = sheet.compendiumState;
        this.searchQuery = st.searchQuery != null ? st.searchQuery : "";
        if (!searchQuery.contentEquals(inputSearch.getText())) {
            suppressWatcher = true;
            try {
                inputSearch.setText(searchQuery);
            } finally {
                suppressWatcher = false;
            }
        }
        if (st.activeCategory != null) {
            switch (st.activeCategory) {
                case SPELLS: selectedCategory = CompendiumRepository.Category.SPELLS; break;
                case FEATURES: selectedCategory = CompendiumRepository.Category.FEATURES; break;
                case EQUIPMENT: selectedCategory = CompendiumRepository.Category.EQUIPMENT; break;
                case CLASSES: selectedCategory = CompendiumRepository.Category.CLASSES; break;
                case RACES: selectedCategory = CompendiumRepository.Category.RACES; break;
                default: selectedCategory = CompendiumRepository.Category.ALL; break;
            }
        }
        levelFilter = Math.max(-1, Math.min(9, st.levelFilter));
        schoolFilter = st.schoolFilter != null ? st.schoolFilter : "";
        concentrationOnly = st.concentrationOnly;
        ritualOnly = st.ritualOnly;
        classCompatibleOnly = st.classCompatibleOnly;
        favoritesOnly = st.favoritesOnly;
        originFilters.clear();
        originFilters.addAll(st.originFilters);
        refreshCategoryButtons();
        refreshFilterChips();
        renderList();
    }

    private void onFiltersChanged() {
        refreshCategoryButtons();
        refreshFilterChips();
        renderList();
        persistState();
    }

    private void persistState() {
        if (activeSheet == null) return;
        exportStateToSheet(activeSheet);
        if (host != null) host.onCompendiumStateChanged();
    }

    private void resetFilters() {
        suppressWatcher = true;
        try {
            inputSearch.setText("");
        } finally {
            suppressWatcher = false;
        }
        cancelRemoteSearch();
        tvStatus.setVisibility(View.GONE);
        searchQuery = "";
        selectedCategory = CompendiumRepository.Category.ALL;
        levelFilter = -1;
        schoolFilter = "";
        concentrationOnly = false;
        ritualOnly = false;
        classCompatibleOnly = false;
        favoritesOnly = false;
        originFilters.clear();
        onFiltersChanged();
    }

    // ------------------------------------------------------------------------------------------
    // Données
    // ------------------------------------------------------------------------------------------

    /** Délègue à la clé canonique unique du dépôt pour éviter toute divergence. */
    private String canonicalKey(CompendiumRepository.Entry entry) {
        return entry.canonicalKey();
    }

    private void putEntry(CompendiumRepository.Entry entry) {
        if (entry == null || entry.name == null || entry.name.trim().isEmpty()) return;
        String key = canonicalKey(entry);
        boolean existed = entryMap.containsKey(key);
        CompendiumRepository.Entry merged = CompendiumRepository.mergeInto(entryMap, entry);
        if (merged == null) return;
        if (existed && favorites.containsKey(key)) {
            favorites.put(key, merged);
            CompendiumStore.refreshFavoriteCopy(getContext(), merged);
        }
    }

    /** Recharge les entrées homebrew (ex. après import d'un pack) et réaffiche la liste. */
    public void refreshHomebrew() {
        final Context app = getContext().getApplicationContext();
        DISK.execute(() -> {
            List<CompendiumRepository.Entry> hb = CompendiumStore.loadHomebrew(app);
            uiHandler.post(() -> {
                applyHomebrew(hb);
                renderList();
            });
        });
    }

    private void reloadHomebrew() {
        applyHomebrew(CompendiumStore.loadHomebrew(getContext()));
    }

    private void applyHomebrew(List<CompendiumRepository.Entry> hb) {
        homebrewMap.clear();
        for (CompendiumRepository.Entry e : hb) {
            homebrewMap.put(canonicalKey(e), e);
        }
        // Sous-classes homebrew rattachées à une classe : utilisables dans la montée de niveau.
        Dnd5eCompendium.setExternalSubclasses("homebrew", CompendiumRepository.subclassDefsFromEntries(hb));
    }

    /** Sous-classes connues (classe parente + niveau de déblocage), en lecture seule dans la catégorie Classes. */
    private void appendSubclassEntries() {
        // Seules les tables embarquées : les homebrew de l'appareil ont déjà leur propre entrée,
        // les archétypes Open5e sont ajoutés par updateFromCompendiumBundle.
        for (Dnd5eCompendium.SubclassDefinition d : Dnd5eCompendium.getEmbeddedSubclasses()) {
            putEntry(CompendiumRepository.subclassToEntry(d));
        }
    }

    /** Toutes les entrées affichables : base fusionnée, surchargée par les créations homebrew. */
    private List<CompendiumRepository.Entry> allEntries() {
        return CompendiumRepository.combineWithHomebrew(entryMap, homebrewMap);
    }

    public void appendEntries(List<CompendiumRepository.Entry> extraEntries) {
        if (extraEntries == null || extraEntries.isEmpty()) return;
        for (CompendiumRepository.Entry e : extraEntries) {
            putEntry(e);
        }
        renderList();
    }

    /** Entrées dérivées d'un paquet compendium, préparées hors du thread UI (aucune vue, aucun état partagé). */
    public static final class PreparedBundle {
        final List<CompendiumRepository.Entry> spells = new ArrayList<>();
        final List<CompendiumRepository.Entry> rest = new ArrayList<>();
    }

    /** Construit les entrées (sorts, classes, races) d'un paquet ; fonction pure, appelable depuis un thread de fond. */
    public static PreparedBundle prepareBundle(OnlineCompendiumSync.CompendiumBundle bundle) {
        PreparedBundle out = new PreparedBundle();
        if (bundle == null) return out;
        for (OnlineCompendiumSync.RemoteSpell sp : bundle.spells) {
            if (sp == null || sp.name == null || sp.name.trim().isEmpty()) continue;
            String school = (sp.school != null && !sp.school.trim().isEmpty()) ? sp.school.trim() : "Sort";
            String summary = sp.summary != null ? sp.summary.trim() : "";
            List<String> tags = new ArrayList<>(Arrays.asList("open5e", "sort", "niv" + sp.level));
            if (sp.classes != null && !sp.classes.isEmpty()) {
                tags.add("classes: " + String.join(", ", sp.classes));
            }
            out.spells.add(new CompendiumRepository.Entry(
                    "sync_spell_" + slugify(sp.name) + "_" + sp.level,
                    CompendiumRepository.Category.SPELLS,
                    sp.name.trim(),
                    school + " • Niv. " + sp.level,
                    sp.level,
                    summary,
                    summary,
                    tags
            ));
        }

        for (String clsName : bundle.classNames) {
            if (clsName == null || clsName.trim().isEmpty()) continue;
            String clean = clsName.trim();
            Integer hd = bundle.classHitDice.get(clean);
            String sub = hd != null && hd > 0 ? "Dé de vie : d" + hd : "Classe D&D 5e";
            out.rest.add(new CompendiumRepository.Entry(
                    "sync_cls_" + slugify(clean),
                    CompendiumRepository.Category.CLASSES,
                    clean,
                    sub,
                    1,
                    "Classe synchronisée dans le compendium.",
                    "Consultation libre en mode hors joueur.",
                    Arrays.asList("classe", "open5e")
            ));
        }

        for (OnlineCompendiumSync.RemoteRace r : bundle.races) {
            if (r == null || r.name == null || r.name.trim().isEmpty()) continue;
            String sum = r.summary != null ? r.summary.trim() : "Race / Historique D&D 5e";
            out.rest.add(new CompendiumRepository.Entry(
                    "sync_race_" + slugify(r.name),
                    CompendiumRepository.Category.RACES,
                    r.name.trim(),
                    "Race / Historique D&D 5e",
                    0,
                    sum,
                    sum,
                    Arrays.asList("race", "open5e")
            ));
        }

        // Pré-calcul des caches (texte de recherche, clé) pour que le filtrage soit instantané.
        for (CompendiumRepository.Entry e : out.spells) { e.searchText(); e.canonicalKey(); }
        for (CompendiumRepository.Entry e : out.rest) { e.searchText(); e.canonicalKey(); }
        return out;
    }

    public void updateFromCompendiumBundle(OnlineCompendiumSync.CompendiumBundle bundle) {
        applyPreparedBundle(bundle, prepareBundle(bundle));
    }

    /** Thread UI : enregistre les archétypes Open5e puis fusionne les entrées préparées. */
    public void applyPreparedBundle(OnlineCompendiumSync.CompendiumBundle bundle, PreparedBundle prepared) {
        if (bundle == null) return;
        if (prepared == null) prepared = prepareBundle(bundle);
        setSyncInfo(bundle.lastSyncTimestamp, bundle.source);
        List<CompendiumRepository.Entry> additions = new ArrayList<>(prepared.spells);

        // Archétypes Open5e : registre des sous-classes puis fiches de compendium.
        OnlineCompendiumSync.registerArchetypes(bundle);
        for (Dnd5eCompendium.SubclassDefinition d : Dnd5eCompendium.getAllSubclasses()) {
            if (Dnd5eCompendium.SubclassDefinition.SOURCE_OPEN5E.equals(d.source)) {
                additions.add(CompendiumRepository.subclassToEntry(d));
            }
        }
        additions.addAll(prepared.rest);
        appendEntries(additions);
    }

    public void appendFromCharacterSheet(CharacterSheet sheet) {
        if (sheet == null) return;
        List<CompendiumRepository.Entry> importedItems = new ArrayList<>();
        String sheetTag = (sheet.name != null && !sheet.name.trim().isEmpty()) ? sheet.name.trim() : "fiche";

        for (CharacterSheet.SpellItem sp : sheet.spells) {
            if (sp == null || sp.name == null || sp.name.trim().isEmpty()) continue;
            String sub = (sp.school != null && !sp.school.trim().isEmpty()) ? sp.school.trim() : ("Niv. " + sp.level);
            String notes = sp.notes != null ? sp.notes.trim() : "";
            int lvl = Math.max(0, Math.min(9, sp.level));
            importedItems.add(new CompendiumRepository.Entry(
                    "imp_spell_" + slugify(sp.name) + "_" + lvl,
                    CompendiumRepository.Category.SPELLS,
                    sp.name.trim(),
                    sub,
                    lvl,
                    notes,
                    notes,
                    Arrays.asList("import", sheetTag)
            ));
        }

        for (CharacterSheet.FeatureItem f : sheet.features) {
            if (f == null || f.name == null || f.name.trim().isEmpty()) continue;
            String src = f.source != null ? f.source.trim() : "";
            String desc = f.desc != null ? f.desc.trim() : "";
            importedItems.add(new CompendiumRepository.Entry(
                    "imp_feat_" + slugify(f.name),
                    CompendiumRepository.Category.FEATURES,
                    f.name.trim(),
                    src,
                    0,
                    desc,
                    desc,
                    Arrays.asList("import", sheetTag)
            ));
        }

        for (CharacterSheet.EquipmentItem eq : sheet.equipment) {
            if (eq == null || eq.name == null || eq.name.trim().isEmpty()) continue;
            importedItems.add(new CompendiumRepository.Entry(
                    "imp_eq_" + slugify(eq.name),
                    CompendiumRepository.Category.EQUIPMENT,
                    eq.name.trim(),
                    "Quantité importée : " + eq.qty,
                    0,
                    eq.name.trim() + " (x" + eq.qty + ")",
                    "Objet présent sur la fiche importée : " + sheetTag,
                    Arrays.asList("import", sheetTag)
            ));
        }

        appendEntries(importedItems);
    }

    // ---- Diagnostics ----

    public Map<CompendiumRepository.Category, Integer> countByCategory() {
        Map<CompendiumRepository.Category, Integer> out = new EnumMap<>(CompendiumRepository.Category.class);
        for (CompendiumRepository.Entry e : allEntries()) {
            Integer prev = out.get(e.category);
            out.put(e.category, (prev != null ? prev : 0) + 1);
        }
        return out;
    }

    public int getFavoriteCount() {
        return favorites.size();
    }

    public int getHomebrewCount() {
        return homebrewMap.size();
    }

    // ------------------------------------------------------------------------------------------
    // Filtres
    // ------------------------------------------------------------------------------------------

    private static LinearLayout.LayoutParams chipLp(Context ctx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = R20UiFactory.dp(ctx, 6);
        return lp;
    }

    private Button addChip(LinearLayout row, String label, View.OnClickListener l) {
        Button b = R20UiFactory.createPillButton(getContext(), label, Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
        b.setTextSize(10.5f);
        b.setOnClickListener(l);
        row.addView(b, chipLp(getContext()));
        return b;
    }

    private void styleChip(Button b, boolean active, String text) {
        if (b == null) return;
        b.setText(text);
        Parchment.styleChip(getContext(), b, active);
    }

    private void refreshFilterChips() {
        styleChip(chipFavorites, favoritesOnly, "★ Favoris (" + favorites.size() + ")");
        styleChip(chipLevel, levelFilter >= 0, levelFilter < 0 ? "Niveau : tous" : (levelFilter == 0 ? "Tours" : "Niv. " + levelFilter));
        styleChip(chipSchool, !schoolFilter.isEmpty(), schoolFilter.isEmpty() ? "École : toutes" : schoolFilter);
        styleChip(chipConcentration, concentrationOnly, "Concentration");
        styleChip(chipRitual, ritualOnly, "Rituel");
        styleChip(chipMyClass, classCompatibleOnly, "Ma classe");
        String originText;
        if (originFilters.isEmpty()) {
            originText = "Origine : toutes";
        } else {
            List<String> labels = new ArrayList<>();
            for (String o : originFilters) {
                try {
                    labels.add(CompendiumRepository.Origin.valueOf(o).label);
                } catch (IllegalArgumentException ignored) {}
            }
            originText = String.join(" + ", labels);
        }
        styleChip(chipOrigin, !originFilters.isEmpty(), originText);
    }

    private void refreshCategoryButtons() {
        CompendiumRepository.Category[] cats = CompendiumRepository.Category.values();
        for (int i = 0; i < categoryButtons.size() && i < cats.length; i++) {
            boolean active = selectedCategory == cats[i];
            Parchment.styleChip(getContext(), categoryButtons.get(i), active);
        }
    }

    private void pickLevel() {
        String[] items = new String[11];
        items[0] = "Tous niveaux";
        items[1] = "Tours de magie (0)";
        for (int i = 1; i <= 9; i++) items[i + 1] = "Niveau " + i;
        new AlertDialog.Builder(getContext())
                .setTitle("Niveau de sort")
                .setSingleChoiceItems(items, levelFilter + 1, (d, which) -> {
                    levelFilter = which - 1;
                    d.dismiss();
                    onFiltersChanged();
                })
                .show();
    }

    private void pickSchool() {
        String[] items = new String[CompendiumRepository.SPELL_SCHOOLS.length + 1];
        items[0] = "Toutes les écoles";
        int checked = 0;
        for (int i = 0; i < CompendiumRepository.SPELL_SCHOOLS.length; i++) {
            items[i + 1] = CompendiumRepository.SPELL_SCHOOLS[i][0];
            if (items[i + 1].equalsIgnoreCase(schoolFilter)) checked = i + 1;
        }
        new AlertDialog.Builder(getContext())
                .setTitle("École de magie")
                .setSingleChoiceItems(items, checked, (d, which) -> {
                    schoolFilter = which == 0 ? "" : items[which];
                    d.dismiss();
                    onFiltersChanged();
                })
                .show();
    }

    private void pickOrigins() {
        CompendiumRepository.Origin[] origins = CompendiumRepository.Origin.values();
        String[] labels = new String[origins.length];
        boolean[] checked = new boolean[origins.length];
        for (int i = 0; i < origins.length; i++) {
            labels[i] = origins[i].label;
            checked[i] = originFilters.contains(origins[i].name());
        }
        new AlertDialog.Builder(getContext())
                .setTitle("Origine des entrées")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("Appliquer", (d, w) -> {
                    originFilters.clear();
                    for (int i = 0; i < origins.length; i++) if (checked[i]) originFilters.add(origins[i].name());
                    onFiltersChanged();
                })
                .setNeutralButton("Toutes", (d, w) -> {
                    originFilters.clear();
                    onFiltersChanged();
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    private List<String> sheetClassAliases() {
        Set<String> aliases = new LinkedHashSet<>();
        if (activeSheet == null) return new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (CharacterSheet.ClassLevelEntry e : activeSheet.classLevels) {
            if (e != null && e.className != null) names.add(e.className);
        }
        if (names.isEmpty() && activeSheet.clazz != null) names.add(activeSheet.clazz);
        for (String n : names) {
            String clean = n.trim().toLowerCase(Locale.ROOT);
            if (clean.isEmpty() || "classe".equals(clean)) continue;
            aliases.addAll(OnlineCompendiumSync.expandClassAliases(clean));
        }
        return new ArrayList<>(aliases);
    }

    private CharacterSheet.CompendiumBrowserState currentFilterState() {
        CharacterSheet.CompendiumBrowserState st = new CharacterSheet.CompendiumBrowserState();
        st.levelFilter = levelFilter;
        st.schoolFilter = schoolFilter;
        st.concentrationOnly = concentrationOnly;
        st.ritualOnly = ritualOnly;
        st.classCompatibleOnly = classCompatibleOnly;
        st.favoritesOnly = favoritesOnly;
        st.originFilters.addAll(originFilters);
        return st;
    }

    // ------------------------------------------------------------------------------------------
    // Recherche hybride locale + Open5e
    // ------------------------------------------------------------------------------------------

    private void scheduleRemoteSearch() {
        if (pendingDebounce != null) uiHandler.removeCallbacks(pendingDebounce);
        cancelRemoteSearch();
        final String q = searchQuery != null ? searchQuery.trim() : "";
        if (q.length() < MIN_REMOTE_QUERY) {
            tvStatus.setVisibility(View.GONE);
            return;
        }
        pendingDebounce = () -> startRemoteSearch(q, false);
        uiHandler.postDelayed(pendingDebounce, SEARCH_DEBOUNCE_MS);
    }

    private void cancelRemoteSearch() {
        searchGate.next();
        if (pendingSearch != null) {
            pendingSearch.cancel(true);
            pendingSearch = null;
        }
    }

    private void showStatus(String text) {
        tvStatus.setText(text);
        tvStatus.setVisibility(text == null || text.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void startRemoteSearch(String query, boolean manual) {
        if (!CompendiumStore.isOnline(getContext())) {
            showStatus("Hors ligne : résultats locaux uniquement");
            if (manual) Toast.makeText(getContext(), "Hors ligne : recherche Open5e indisponible", Toast.LENGTH_SHORT).show();
            return;
        }
        cancelRemoteSearch();
        final int generation = searchGate.current();
        showStatus("⏳ Open5e : recherche « " + query + " »…");
        pendingSearch = Open5eSpellImporter.searchSpellsCancellable(query, new Open5eSpellImporter.ImportCallback() {
            @Override
            public void onSuccess(List<Open5eSpellImporter.SpellEntry> apiSpells) {
                if (!searchGate.isCurrent(generation)) return; // requête obsolète
                pendingSearch = null;
                List<CompendiumRepository.Entry> mapped = mapOpen5eSpells(apiSpells);
                if (!mapped.isEmpty()) {
                    appendEntries(mapped);
                    if (manual) {
                        selectedCategory = CompendiumRepository.Category.SPELLS;
                        onFiltersChanged();
                    }
                }
                showStatus("Open5e : " + mapped.size() + " sort(s) pour « " + query + " »");
                if (manual) {
                    Toast.makeText(getContext(), mapped.size() + " sort(s) trouvé(s) sur Open5e", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onError(String message) {
                if (!searchGate.isCurrent(generation)) return;
                pendingSearch = null;
                showStatus("Open5e indisponible (" + message + ") : résultats locaux affichés");
                if (manual) Toast.makeText(getContext(), "Erreur Open5e : " + message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private List<CompendiumRepository.Entry> mapOpen5eSpells(List<Open5eSpellImporter.SpellEntry> apiSpells) {
        List<CompendiumRepository.Entry> mapped = new ArrayList<>();
        if (apiSpells == null) return mapped;
        for (Open5eSpellImporter.SpellEntry sp : apiSpells) {
            if (!Open5eSpellImporter.isValidSpell(sp)) continue;
            String sub = (sp.school.isEmpty() ? "Sort" : sp.school) + " • Niv. " + sp.level;
            String idKey = !sp.slug.isEmpty()
                    ? "open5e_" + slugify(sp.slug)
                    : "open5e_" + slugify(sp.name) + "_" + sp.level;
            List<String> tags = new ArrayList<>(Arrays.asList("open5e", "sort", "niv" + sp.level));
            if (sp.concentration) tags.add("concentration");
            if (sp.ritual) tags.add("rituel");
            if (!sp.classes.isEmpty()) tags.add("classes: " + sp.classes);
            mapped.add(new CompendiumRepository.Entry(
                    idKey,
                    CompendiumRepository.Category.SPELLS,
                    sp.name,
                    sub,
                    sp.level,
                    sp.buildMetaSummary(),
                    sp.buildFullDetails(),
                    tags
            ));
        }
        return mapped;
    }

    private void searchOpen5eSpells(String query) {
        String trimmed = query != null ? query.trim() : "";
        if (trimmed.isEmpty()) {
            Toast.makeText(getContext(), "Saisissez un nom de sort pour Open5e", Toast.LENGTH_SHORT).show();
            return;
        }
        if (pendingDebounce != null) uiHandler.removeCallbacks(pendingDebounce);
        startRemoteSearch(trimmed, true);
    }

    @Override
    protected void onDetachedFromWindow() {
        if (pendingDebounce != null) uiHandler.removeCallbacks(pendingDebounce);
        uiHandler.removeCallbacks(localRender);
        cancelRemoteSearch();
        super.onDetachedFromWindow();
    }

    // ------------------------------------------------------------------------------------------
    // Homebrew
    // ------------------------------------------------------------------------------------------

    private static final CompendiumRepository.Category[] HOMEBREW_CATEGORIES = {
            CompendiumRepository.Category.SPELLS,
            CompendiumRepository.Category.FEATURES,
            CompendiumRepository.Category.EQUIPMENT,
            CompendiumRepository.Category.CLASSES,
            CompendiumRepository.Category.RACES
    };

    private EditText dialogField(LinearLayout parent, String hint, String value, int inputType) {
        EditText ed = new EditText(getContext());
        ed.setHint(hint);
        ed.setInputType(inputType);
        ed.setText(value != null ? value : "");
        ed.setTextSize(13f);
        parent.addView(ed);
        return ed;
    }

    /** Création (existing == null) ou modification d'une entrée homebrew. */
    private void showHomebrewEditor(CompendiumRepository.Entry existing) {
        Context ctx = getContext();
        LinearLayout form = new LinearLayout(ctx);
        form.setOrientation(LinearLayout.VERTICAL);
        int p = R20UiFactory.dp(ctx, 16);
        form.setPadding(p, R20UiFactory.dp(ctx, 8), p, 0);

        Spinner spCat = new Spinner(ctx);
        String[] catLabels = new String[HOMEBREW_CATEGORIES.length];
        int selected = 0;
        for (int i = 0; i < HOMEBREW_CATEGORIES.length; i++) {
            catLabels[i] = HOMEBREW_CATEGORIES[i].label;
            if (existing != null && existing.category == HOMEBREW_CATEGORIES[i]) selected = i;
        }
        spCat.setAdapter(new ArrayAdapter<>(ctx, android.R.layout.simple_spinner_dropdown_item, catLabels));
        spCat.setSelection(selected);
        form.addView(spCat);

        boolean existingIsSub = CompendiumRepository.isSubclassEntry(existing);
        EditText edName = dialogField(form, "Nom *",
                existing == null ? "" : existingIsSub ? CompendiumRepository.subclassNameOf(existing) : existing.name,
                InputType.TYPE_CLASS_TEXT);
        EditText edParent = dialogField(form, "Classe parente (sous-classe uniquement, ex. Clerc)",
                existingIsSub ? CompendiumRepository.parentClassOf(existing) : "", InputType.TYPE_CLASS_TEXT);
        TextView parentHint = new TextView(ctx);
        parentHint.setTextSize(11f);
        parentHint.setTextColor(Parchment.HINT);
        parentHint.setText("Catégorie Classes + classe parente = sous-classe homebrew. Le niveau ci-dessous est alors "
                + "le niveau de déblocage (vide = palier officiel de la classe, 3 pour une classe homebrew).");
        form.addView(parentHint);
        Runnable syncParentVisibility = () -> {
            boolean classes = HOMEBREW_CATEGORIES[Math.max(0, spCat.getSelectedItemPosition())] == CompendiumRepository.Category.CLASSES;
            edParent.setVisibility(classes ? View.VISIBLE : View.GONE);
            parentHint.setVisibility(classes ? View.VISIBLE : View.GONE);
        };
        spCat.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                syncParentVisibility.run();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        syncParentVisibility.run();
        EditText edLevel = dialogField(form, "Niveau (sort : 0 = tour de magie, 1 à 9)",
                existing != null ? String.valueOf(existing.level) : "", InputType.TYPE_CLASS_NUMBER);
        EditText edSub = dialogField(form, "Sous-titre (ex. Évocation • Niv. 2)", existing != null ? existing.subtitle : "", InputType.TYPE_CLASS_TEXT);
        EditText edSum = dialogField(form, "Résumé", existing != null ? existing.summary : "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        EditText edDet = dialogField(form, "Détails (portée, durée, dégâts…)", existing != null ? existing.details : "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        List<String> userTags = new ArrayList<>();
        if (existing != null) {
            for (String t : existing.tags) {
                if (CompendiumRepository.TAG_HOMEBREW.equalsIgnoreCase(t)) continue;
                if (existingIsSub && (CompendiumRepository.TAG_SUBCLASS.equalsIgnoreCase(t)
                        || t.toLowerCase(Locale.ROOT).startsWith(CompendiumRepository.TAG_PARENT_PREFIX)
                        || t.toLowerCase(Locale.ROOT).startsWith("classes:"))) continue;
                userTags.add(t);
            }
        }
        EditText edTags = dialogField(form, "Tags séparés par des virgules (ex. concentration, feu)",
                String.join(", ", userTags), InputType.TYPE_CLASS_TEXT);

        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(form);

        AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setTitle(existing == null ? "Nouvelle entrée homebrew" : "Modifier « " + existing.name + " »")
                .setView(scroll)
                .setPositiveButton("Enregistrer", null)
                .setNegativeButton("Annuler", null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = edName.getText().toString().trim();
            if (name.isEmpty()) {
                edName.setError("Nom obligatoire");
                return;
            }
            CompendiumRepository.Category cat = HOMEBREW_CATEGORIES[Math.max(0, spCat.getSelectedItemPosition())];
            int level = 0;
            String rawLevel = edLevel.getText().toString().trim();
            if (!rawLevel.isEmpty()) {
                try {
                    level = Integer.parseInt(rawLevel);
                } catch (NumberFormatException e) {
                    edLevel.setError("Nombre attendu");
                    return;
                }
            }
            if (cat == CompendiumRepository.Category.SPELLS && (level < 0 || level > 9)) {
                edLevel.setError("Niveau de sort entre 0 et 9");
                return;
            }
            String parentClass = cat == CompendiumRepository.Category.CLASSES ? edParent.getText().toString().trim() : "";
            boolean isSub = !parentClass.isEmpty();
            if (isSub) {
                parentClass = Dnd5eCompendium.canonicalClassName(parentClass);
                if (rawLevel.isEmpty()) level = Dnd5eCompendium.getSubclassUnlockLevel(parentClass);
                if (level < 1 || level > 20) {
                    edLevel.setError("Niveau de déblocage entre 1 et 20");
                    return;
                }
                if (Dnd5eCompendium.isOfficialClass(parentClass)
                        && level != Dnd5eCompendium.getSubclassUnlockLevel(parentClass)) {
                    edLevel.setError("Palier officiel de " + parentClass + " : niveau "
                            + Dnd5eCompendium.getSubclassUnlockLevel(parentClass));
                    return;
                }
                name = CompendiumRepository.subclassDisplayName(parentClass, name);
            }
            level = Math.max(0, Math.min(20, level));
            String id = existing != null ? existing.id : CompendiumRepository.HOMEBREW_ID_PREFIX + System.currentTimeMillis();
            String key = CompendiumRepository.buildCanonicalKey(cat, name, level);
            CompendiumRepository.Entry clash = homebrewMap.get(key);
            if (clash != null && !clash.id.equals(id)) {
                edName.setError("Une entrée homebrew identique existe déjà (même catégorie, nom et niveau)");
                return;
            }
            List<String> tags = new ArrayList<>();
            for (String t : edTags.getText().toString().split(",")) {
                String tt = t.trim();
                if (!tt.isEmpty() && !tags.contains(tt)) tags.add(tt);
            }
            tags.add(CompendiumRepository.TAG_HOMEBREW);
            String subtitle = edSub.getText().toString().trim();
            if (isSub) {
                tags.add(CompendiumRepository.TAG_SUBCLASS);
                tags.add(CompendiumRepository.TAG_PARENT_PREFIX + parentClass);
                tags.add("classes: " + parentClass);
                if (subtitle.isEmpty()) {
                    subtitle = "Sous-classe de " + parentClass + " • déblocage niv. " + level + " • "
                            + Dnd5eCompendium.SubclassDefinition.SOURCE_HOMEBREW;
                }
            }
            CompendiumRepository.Entry entry = new CompendiumRepository.Entry(
                    id, cat, name, subtitle, level,
                    edSum.getText().toString().trim(), edDet.getText().toString().trim(), tags);
            CompendiumStore.saveHomebrew(getContext(), entry);
            reloadHomebrew();
            boolean overrides = entryMap.containsKey(key);
            renderList();
            Toast.makeText(getContext(),
                    (existing == null ? "Créé : " : "Modifié : ") + name
                            + (overrides ? " (remplace l'entrée existante du même nom)" : ""),
                    Toast.LENGTH_SHORT).show();
            dialog.dismiss();
        }));
        dialog.show();
    }

    private void confirmDeleteHomebrew(CompendiumRepository.Entry e) {
        new AlertDialog.Builder(getContext())
                .setTitle("Supprimer « " + e.name + " » ?")
                .setMessage("Cette entrée homebrew sera supprimée de cet appareil.")
                .setPositiveButton("Supprimer", (d, w) -> {
                    CompendiumStore.deleteHomebrew(getContext(), e.id);
                    String key = canonicalKey(e);
                    if (favorites.containsKey(key)) {
                        CompendiumStore.toggleFavorite(getContext(), e);
                        favorites.remove(key);
                    }
                    CompendiumRepository.Entry merged = entryMap.get(key);
                    if (merged != null && CompendiumRepository.originOf(merged) == CompendiumRepository.Origin.HOMEBREW) {
                        entryMap.remove(key);
                    }
                    reloadHomebrew();
                    refreshFilterChips();
                    renderList();
                })
                .setNegativeButton("Annuler", null)
                .show();
    }

    // ------------------------------------------------------------------------------------------
    // Rendu
    // ------------------------------------------------------------------------------------------

    /** Vrai si la liste doit être reconstruite au prochain affichage de l'onglet. */
    private static final java.util.regex.Pattern NON_WORD = java.util.regex.Pattern.compile("\\W+");

    /** Identifiant stable : minuscules, suites de caractères non alphanumériques -> « _ » (motif précompilé). */
    static String slugify(String s) {
        return NON_WORD.matcher(s.toLowerCase(Locale.ROOT)).replaceAll("_");
    }

    private boolean listDirty = true;

    /**
     * Rendu différé : tant que l'onglet Compendium est masqué (démarrage, autres onglets), on ne
     * construit aucune carte ; la liste est reconstruite une seule fois quand l'onglet devient visible.
     */
    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (listContainer != null && listDirty && visibility == VISIBLE && getVisibility() == VISIBLE
                && isAttachedToWindow()) {
            renderList();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (listContainer != null && listDirty && getVisibility() == VISIBLE) post(this::renderList);
    }

    /** Option d'affichage « Badges techniques » (lue à chaque rendu de liste). */
    private boolean showTechBadges = true;

    /** Fin (exclue) de la page suivante : bornée par le total et par {@link #MAX_RENDERED}. Pur, testable. */
    static int nextPageEnd(int rendered, int total) {
        return Math.max(0, Math.min(total, Math.min(MAX_RENDERED, rendered + PAGE_SIZE)));
    }

    /** Nouveau filtre / recherche : retour à la première page. */
    private void renderList() {
        renderList(false);
    }

    /** @param keepLimit conserve le nombre de cartes déjà dépliées (ex. : favori basculé en bas de liste) */
    private void renderList(boolean keepLimit) {
        if (!keepLimit) renderLimit = PAGE_SIZE;
        if (listContainer == null) return;
        if (getVisibility() != VISIBLE || !isAttachedToWindow()) {
            listDirty = true;
            return;
        }
        listDirty = false;
        long t0 = System.nanoTime();
        renderCount++;
        // Une seule préférence lue (et non toutes les options) à chaque rendu.
        showTechBadges = getContext().getSharedPreferences(UiOptions.PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(UiOptions.Flag.TECH_BADGES.prefKey(), UiOptions.Flag.TECH_BADGES.defaultValue);
        listContainer.removeAllViews();
        List<CompendiumRepository.Entry> all = allEntries();
        List<CompendiumRepository.Entry> visible = CompendiumRepository.filterAdvanced(
                all, selectedCategory, searchQuery, currentFilterState(), favorites.keySet(), sheetClassAliases());
        tvCount.setText(visible.size() + " entrée(s) affichée(s) / " + all.size() + " au total");
        lastVisible = visible;
        renderedCards = 0;
        moreFooter = null;
        appendCards(Math.max(PAGE_SIZE, Math.min(renderLimit, MAX_RENDERED)));
        android.util.Log.i("VTTPerf", "compendium : " + renderedCards + " carte(s) / " + visible.size()
                + " en " + ((System.nanoTime() - t0) / 1_000_000) + " ms");
    }

    /** Ajoute des cartes jusqu'à {@code limit} sans reconstruire celles déjà affichées. */
    private void appendCards(int limit) {
        if (listContainer == null) return;
        if (moreFooter != null) {
            listContainer.removeView(moreFooter);
            moreFooter = null;
        }
        int pad = R20UiFactory.dp(getContext(), 10);
        int end = Math.min(lastVisible.size(), Math.min(MAX_RENDERED, limit));
        for (int i = renderedCards; i < end; i++) listContainer.addView(buildCard(lastVisible.get(i), pad), cardLp());
        renderedCards = Math.max(renderedCards, end);
        renderLimit = Math.max(PAGE_SIZE, renderedCards);
        int remaining = lastVisible.size() - renderedCards;
        if (remaining <= 0) return;
        if (renderedCards < MAX_RENDERED) {
            int next = nextPageEnd(renderedCards, lastVisible.size()) - renderedCards;
            Button more = R20UiFactory.createPillButton(getContext(), "Afficher " + next + " de plus (" + remaining + " restante(s))",
                    Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
            more.setContentDescription("Afficher plus d'entrées du compendium");
            more.setOnClickListener(v -> {
                long t0 = System.nanoTime();
                appendCards(nextPageEnd(renderedCards, lastVisible.size()));
                android.util.Log.i("VTTPerf", "compendium (page suivante) : " + renderedCards + " carte(s) en "
                        + ((System.nanoTime() - t0) / 1_000_000) + " ms");
            });
            moreFooter = more;
            listContainer.addView(more, cardLp());
        } else {
            TextView more = new TextView(getContext());
            more.setText("… " + remaining + " entrée(s) de plus : affinez la recherche ou les filtres.");
            more.setTextColor(Parchment.HINT);
            more.setTextSize(11.5f);
            more.setGravity(Gravity.CENTER);
            more.setPadding(0, pad, 0, pad);
            moreFooter = more;
            listContainer.addView(more);
        }
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = R20UiFactory.dp(getContext(), 8);
        return lp;
    }

    private View buildCard(CompendiumRepository.Entry item, int pad) {
        Context ctx = getContext();
        String key = canonicalKey(item);
        boolean fav = favorites.containsKey(key);
        CompendiumRepository.Origin origin = CompendiumRepository.originOf(item);

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(pad, pad, pad, pad);
        card.setBackground(R20UiFactory.roundedBox(ctx, Parchment.CARD, fav ? Parchment.STAR : Parchment.BORDER, 1, 10));

        LinearLayout titleRow = new LinearLayout(ctx);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(item.name + "  [" + item.category.label + "]");
        tvTitle.setTextColor(Parchment.INK);
        tvTitle.setTextSize(13.5f);
        tvTitle.setTypeface(null, Typeface.BOLD);
        titleRow.addView(tvTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button star = R20UiFactory.createPillButton(ctx, fav ? "★" : "☆", Color.TRANSPARENT,
                fav ? Parchment.STAR : Parchment.HINT, Color.TRANSPARENT);
        star.setTextSize(16f);
        star.setContentDescription(fav ? "Retirer des favoris" : "Épingler en favori");
        star.setOnClickListener(v -> {
            boolean now = CompendiumStore.toggleFavorite(getContext(), item);
            if (now) favorites.put(key, item);
            else favorites.remove(key);
            refreshFilterChips();
            renderList(true);
            Toast.makeText(getContext(), now ? "Épinglé (disponible hors ligne)" : "Retiré des favoris", Toast.LENGTH_SHORT).show();
        });
        titleRow.addView(star);
        card.addView(titleRow);

        TextView tvOrigin = new TextView(ctx);
        tvOrigin.setText(origin.label);
        tvOrigin.setTextSize(10f);
        tvOrigin.setTypeface(null, Typeface.BOLD);
        tvOrigin.setTextColor(origin == CompendiumRepository.Origin.HOMEBREW ? Parchment.MAGIC_INK
                : origin == CompendiumRepository.Origin.OPEN5E ? Parchment.INFO_INK
                : origin == CompendiumRepository.Origin.IMPORTED ? Parchment.GREEN : Parchment.MUTED);
        if (showTechBadges && item.category == CompendiumRepository.Category.SPELLS) {
            String badges = (CompendiumRepository.isRitual(item) ? "  • RITUEL" : "")
                    + (CompendiumRepository.isConcentration(item) ? "  • CONCENTRATION" : "");
            if (!badges.isEmpty()) tvOrigin.setText(origin.label + badges);
        }
        card.addView(tvOrigin);

        if (!item.subtitle.isEmpty()) {
            TextView tvSub = new TextView(ctx);
            tvSub.setText(item.subtitle);
            tvSub.setTextColor(Parchment.ACCENT);
            tvSub.setTextSize(11.5f);
            card.addView(tvSub);
        }

        String summaryText = !item.summary.isEmpty()
                ? item.summary
                : (item.category == CompendiumRepository.Category.SPELLS
                ? "Sort de niveau " + item.level + " • Touchez pour charger toutes les données Open5e"
                : item.subtitle);
        TextView tvSum = new TextView(ctx);
        tvSum.setText(summaryText);
        tvSum.setTextColor(Parchment.INK);
        tvSum.setTextSize(12f);
        tvSum.setPadding(0, R20UiFactory.dp(ctx, 4), 0, 0);
        card.addView(tvSum);

        if (!item.details.isEmpty() && !item.details.equals(item.summary)) {
            TextView tvDet = new TextView(ctx);
            tvDet.setText(item.details);
            tvDet.setTextColor(Parchment.MUTED);
            tvDet.setTextSize(11.5f);
            tvDet.setPadding(0, R20UiFactory.dp(ctx, 4), 0, R20UiFactory.dp(ctx, 6));
            card.addView(tvDet);
        } else if (item.details.isEmpty() && item.category == CompendiumRepository.Category.SPELLS) {
            card.setOnClickListener(v -> {
                String cleanName = item.name.replaceAll("\\s*\\(.*?\\)\\s*$", "").trim();
                searchOpen5eSpells(cleanName.isEmpty() ? item.name : cleanName);
            });
        }

        LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        if (item.isAddableSpell() && onSpellAddedListener != null) {
            Button btnAddSpell = R20UiFactory.createPillButton(ctx, "+ Ajouter à ma fiche", Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
            btnAddSpell.setOnClickListener(v -> {
                CharacterSheet.SpellItem spell = new CharacterSheet.SpellItem(
                        item.level, item.name, item.subtitle, !item.details.isEmpty() ? item.details : item.summary);
                spell.ritual = CompendiumRepository.isRitual(item);
                spell.concentration = CompendiumRepository.isConcentration(item);
                onSpellAddedListener.onSpellAdded(spell);
                Toast.makeText(getContext(), item.name + " ajouté à la fiche", Toast.LENGTH_SHORT).show();
            });
            actions.addView(btnAddSpell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        if (origin == CompendiumRepository.Origin.HOMEBREW && homebrewMap.containsKey(key)) {
            Button edit = R20UiFactory.createPillButton(ctx, "✎ Modifier", Parchment.SURFACE, Parchment.INK, Parchment.BORDER);
            edit.setOnClickListener(v -> showHomebrewEditor(item));
            LinearLayout.LayoutParams eLp = chipLp(ctx);
            eLp.leftMargin = R20UiFactory.dp(ctx, 6);
            actions.addView(edit, eLp);
            Button del = R20UiFactory.createPillButton(ctx, "🗑", Parchment.SURFACE, Parchment.ACCENT, Parchment.BORDER);
            del.setContentDescription("Supprimer l'entrée homebrew");
            del.setOnClickListener(v -> confirmDeleteHomebrew(item));
            actions.addView(del);
        }
        if (actions.getChildCount() > 0) {
            actions.setPadding(0, R20UiFactory.dp(ctx, 6), 0, 0);
            card.addView(actions);
        }
        return card;
    }
}
