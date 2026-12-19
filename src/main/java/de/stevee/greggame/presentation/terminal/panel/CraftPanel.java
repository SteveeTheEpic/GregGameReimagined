package de.stevee.greggame.presentation.terminal.panel;

import de.stevee.greggame.application.service.PlayerActions;

import com.googlecode.lanterna.TextColor;
import de.stevee.greggame.presentation.terminal.render.DesktopTheme;
import com.googlecode.lanterna.gui2.AbstractListBox;
import com.googlecode.lanterna.gui2.ActionListBox;
import com.googlecode.lanterna.gui2.Label;
import com.googlecode.lanterna.gui2.Panel;
import com.googlecode.lanterna.gui2.TextBox;
import com.googlecode.lanterna.gui2.TextGUIGraphics;
import de.stevee.greggame.presentation.terminal.panel.ContextMenuWindow.ContextAction;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.CraftMultiplier;
import de.stevee.greggame.domain.crafting.RecipeVisibility;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.material.Material;
import de.stevee.greggame.domain.material.Materials;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.presentation.terminal.render.CraftabilityStyle;
import de.stevee.greggame.presentation.terminal.render.SearchPanel;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import de.stevee.greggame.presentation.terminal.ui.ModifierState;
import de.stevee.greggame.domain.state.GameStateLock;

import java.util.Comparator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.Map;
import java.util.LinkedHashMap;

import de.stevee.greggame.domain.crafting.RecipeRegistry;
import lombok.Getter;

public class CraftPanel extends SearchPanel<Recipe> {
    private final CraftInfoPanel craftInfoPanel;
    private Recipe selected;
    private long lastAvailabilityCheck;
    private int lastStateFingerprint = Integer.MIN_VALUE;
    private boolean showAdvancedRecipes;
    private final ModifierState modifierState;
    private final Set<String> expandedMaterialGroups = new HashSet<>();
    private List<CraftRowAction> displayedRows = List.of();
    private boolean automaticMultiplier = true;
    private boolean updatingMultiplierField;
    @Getter
    private final TextBox multiplierInput = new TextBox(new com.googlecode.lanterna.TerminalSize(20, 1), "1");
    @Getter
    private final Label multiplierStatus = new Label("");
    @Getter
    private final HoverActionListBox craftButton = new HoverActionListBox();
    private final HoverActionListBox advancedToggle = new HoverActionListBox();

    public CraftPanel(CraftInfoPanel craftInfoPanel) {
        this(craftInfoPanel, new ModifierState());
    }

    public CraftPanel(CraftInfoPanel craftInfoPanel, ModifierState modifierState) {
        super("Crafts", List.of());
        this.craftInfoPanel = craftInfoPanel;
        this.modifierState = Objects.requireNonNull(modifierState);
        getResults().setListItemRenderer(new AbstractListBox.ListItemRenderer<>() {
            @Override
            public void drawItem(TextGUIGraphics graphics, ActionListBox list, int index,
                                 Runnable item, boolean isSelected, boolean hasFocus) {
                String label = item.toString();
                graphics.setBackgroundColor(DesktopTheme.listBackground(list, isSelected && hasFocus));
                graphics.setForegroundColor(DesktopTheme.semantic(list, item instanceof CraftRowAction action
                        ? action.foreground() : TextColor.ANSI.WHITE));
                graphics.fill(' ');
                if (graphics.getSize().getColumns() > 0 && graphics.getSize().getRows() > 0) {
                    graphics.putString(0, 0, label);
                }
            }
        });
        getRecipeList().addListener(this::selectDisplayedRow);
        multiplierInput.setValidationPattern(CraftMultiplier.inputPattern());
        craftButton.addItem("Craft selected recipe", this::craftSelected);
        craftButton.addItem("Use automatic maximum", () -> {
            automaticMultiplier = true;
            refreshMultiplierPreview();
        });
        advancedToggle.addItem("", this::toggleAdvancedRecipes);
        Panel footer = new Panel(new com.googlecode.lanterna.gui2.LinearLayout(
                com.googlecode.lanterna.gui2.Direction.VERTICAL));
        footer.addComponent(new Label("Batch multiplier (edit for a fixed quantity)"));
        footer.addComponent(multiplierInput);
        footer.addComponent(multiplierStatus);
        footer.addComponent(craftButton);
        footer.addComponent(advancedToggle);
        footer.addComponent(new Label("Fixed quantity: Ctrl x25 | Alt x8 | Tab: cycle focus | A: advanced recipes"));
        addFooterComponent(footer);
        getSearchBox().setTextChangeListener((text, changedByUser) -> refreshVisibleRecipes());
        multiplierInput.setTextChangeListener((text, changedByUser) -> {
            if (updatingMultiplierField) return;
            automaticMultiplier = false;
            refreshMultiplierState();
        });
        refreshAdvancedToggle();
        refreshVisibleRecipes();
        refreshMultiplierPreview();
    }

