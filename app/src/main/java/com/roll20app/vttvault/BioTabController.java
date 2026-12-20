package com.roll20app.vttvault;

import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.util.function.Consumer;

/**
 * Onglet « Bio » : capacités et traits, personnalité, apparence et historique.
 * Extrait de {@link MainActivity} : l'état partagé (fiche courante, mode édition…) reste dans
 * l'activité, les vues propres à cette zone vivent ici.
 */
final class BioTabController {

    private final MainActivity a;
    LinearLayout featuresListContainer;

    BioTabController(MainActivity a) {
        this.a = a;
    }

    LinearLayout buildTraitsAndBioSection() {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);

        a.etTraits = addRpCard(col, "Traits de personnalité", s -> a.currentCharacter.traits = s);
        a.etIdeals = addRpCard(col, "Idéaux", s -> a.currentCharacter.ideals = s);
        a.etBonds = addRpCard(col, "Liens", s -> a.currentCharacter.bonds = s);
        a.etFlaws = addRpCard(col, "Défauts", s -> a.currentCharacter.flaws = s);

        LinearLayout featBox = R20UiFactory.createR20Box(a);
        featuresListContainer = new LinearLayout(a);
        featuresListContainer.setOrientation(LinearLayout.VERTICAL);
        featBox.addView(featuresListContainer);

        a.btnAddFeature = R20UiFactory.createDashedAddButton(a, "+ Ajouter une capacité / trait", R20UiFactory.COLOR_R20_RED);
        a.btnAddFeature.setOnClickListener(v -> {
            if (a.currentCharacter == null) return;
            a.currentCharacter.features.add(new CharacterSheet.FeatureItem("Nouvelle capacité", "Classe", ""));
            renderFeaturesList();
            a.persistCurrentCharacter();
        });
        featBox.addView(a.btnAddFeature);
        R20UiFactory.addBoxFooterTitle(a, featBox, "Capacités et traits");
        col.addView(featBox);

        a.etAppearance = addRpCard(col, "Apparence & Allure du personnage", s -> a.currentCharacter.appearance = s);
        a.etBackstory = addRpCard(col, "Histoire & Notes de campagne", s -> a.currentCharacter.backstory = s);

        return col;
    }

    EditText addRpCard(LinearLayout parent, String title, Consumer<String> setter) {
        LinearLayout box = R20UiFactory.createR20Box(a);
        EditText ed = R20UiFactory.createR20Input(
                a, title + "...",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                a.isEditMode,
                s -> {
                    if (!a.isBindingUI && a.currentCharacter != null) {
                        setter.accept(s);
                        a.persistCurrentCharacter();
                    }
                }
        );
        ed.setMinLines(2);
        box.addView(ed);
        R20UiFactory.addBoxFooterTitle(a, box, title);
        parent.addView(box);
        return ed;
    }

    void renderFeaturesList() {
        featuresListContainer.removeAllViews();
        if (a.currentCharacter == null) return;
        for (int i = 0; i < a.currentCharacter.features.size(); i++) {
            final int idx = i;
            CharacterSheet.FeatureItem f = a.currentCharacter.features.get(i);
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(
                    R20UiFactory.dp(a, 8), R20UiFactory.dp(a, 6),
                    R20UiFactory.dp(a, 8), R20UiFactory.dp(a, 6)
            );
            card.setBackground(R20UiFactory.roundedBox(a, Parchment.CARD, R20UiFactory.COLOR_BORDER_LIGHT, 1, 8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.bottomMargin = R20UiFactory.dp(a, 6);

            LinearLayout top = new LinearLayout(a);
            top.setOrientation(LinearLayout.HORIZONTAL);
            EditText nameEd = R20UiFactory.createR20Input(a, "Nom", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
                f.name = s;
                a.persistCurrentCharacter();
            });
            nameEd.setText(f.name);
            nameEd.setTypeface(null, Typeface.BOLD);
            top.addView(nameEd, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            EditText srcEd = R20UiFactory.createR20Input(a, "Source", InputType.TYPE_CLASS_TEXT, a.isEditMode, s -> {
                f.source = s;
                a.persistCurrentCharacter();
            });
            srcEd.setText(f.source);
            srcEd.setTextColor(R20UiFactory.COLOR_R20_RED);
            srcEd.setTextSize(11f);
            top.addView(srcEd);

            Button del = R20UiFactory.createPillButton(a, "✕", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Color.TRANSPARENT);
            del.setVisibility(a.isEditMode ? View.VISIBLE : View.GONE);
            del.setOnClickListener(v -> {
                a.currentCharacter.features.remove(idx);
                renderFeaturesList();
                a.persistCurrentCharacter();
            });
            top.addView(del);
            card.addView(top);

            EditText descEd = R20UiFactory.createR20Input(
                    a, "Description",
                    InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE,
                    a.isEditMode,
                    s -> {
                        f.desc = s;
                        a.persistCurrentCharacter();
                    }
            );
            descEd.setText(f.desc);
            descEd.setTextSize(11.5f);
            card.addView(descEd);

            if (f.usesMax > 0 || a.isEditMode) {
                LinearLayout usesRow = new LinearLayout(a);
                usesRow.setOrientation(LinearLayout.HORIZONTAL);
                usesRow.setGravity(Gravity.CENTER_VERTICAL);
                if (f.usesMax > 0) {
                    String rechargeLbl = CharacterSheet.FeatureItem.RECHARGE_SHORT.equals(f.recharge) ? " • repos court"
                            : CharacterSheet.FeatureItem.RECHARGE_LONG.equals(f.recharge) ? " • repos long" : "";
                    Button useBtn = R20UiFactory.createPillButton(a,
                            "Utiliser (" + f.usesCurrent + "/" + f.usesMax + rechargeLbl + ")",
                            f.usesCurrent > 0 ? R20UiFactory.COLOR_R20_RED_TINT : Parchment.SURFACE,
                            f.usesCurrent > 0 ? R20UiFactory.COLOR_R20_RED : R20UiFactory.COLOR_MUTED, Parchment.ACCENT_SOFT);
                    useBtn.setOnClickListener(v -> {
                        if (f.usesCurrent <= 0) {
                            Toast.makeText(a, "Plus de charge : attendez un repos", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        f.usesCurrent--;
                        a.currentCharacter.addLog("Utilise " + f.name + " (" + f.usesCurrent + "/" + f.usesMax + ")");
                        renderFeaturesList();
                        a.persistCurrentCharacter();
                    });
                    usesRow.addView(useBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                }
                Button gear = R20UiFactory.createPillButton(a, "⚙ Charges", Color.TRANSPARENT, R20UiFactory.COLOR_MUTED, Parchment.BORDER);
                gear.setOnClickListener(v -> SessionDialogs.showFeatureChargesEditor(a, f, () -> {
                    renderFeaturesList();
                    a.persistCurrentCharacter();
                }));
                LinearLayout.LayoutParams gLp2 = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                gLp2.leftMargin = R20UiFactory.dp(a, 6);
                usesRow.addView(gear, gLp2);
                card.addView(usesRow);
            }

            featuresListContainer.addView(card, lp);
        }
    }
}
