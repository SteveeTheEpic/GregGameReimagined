package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.gui2.*;
import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.domain.crafting.autocrafting.CraftingPattern;
import de.stevee.greggame.domain.crafting.autocrafting.RecipeChainPlanner;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.presentation.terminal.ui.UI;
import de.stevee.greggame.presentation.terminal.component.HoverActionListBox;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import lombok.Getter;

import java.util.List;

public final class AutoCraftingPanel {
    private final UI ui;
    @Getter
    private final Panel root = new Panel(new BorderLayout());
    private final Panel content = new Panel(new BorderLayout());
    private final Panel left = new Panel(new BorderLayout());
    private final Panel right = new Panel(new BorderLayout());
    private final Label eligibility = new Label("");
    private final TextBox search = new TextBox(new TerminalSize(30, 1));
    @Getter
    private final HoverActionListBox patterns = new HoverActionListBox();
    private final TextBox details = new TextBox(new TerminalSize(32, 8), "", TextBox.Style.MULTI_LINE);
    private final TextBox name = new TextBox(new TerminalSize(28, 1));
    private final TextBox quantity = new TextBox(new TerminalSize(8, 1), "1");
    @Getter
    private final HoverActionListBox actions = new HoverActionListBox();
    private final List<CraftingPattern> visiblePatterns = new java.util.ArrayList<>();
    private String selectedPatternId;
    private List<String> lastEntries = List.of();
    private List<CraftingPattern> lastPatterns = List.of();
    private long lastRefreshNanos;

    public AutoCraftingPanel(UI ui) {
        this.ui = ui;
        search.setTextChangeListener((text, changedByUser) -> refreshNow());
        details.setReadOnly(true);
        details.setVerticalFocusSwitching(false);
        details.setHorizontalFocusSwitching(false);
        patterns.addListener(this::selectPattern);

        left.addComponent(search.withBorder(Borders.singleLine("Search patterns — Tab to focus")), BorderLayout.Location.TOP);
        left.addComponent(patterns.withBorder(Borders.singleLine("Patterns")), BorderLayout.Location.CENTER);

        Panel editor = new Panel(new LinearLayout(Direction.VERTICAL));
        editor.addComponent(new Label("Pattern name"));
        editor.addComponent(name);
        editor.addComponent(new Label("Requested quantity"));
        editor.addComponent(quantity);
        actions.addItem("Create blank pattern", this::createPattern);
        actions.addItem("Configure from selected Recipe recipe", this::configurePattern);
        actions.addItem("Rename selected pattern", this::renamePattern);
        actions.addItem("Copy selected pattern", this::copyPattern);
        actions.addItem("Request production", this::requestProduction);
        editor.addComponent(actions.withBorder(Borders.singleLine("Actions")));

        right.addComponent(details.withBorder(Borders.singleLine("Selected chain / requests")),
                BorderLayout.Location.CENTER);
        right.addComponent(editor, BorderLayout.Location.BOTTOM);

        Panel header = new Panel(new LinearLayout(Direction.VERTICAL));
        header.addComponent(new Label(
                "Auto Crafting | Tab cycles fields | multiplier shortcuts are configured in Recipe"));
        header.addComponent(eligibility);
        root.addComponent(header.withBorder(Borders.singleLine()), BorderLayout.Location.TOP);
        root.addComponent(content, BorderLayout.Location.CENTER);
        refreshNow();
    }

    public void focusDefault() { patterns.takeFocus(); }

    public void cycleFocus() {
        if (patterns.isFocused()) search.takeFocus();
        else if (search.isFocused()) name.takeFocus();
        else if (name.isFocused()) quantity.takeFocus();
        else if (quantity.isFocused()) details.takeFocus();
        else if (details.isFocused()) actions.takeFocus();
        else patterns.takeFocus();
    }

    public boolean isTextEntryFocused() {
        return search.isFocused() || name.isFocused() || quantity.isFocused();
    }

    public void refresh() {
        long now = System.nanoTime();
        if (now - lastRefreshNanos < 250_000_000L) return;
        lastRefreshNanos = now;
        refreshNow();
    }