    public void refreshSelection() {
        refreshMultiplierPreview();
    }

    public Recipe getSelectedRecipe() { return selected; }
    public boolean isShowingAdvancedRecipes() { return showAdvancedRecipes; }

    public de.stevee.greggame.presentation.terminal.component.HoverActionListBox getRecipeList() { return getResults(); }

    public void refreshMultiplierState() {
        lastStateFingerprint = Integer.MIN_VALUE;
        refreshAvailabilityNow();
    }

    public void craftSelected(long multiplier) {
        if (selected == null || multiplier == 0) return;
        PlayerActions.craft(selected, multiplier);
        refreshAvailabilityNow();
    }

    public void craftSelected() {
        try {
            if (automaticMultiplier && selected != null) {
                PlayerActions.craftMaximum(selected);
                refreshAvailabilityNow();
            } else {
                craftSelected(effectiveMultiplier());
            }
        } catch (IllegalArgumentException exception) {
            multiplierStatus.setText(exception.getMessage());
        }
    }

    public long effectiveMultiplier() {
        if (automaticMultiplier) return selected == null ? 0 : selected.getPlan().parallel();
        return modifierState.quantityMultiplier(CraftMultiplier.parse(multiplierInput.getText()));
    }

    public void refreshMultiplierPreview() {
        Long multiplier = null;
        String error = null;
        try {
            multiplier = effectiveMultiplier();
            if (automaticMultiplier) {
                String value = Long.toString(multiplier);
                if (!value.equals(multiplierInput.getText())) {
                    updatingMultiplierField = true;
                    try {
                        multiplierInput.setText(value);
                    } finally {
                        updatingMultiplierField = false;
                    }
                }
                multiplierStatus.setText("Automatic maximum: x" + value);
            } else {
                multiplierStatus.setText("Effective: x" + multiplier);
            }
        } catch (IllegalArgumentException exception) {
            error = exception.getMessage();
            multiplierStatus.setText(error);
        }
        craftInfoPanel.setMultiplierPreview(selected, multiplier, error);
        craftInfoPanel.getRoot().invalidate();
    }

    public void cycleFocus() {
        if (isSearchFocused()) focusResults();
        else if (getResults().isFocused()) craftInfoPanel.focusDetails();
        else if (craftInfoPanel.isDetailsFocused()) multiplierInput.takeFocus();
        else if (multiplierInput.isFocused()) craftButton.takeFocus();
        else if (craftButton.isFocused()) advancedToggle.takeFocus();
        else focusSearch();
    }

    public List<ContextAction> contextActions(long multiplier) {
        Recipe craft = selected;
        if (craft == null) return List.of();
        List<ContextAction> actions = new java.util.ArrayList<>();
        actions.add(ContextAction.of("view", "View recipe", this::refreshSelection));
        if (multiplier == 0) return List.copyOf(actions);
        Recipe.Plan plan = craft.getPlan(multiplier);
        if (plan.craftable() && plan.parallel() == multiplier) {
            actions.add(ContextAction.of("craft", craftLabel(craft, multiplier),
                    () -> {
                        if (automaticMultiplier && selected == craft) {
                            craftSelected();
                            return;
                        }
                        PlayerActions.craft(craft, multiplier);
                    }));
        }
        return List.copyOf(actions);
    }

