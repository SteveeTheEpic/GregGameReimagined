package de.stevee.Windows.Panels;

import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.gui2.AbstractListBox;
import com.googlecode.lanterna.gui2.ActionListBox;
import com.googlecode.lanterna.gui2.BorderLayout;
import com.googlecode.lanterna.gui2.Borders;
import com.googlecode.lanterna.gui2.Label;
import com.googlecode.lanterna.gui2.Panel;
import com.googlecode.lanterna.gui2.TextBox;
import com.googlecode.lanterna.gui2.TextGUIGraphics;
import de.stevee.Windows.Panels.ContextMenuWindow.ContextAction;
import de.stevee.API.Craft.Recipe;
import de.stevee.API.Craft.CraftMultiplier;
import de.stevee.API.Craft.RecipeVisibility;
import de.stevee.API.Energy.Energy;
import de.stevee.API.Fluid.FluidRegistry;
import de.stevee.API.Items.Items;
import de.stevee.API.Items.Tool;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Machine.MachineRegistry;
import de.stevee.API.Progression.Progression;
import de.stevee.API.services.QuestService;
import de.stevee.API.Render.CraftabilityStyle;
import de.stevee.API.Render.SearchPanel;
import de.stevee.API.Render.UI.Component.HoverActionListBox;
import de.stevee.API.Render.UI.ModifierState;
import de.stevee.API.State.GameStateLock;
import de.stevee.API.Network.MultiplayerService;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import de.stevee.API.Craft.RecipeRegistry;

public class CraftPanel extends SearchPanel<Recipe> {
    private final CraftInfoPanel craftInfoPanel;
    private Recipe selected;
    private static final java.util.Set<String> PROGRESSION_DISCOVERY_RECIPES =
            java.util.Set.of("Titanium Pattern Matrix", "Blank Crafting Pattern");
    private long lastAvailabilityCheck;
    private int lastStateFingerprint = Integer.MIN_VALUE;
    private boolean showAdvancedRecipes;
    private final ModifierState modifierState;
    private final TextBox multiplierInput = new TextBox(new com.googlecode.lanterna.TerminalSize(20, 1), "1");
    private final Label multiplierStatus = new Label("");
    private final HoverActionListBox craftButton = new HoverActionListBox();
    private final HoverActionListBox advancedToggle = new HoverActionListBox();

    public CraftPanel(CraftInfoPanel craftInfoPanel) {
        this(craftInfoPanel, new ModifierState());
    }

    public CraftPanel(CraftInfoPanel craftInfoPanel, ModifierState modifierState) {
        super("Crafts", List.of());
        this.craftInfoPanel = craftInfoPanel;
        this.modifierState = Objects.requireNonNull(modifierState);
        getResults().setListItemRenderer(new AbstractListBox.ListItemRenderer<Runnable, ActionListBox>() {
            @Override
            public void drawItem(TextGUIGraphics graphics, ActionListBox list, int index,
                                 Runnable item, boolean isSelected, boolean hasFocus) {
                String label = item.toString();
                boolean craftable = item instanceof CraftRowAction action && action.ready();
                graphics.setBackgroundColor(isSelected && hasFocus ? TextColor.ANSI.BLUE : TextColor.ANSI.BLACK);
                graphics.setForegroundColor(CraftabilityStyle.foreground(craftable));
                graphics.fill(' ');
                if (graphics.getSize().getColumns() > 0 && graphics.getSize().getRows() > 0) {
                    graphics.putString(0, 0, label);
                }
            }
        });
        addListener((newIndex, label) -> {
            selected = label == null ? null : RecipeRegistry.all().stream()
                    .filter(craft -> craft.displayName().equals(label))
                    .findFirst().orElse(null);
            refreshMultiplierPreview();
        });
        multiplierInput.setValidationPattern(CraftMultiplier.inputPattern());
        craftButton.addItem("Craft selected recipe", this::craftSelected);
        advancedToggle.addItem("", this::toggleAdvancedRecipes);
        Panel footer = new Panel(new com.googlecode.lanterna.gui2.LinearLayout(
                com.googlecode.lanterna.gui2.Direction.VERTICAL));
        footer.addComponent(new Label("Multiplier (1-" + CraftMultiplier.formatCompact(CraftMultiplier.MAXIMUM) + "):"));
        footer.addComponent(multiplierInput);
        footer.addComponent(multiplierStatus);
        footer.addComponent(craftButton);
        footer.addComponent(advancedToggle);
        footer.addComponent(new Label("Ctrl x25 | Alt x8 | Tab: cycle focus | A: advanced recipes"));
        addFooterComponent(footer);
        multiplierInput.setTextChangeListener((text, changedByUser) -> refreshMultiplierState());
        refreshAdvancedToggle();
        refreshVisibleRecipes();
        refreshMultiplierPreview();
    }