    private void refreshNow() {
        lastRefreshNanos = System.nanoTime();
        AutoCraftingService service = AutoCraftingService.getInstance();
        eligibility.setText(service.isUnlocked()
                ? "Titanium Pattern Matrix installed — patterns are enabled."
                : "Requires a Titanium Pattern Matrix. Recipe it in the MV Circuit Assembler; inspect its recipe in Recipe.");
        if (content.getChildCount() == 0) {
            content.addComponent(left, BorderLayout.Location.CENTER);
            content.addComponent(right.withBorder(Borders.singleLine()), BorderLayout.Location.RIGHT);
        }
        List<CraftingPattern> filtered = service.getPatterns().stream()
                .filter(pattern -> search.getText() == null || search.getText().isBlank()
                        || pattern.getCustomName().toLowerCase().contains(search.getText().toLowerCase())
                        || pattern.getTargetItemId().toLowerCase().contains(search.getText().toLowerCase()))
                .toList();
        List<String> entries = filtered.stream().map(pattern -> {
            String target = pattern.isConfigured() ? " -> " + pattern.getTargetItemId()
                    + " x" + pattern.getTargetQuantity() : " — blank";
            String state = pattern.getInvalidReason() == null ? "" : " [INVALID]";
            return pattern.getCustomName() + target + state + " [#"
                    + pattern.getId().substring(0, 8) + "]";
        }).toList();
        if (!entries.equals(lastEntries) || !filtered.equals(lastPatterns)) {
            String selected = selectedPatternId;
            patterns.clearItems();
            visiblePatterns.clear();
            for (int i = 0; i < filtered.size(); i++) {
                CraftingPattern pattern = filtered.get(i);
                visiblePatterns.add(pattern);
                patterns.addItem(entries.get(i), () -> {
                    selectedPatternId = pattern.getId();
                    showDetails(pattern);
                });
                if (pattern.getId().equals(selected)) patterns.setSelectedIndex(i);
            }
            lastEntries = entries;
            lastPatterns = List.copyOf(filtered);
        }
        if (selectedPatternId != null && service.getPatterns().stream()
                .noneMatch(pattern -> pattern.getId().equals(selectedPatternId))) selectedPatternId = null;
        selectPattern(patterns.getSelectedIndex());
        root.invalidate();
    }

    private void selectPattern(int index) {
        if (index < 0 || index >= patterns.getItemCount()) {
            selectedPatternId = null;
            details.setText("No pattern selected.\nCraft blank patterns in the MV Circuit Assembler after making a Titanium Pattern Matrix.");
            return;
        }
        CraftingPattern selected = index < visiblePatterns.size() ? visiblePatterns.get(index) : null;
        if (selected != null) {
            selectedPatternId = selected.getId();
            showDetails(selected);
        }
    }

    private void showDetails(CraftingPattern pattern) {
        if (!pattern.isConfigured()) {
            details.setText("Blank pattern\nSelect a recipe in Recipe, enter a name and quantity, then configure.");
            return;
        }
        try {
            RecipeChainPlanner.Plan plan = new RecipeChainPlanner().validate(pattern);
            String steps = plan.steps().stream().map(step -> "%s — %d craft(s) on %s"
                    .formatted(step.recipeId(), step.craftCount(), step.machineName()))
                    .reduce((first, second) -> first + "\n" + second).orElse("No steps");
            String base = plan.baseMaterials().entrySet().stream()
                    .map(entry -> "%s x%d".formatted(entry.getKey(), entry.getValue()))
                    .reduce((first, second) -> first + ", " + second).orElse("None");
            String baseFluids = plan.baseFluids().entrySet().stream()
                    .map(entry -> "%s %d mB".formatted(entry.getKey(), entry.getValue()))
                    .reduce((first, second) -> first + ", " + second).orElse("None");
            details.setText("%s\nTarget: %s x%d\nBase materials: %s\nBase fluids: %s (automatically collected)\n\nChain:\n%s\n\n%s"
                    .formatted(pattern.getCustomName(), pattern.getTargetItemId(),
                            pattern.getTargetQuantity(), base, baseFluids, steps,
                            latestRequest(pattern.getId())));
        } catch (RecipeChainPlanner.PlanException exception) {
            pattern.markInvalid(exception.getMessage());
            details.setText("%s\nINVALID: %s".formatted(pattern.getCustomName(), exception.getMessage()));
        }
    }

    private String latestRequest(String patternId) {
        return AutoCraftingService.getInstance().getRequests().stream()
                .filter(request -> request.getPatternId().equals(patternId))
                .reduce((first, second) -> second)
                .map(request -> "Request: %s %d/%d — %s".formatted(request.getStatus(),
                        request.getCompletedQuantity(), request.getRequestedQuantity(), request.getMessage())
                        + request.capacityForecast())
                .orElse("No production request");
    }

    private void createPattern() {
        try {
            String patternName = currentName();
            if (MultiplayerService.getInstance().requestAutoCraft(
                    MultiplayerService.AutoCraftAction.CREATE, "", patternName, "", 0)) {
                log("Pattern creation requested from host");
                return;
            }
            CraftingPattern pattern = AutoCraftingService.getInstance().createPattern(patternName);
            selectedPatternId = pattern.getId();
            refreshNow();
            log("Created blank pattern: " + pattern.getCustomName());
        } catch (IllegalArgumentException | IllegalStateException exception) {
            log(exception.getMessage());
        }
    }