    private static String craftLabel(Recipe craft, long multiplier) {
        Recipe.Plan plan = craft.getPlan(multiplier);
        if (!plan.craftable()) return "Recipe x%d (unavailable)".formatted(multiplier);
        if (multiplier == 1) return "Recipe";
        return plan.parallel() == multiplier
                ? "Recipe x%d".formatted(multiplier)
                : "Recipe x%d (%d feasible)".formatted(multiplier, plan.parallel());
    }

    public void toggleAdvancedRecipes() {
        showAdvancedRecipes = !showAdvancedRecipes;
        refreshAdvancedToggle();
        lastStateFingerprint = Integer.MIN_VALUE;
        refreshAvailabilityNow();
    }

    private void refreshAdvancedToggle() {
        advancedToggle.clearItems();
        advancedToggle.addItem(showAdvancedRecipes ? "Show progression-filtered recipes"
                : "Show all recipes (advanced)", this::toggleAdvancedRecipes);
    }

    public void refreshAvailability() {
        long now = System.nanoTime();
        if (now - lastAvailabilityCheck < 250_000_000L) return;
        lastAvailabilityCheck = now;
        recalculateAvailability();
    }

    public void refreshAvailabilityNow() {
        lastAvailabilityCheck = 0;
        refreshAvailability();
    }

    private void recalculateAvailability() {
        synchronized (GameStateLock.LOCK) {
            int fingerprint = availabilityFingerprint();
            if (fingerprint == lastStateFingerprint) {
                refreshMultiplierPreview();
                return;
            }
            lastStateFingerprint = fingerprint;
            refreshVisibleRecipes();
        }
    }

    private int availabilityFingerprint() {
        int fingerprint = Objects.hash(Energy.getStored(), Energy.getCapacity(),
                Energy.getAvailableTier(), showAdvancedRecipes,
                QuestService.getInstance().getUnlockedKeys());
        for (var item : Items.Items_List) {
            fingerprint = 31 * fingerprint + Objects.hash(item.getQuantity(),
                    item.getAvailableQuantity(), item.getAvailableOutputCapacity());
            if (item instanceof Tool tool) fingerprint = 31 * fingerprint + tool.getTier();
        }
        for (var machine : MachineRegistry.allInstances()) {
            var modifiers = machine.getModifierStats();
            fingerprint = 31 * fingerprint + Objects.hash(machine.getCount(), machine.isAvailable(),
                    machine.getVoltageTier(), machine.getEffectiveVoltageTier(), machine.isFormed(),
                    machine.getOperationUnlockKey(), machine.getMaxParallel(), machine.getMaxUsage(),
                    machine.isOverclockingEnabled(), modifiers.getSpeedMultiplier(),
                    modifiers.getEnergyMultiplier(), modifiers.getInputMultiplier(), modifiers.getEnergyConstant(),
                    machine.getFluidTank().availableCapacity());
            for (var fluid : FluidRegistry.all()) {
                fingerprint = 31 * fingerprint + Long.hashCode(machine.getFluidTank().available(fluid));
            }
        }
        for (Recipe craft : RecipeRegistry.all()) {
            if (craft.getSelectedMachine() != null) {
                fingerprint = 31 * fingerprint + System.identityHashCode(craft.getSelectedMachine());
            }
        }
        return fingerprint;
    }