    public void refreshSelection() {
        refreshMultiplierPreview();
    }

    public Recipe getSelectedRecipe() { return selected; }
    public boolean isShowingAdvancedRecipes() { return showAdvancedRecipes; }

    public de.stevee.API.Render.UI.Component.HoverActionListBox getRecipeList() { return getResults(); }
    public HoverActionListBox getCraftButton() { return craftButton; }
    public TextBox getMultiplierInput() { return multiplierInput; }
    public Label getMultiplierStatus() { return multiplierStatus; }
    public void refreshMultiplierState() {
        lastStateFingerprint = Integer.MIN_VALUE;
        refreshAvailabilityNow();
    }

    public void craftSelected(long multiplier) {
        if (selected == null) return;
        if (!MultiplayerService.getInstance().requestCraft(selected, multiplier)) {
            selected.startWithMultiplier(multiplier);
        }
        refreshAvailabilityNow();
    }

    public void craftSelected() {
        try {
            craftSelected(effectiveMultiplier());
        } catch (IllegalArgumentException exception) {
            multiplierStatus.setText(exception.getMessage());
        }
    }

    public long effectiveMultiplier() {
        return modifierState.quantityMultiplier(CraftMultiplier.parse(multiplierInput.getText()));
    }

    public void refreshMultiplierPreview() {
        Long multiplier = null;
        String error = null;
        try {
            multiplier = effectiveMultiplier();
            multiplierStatus.setText("Effective: x" + multiplier);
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
        actions.add(ContextAction.of("view", "View recipe", () -> refreshSelection()));
        long effectiveMultiplier = multiplier;
        Recipe.Plan plan = craft.getPlan(effectiveMultiplier);
        if (plan.craftable() && plan.parallel() == effectiveMultiplier) {
            actions.add(ContextAction.of("craft", craftLabel(craft, effectiveMultiplier),
                    () -> {
                        if (!MultiplayerService.getInstance().requestCraft(craft, effectiveMultiplier)) {
                            craft.startWithMultiplier(effectiveMultiplier);
                        }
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
                .filter(craft -> RecipeVisibility.isVisible(craft, showAdvancedRecipes,
                        PROGRESSION_DISCOVERY_RECIPES.contains(craft.getId())))
                .sorted(Comparator.comparing(Recipe::getId, String.CASE_INSENSITIVE_ORDER))
                .toList();
        setItems(visibleRecipes);
    }

    @Override
    public void addResult(String recipeId) {
        Recipe craft = RecipeRegistry.all().stream()
                .filter(candidate -> candidate.displayName().equals(recipeId))
                .findFirst().orElse(null);
        if (craft == null) {
            String label = "[INVALID] " + recipeId;
            getResults().addItem(label, new CraftRowAction(label, false, () -> { }));
            return;
        }
        Recipe.Readiness readiness = craft.getReadiness();
        String label = readiness.status().label() + " " + craft.displayName();
        boolean ready = readiness.ready();
        getResults().addItem(label, new CraftRowAction(label, ready, this::craftSelected));
    }

    private record CraftRowAction(String label, boolean ready, Runnable action) implements Runnable {
        @Override public void run() { action.run(); }
    }
}