    private void configurePattern() {
        CraftingPattern pattern = selectedPattern();
        Recipe recipe = ui.getSelectedRecipe();
        if (pattern == null) {
            log("Select a blank pattern first");
            return;
        }
        try {
            int outputQuantity = parseQuantity();
            if (MultiplayerService.getInstance().requestAutoCraft(
                    MultiplayerService.AutoCraftAction.CONFIGURE, pattern.getId(), currentName(),
                    recipe == null ? "" : recipe.getId(), outputQuantity)) {
                log("Pattern configuration requested from host");
                return;
            }
            AutoCraftingService.getInstance().configure(pattern.getId(), currentName(),
                    recipe, outputQuantity);
            refreshNow();
            log("Configured pattern " + pattern.getCustomName());
        } catch (IllegalArgumentException | IllegalStateException exception) {
            log(exception.getMessage());
        }
    }

    private void renamePattern() {
        CraftingPattern pattern = selectedPattern();
        if (pattern == null) {
            log("Select a pattern to rename");
            return;
        }
        try {
            if (MultiplayerService.getInstance().requestAutoCraft(
                    MultiplayerService.AutoCraftAction.RENAME, pattern.getId(), currentName(), "", 0)) {
                log("Pattern rename requested from host");
                return;
            }
            AutoCraftingService.getInstance().rename(pattern.getId(), currentName());
            refreshNow();
            log("Renamed pattern to " + pattern.getCustomName());
        } catch (IllegalArgumentException | IllegalStateException exception) {
            log(exception.getMessage());
        }
    }

    private void copyPattern() {
        CraftingPattern pattern = selectedPattern();
        if (pattern == null) {
            log("Select a configured pattern to copy");
            return;
        }
        try {
            if (MultiplayerService.getInstance().requestAutoCraft(
                    MultiplayerService.AutoCraftAction.COPY, pattern.getId(), currentName(), "", 0)) {
                log("Pattern copy requested from host");
                return;
            }
            CraftingPattern copy = AutoCraftingService.getInstance().copy(pattern.getId(), currentName());
            selectedPatternId = copy.getId();
            refreshNow();
            log("Copied chain into an independent pattern: " + copy.getCustomName());
        } catch (IllegalArgumentException | IllegalStateException exception) {
            log(exception.getMessage());
        }
    }

    private void requestProduction() {
        try {
            requestProduction(ui.getKeyboardModifierMultiplier());
        } catch (IllegalArgumentException exception) {
            log(exception.getMessage());
        }
    }

    public boolean hasConfiguredSelection() {
        CraftingPattern pattern = selectedPattern();
        return pattern != null && pattern.isConfigured();
    }

    public void requestProductionWithMultiplier(long multiplier) {
        requestProduction(multiplier);
    }

    private void requestProduction(long multiplier) {
        CraftingPattern pattern = selectedPattern();
        if (pattern == null) {
            log("Select a configured pattern");
            return;
        }
        try {
            if (multiplier < 1 || multiplier > de.stevee.greggame.domain.crafting.CraftMultiplier.MAXIMUM) {
                throw new IllegalArgumentException("Multiplier must be from 1 to "
                        + de.stevee.greggame.domain.crafting.CraftMultiplier.MAXIMUM);
            }
            long requestedQuantity = Math.multiplyExact(parseQuantity(), multiplier);
            if (MultiplayerService.getInstance().requestAutoCraft(
                    MultiplayerService.AutoCraftAction.REQUEST, pattern.getId(), "", "", requestedQuantity)) {
                log("Production request sent to host");
                return;
            }
            var request = AutoCraftingService.getInstance().request(pattern.getId(), requestedQuantity);
            refreshNow();
            log("Production request %s: %s".formatted(request.getId(), request.getMessage()));
        } catch (ArithmeticException exception) {
            log("Requested output quantity exceeds the supported limit");
        } catch (IllegalArgumentException | IllegalStateException exception) {
            log(exception.getMessage());
        }
    }

    private CraftingPattern selectedPattern() {
        if (selectedPatternId == null) return null;
        return AutoCraftingService.getInstance().getPatterns().stream()
                .filter(pattern -> pattern.getId().equals(selectedPatternId)).findFirst().orElse(null);
    }

    private String currentName() {
        String value = name.getText();
        return value == null || value.isBlank() ? "Pattern" : value.trim();
    }

    private int parseQuantity() {
        try {
            return Integer.parseInt(quantity.getText());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Output quantity must be a whole number");
        }
    }

    private void log(String message) {
        ui.logInfo("Auto Crafting: " + message);
    }
}