    private void refreshVisibleRecipes() {
        List<Recipe> visibleRecipes = RecipeRegistry.all().stream()
                .filter(craft -> RecipeVisibility.isCraftMenuVisible(craft, showAdvancedRecipes))
                .sorted(Comparator.comparing(Recipe::getId, String.CASE_INSENSITIVE_ORDER))
                .toList();
        String query = getSearchBox().getText().trim().toLowerCase(Locale.ROOT);
        Map<Material, List<Recipe>> groups = new LinkedHashMap<>();
        Set<Recipe> groupedRecipes = new HashSet<>();
        for (Material material : Materials.materialRegistry.all()) {
            List<Recipe> members = visibleRecipes.stream()
                    .filter(recipe -> belongsToMaterial(recipe, material)).toList();
            if (members.size() >= 2) {
                groups.put(material, members);
                groupedRecipes.addAll(members);
            }
        }

        List<MenuEntry> topLevel = new ArrayList<>();
        groups.forEach((material, recipes) -> topLevel.add(new MaterialGroup(material, recipes)));
        visibleRecipes.stream().filter(recipe -> !groupedRecipes.contains(recipe))
                .forEach(recipe -> topLevel.add(new RecipeEntry(recipe)));
        visibleRecipes.stream().filter(recipe -> recipe.displayName().equalsIgnoreCase(query))
                .findFirst().ifPresent(exactMatch -> {
                    topLevel.clear();
                    topLevel.add(new RecipeEntry(exactMatch));
                });
        topLevel.sort(Comparator.comparing(MenuEntry::sortName, String.CASE_INSENSITIVE_ORDER));

        List<CraftRowAction> rows = new ArrayList<>();
        for (MenuEntry entry : topLevel) {
            if (entry instanceof RecipeEntry recipeEntry) {
                Recipe recipe = recipeEntry.recipe();
                if (matches(recipe, query)) rows.add(recipeRow(recipe, ""));
                continue;
            }

            MaterialGroup group = (MaterialGroup) entry;
            List<Recipe> matchingRecipes = group.recipes().stream()
                    .filter(recipe -> query.isEmpty() || matches(recipe, query)
                            || contains(group.material().displayName(), query)
                            || contains(group.material().id(), query))
                    .toList();
            if (matchingRecipes.isEmpty()) continue;

            long readyCount = group.recipes().stream().filter(recipe -> recipe.getReadiness().ready()).count();
            TextColor groupColor = materialGroupColor(readyCount, group.recipes().size());
            boolean expanded = expandedMaterialGroups.contains(group.material().id()) || !query.isEmpty();
            String arrow = expanded ? "▼ " : "▶ ";
            String count = readyCount > 0 && readyCount < group.recipes().size()
                    ? " (%d/%d)".formatted(readyCount, group.recipes().size()) : "";
            String groupLabel = arrow + group.material().displayName() + count;
            rows.add(new CraftRowAction("group:" + group.material().id(), groupLabel, null, groupColor, () -> {
                if (expandedMaterialGroups.remove(group.material().id())) {
                    if (!query.isEmpty()) expandedMaterialGroups.add(group.material().id());
                } else {
                    expandedMaterialGroups.add(group.material().id());
                }
                refreshVisibleRecipes();
            }));
            if (!expanded) continue;

            List<Recipe> making = matchingRecipes.stream()
                    .filter(recipe -> producesBaseMaterialForm(recipe, group.material())).toList();
            List<Recipe> remaining = matchingRecipes.stream().filter(recipe -> !making.contains(recipe)).toList();
            if (!making.isEmpty()) {
                rows.add(sectionRow("section:making:" + group.material().id(),
                        "  " + group.material().displayName() + " making"));
                making.forEach(recipe -> rows.add(recipeRow(recipe, "    ")));
            }
            if (!remaining.isEmpty()) {
                rows.add(sectionRow("section:other:" + group.material().id(),
                        "  Other " + group.material().displayName() + " recipes"));
                remaining.forEach(recipe -> rows.add(recipeRow(recipe, "    ")));
            }
        }

        Recipe previousSelection = selected;
        int oldIndex = getRecipeList().getSelectedIndex();
        String previousRowKey = oldIndex >= 0 && oldIndex < displayedRows.size()
                ? displayedRows.get(oldIndex).key() : null;
        if (previousRowKey != null && displayedRows.get(oldIndex).recipe() != null) {
            previousSelection = displayedRows.get(oldIndex).recipe();
        }
        displayedRows = List.copyOf(rows);
        getRecipeList().clearItems();
        displayedRows.forEach(getRecipeList()::addItem);
        int selectedIndex = -1;
        if (previousRowKey != null) {
            for (int index = 0; index < displayedRows.size(); index++) {
                if (displayedRows.get(index).key().equals(previousRowKey)) {
                    selectedIndex = index;
                    break;
                }
            }
        }
        if (previousSelection != null) {
            if (selectedIndex < 0) {
                for (int index = 0; index < displayedRows.size(); index++) {
                    if (displayedRows.get(index).recipe() == previousSelection) {
                        selectedIndex = index;
                        break;
                    }
                }
            }
        }
        if (selectedIndex < 0 && !displayedRows.isEmpty()) {
            selectedIndex = Math.clamp(oldIndex < 0 ? 0 : oldIndex, 0, displayedRows.size() - 1);
        }
        if (selectedIndex >= 0) getRecipeList().setSelectedIndex(selectedIndex);
        selectDisplayedRow(selectedIndex);
    }

    private static boolean belongsToMaterial(Recipe recipe, Material material) {
        return recipe.id().startsWith(material.id() + " ")
                && recipe.itemOutputs().keySet().stream().anyMatch(item -> item.material() == material);
    }

    private static boolean producesBaseMaterialForm(Recipe recipe, Material material) {
        return recipe.itemOutputs().keySet().stream().anyMatch(item ->
                item.material() == material && (item.id().equals(material.id() + " Dust")
                        || item.id().equals(material.id() + " Ingot")));
    }

    private static boolean matches(Recipe recipe, String query) {
        return query.isEmpty() || contains(recipe.id(), query) || contains(recipe.displayName(), query)
                || recipe.itemOutputs().keySet().stream().anyMatch(item -> contains(item.displayName(), query));
    }

    private static boolean contains(String value, String query) {
        int queryIndex = 0;
        String candidate = value.toLowerCase(Locale.ROOT);
        for (int index = 0; index < candidate.length() && queryIndex < query.length(); index++) {
            if (candidate.charAt(index) == query.charAt(queryIndex)) queryIndex++;
        }
        return queryIndex == query.length();
    }

    static TextColor materialGroupColor(long readyCount, int total) {
        if (readyCount == 0) return TextColor.ANSI.WHITE;
        if (readyCount == total) return TextColor.ANSI.GREEN_BRIGHT;
        return new TextColor.RGB(255, 190, 80);
    }

    private CraftRowAction recipeRow(Recipe recipe, String indent) {
        Recipe.Readiness readiness = recipe.getReadiness();
        String label = indent + readiness.status().label() + " " + recipe.displayName();
        return new CraftRowAction("recipe:" + recipe.id(), label, recipe,
                CraftabilityStyle.foreground(readiness.ready()),
                this::craftSelected);
    }

    private static CraftRowAction sectionRow(String key, String label) {
        return new CraftRowAction(key, label, null, TextColor.ANSI.CYAN_BRIGHT, () -> { });
    }

    private void selectDisplayedRow(int index) {
        selected = index >= 0 && index < displayedRows.size()
                ? displayedRows.get(index).recipe() : null;
        refreshMultiplierPreview();
    }

    @Override
    public void addResult(String recipeId) {
        Recipe craft = RecipeRegistry.all().stream()
                .filter(candidate -> candidate.displayName().equals(recipeId))
                .findFirst().orElse(null);
        if (craft == null) {
            String label = "[INVALID] " + recipeId;
            getResults().addItem(new CraftRowAction("invalid:" + recipeId, label, null,
                    TextColor.ANSI.WHITE, () -> { }));
            return;
        }
        Recipe.Readiness readiness = craft.getReadiness();
        String label = readiness.status().label() + " " + craft.displayName();
        getResults().addItem(new CraftRowAction("recipe:" + craft.id(), label, craft,
                CraftabilityStyle.foreground(readiness.ready()), this::craftSelected));
    }

    private sealed interface MenuEntry permits MaterialGroup, RecipeEntry {
        String sortName();
    }

    private record MaterialGroup(Material material, List<Recipe> recipes) implements MenuEntry {
        @Override public String sortName() { return material.displayName(); }
    }

    private record RecipeEntry(Recipe recipe) implements MenuEntry {
        @Override public String sortName() { return recipe.displayName(); }
    }

    private record CraftRowAction(String key, String label, Recipe recipe, TextColor foreground,
                                  Runnable action) implements Runnable {
        @Override public void run() { action.run(); }
        @Override public String toString() { return label; }
    }
}
