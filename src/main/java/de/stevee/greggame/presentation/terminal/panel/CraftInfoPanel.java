package de.stevee.greggame.presentation.terminal.panel;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TerminalTextUtils;
import com.googlecode.lanterna.TextColor;
import de.stevee.greggame.presentation.terminal.render.DesktopTheme;
import com.googlecode.lanterna.gui2.AbstractInteractableComponent;
import com.googlecode.lanterna.gui2.BorderLayout;
import com.googlecode.lanterna.gui2.Interactable;
import com.googlecode.lanterna.gui2.InteractableRenderer;
import com.googlecode.lanterna.gui2.TextGUIGraphics;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.crafting.modifier.ModifierStats;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.presentation.terminal.render.CraftabilityStyle;
import de.stevee.greggame.presentation.terminal.render.InfoPanel;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class CraftInfoPanel extends InfoPanel<Recipe> {
    @Getter
    private TextColor availabilityColor = TextColor.ANSI.WHITE;
    private final CraftInfoContent content = new CraftInfoContent();
    private Recipe displayedRecipe;

    public CraftInfoPanel() {
        panel.setLayoutManager(new BorderLayout());
        panel.addComponent(content, BorderLayout.Location.CENTER);
    }

    public void scrollBy(int lines) { content.scrollBy(lines); }

    public void focusDetails() { content.takeFocus(); }

    public boolean isDetailsFocused() { return content.isFocused(); }

    public List<String> getVisibleLines(int columns, int rows) {
        return content.visibleLines(columns, rows).stream().map(DisplayLine::text).toList();
    }

    public void setInformation(Recipe craft) {
        setMultiplierPreview(craft, 1L, null);
    }

    public void setMultiplierPreview(Recipe craft, Long requestedMultiplier, String validationError) {
        if (craft == null) {
            displayedRecipe = null;
            availabilityColor = TextColor.ANSI.WHITE;
            content.setLines(List.of(), true);
            update();
            return;
        }

        boolean recipeChanged = displayedRecipe != craft;
        displayedRecipe = craft;
        boolean validMultiplier = requestedMultiplier != null && requestedMultiplier > 0;
        boolean showRequestedTotals = validMultiplier && requestedMultiplier != 1;
        Recipe.Plan plan = validMultiplier ? craft.getPlan(requestedMultiplier) : craft.getPlan(1);
        Recipe.Readiness readiness = craft.getReadiness();
        availabilityColor = CraftabilityStyle.foreground(readiness.ready());
        boolean energyRelevant = Progression.getInstance().isEnergyRelevant();
        List<DisplayLine> lines = new ArrayList<>();
        lines.add(new DisplayLine(craft.displayName(),
                availabilityColor));
        lines.add(new DisplayLine("Availability: " + readiness.status().label(), availabilityColor));
        if (!readiness.reason().isBlank()) {
            lines.add(new DisplayLine("Readiness: " + readiness.reason(), TextColor.ANSI.WHITE));
        }
        if (validationError != null) {
            lines.add(new DisplayLine("INVALID MULTIPLIER: " + validationError, TextColor.ANSI.RED_BRIGHT));
        } else if (showRequestedTotals) {
            lines.add(new DisplayLine("Requested crafts: x" + requestedMultiplier, TextColor.ANSI.CYAN_BRIGHT));
        }

        String method = craft.getRequiredMachine() == Machines.NONE
                ? "Hand crafting" : craft.getRequiredMachine().getName();
        Machine plannedMachine = plan.machine() == null ? craft.getPlanningMachine() : plan.machine();
        if (plannedMachine != null && plannedMachine.isInstance()) {
            method += " — " + plannedMachine.displayName();
        }
        lines.add(new DisplayLine("Machine: " + method, TextColor.ANSI.CYAN_BRIGHT));
        if (energyRelevant) {
            lines.add(new DisplayLine("Required voltage: " + craft.getRequiredVoltage(),
                    TextColor.ANSI.YELLOW_BRIGHT));
        }

        if (!craft.getRequiredTools().isEmpty()) {
            lines.add(new DisplayLine("Required tools", TextColor.ANSI.YELLOW_BRIGHT));
            craft.getRequiredTools().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(Comparator.comparing(tool -> tool.name,
                            String.CASE_INSENSITIVE_ORDER)))
                    .forEach(entry -> lines.add(new DisplayLine("  %s (%s+)".formatted(
                            entry.getKey().displayName(), entry.getValue()), TextColor.ANSI.WHITE)));
        }

        Machine statsMachine = plan.machine() == null ? craft.getPlanningMachine() : plan.machine();
        ModifierStats stats = statsMachine == null
                ? Machines.NONE.getModifierStats() : statsMachine.getModifierStats();
        Map<de.stevee.greggame.domain.item.Item, Integer> modifiedInputs = craft.getModifiedIngredients(stats);
        lines.add(new DisplayLine(showRequestedTotals ? "Inputs (requested total)" : "Inputs / craft",
                TextColor.ANSI.YELLOW_BRIGHT));
        modifiedInputs.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(item -> item.name,
                        String.CASE_INSENSITIVE_ORDER)))
                .forEach(entry -> {
                    String quantity = "  %s x%d".formatted(entry.getKey().displayName(), entry.getValue());
                    if (showRequestedTotals) {
                        try {
                            quantity += " -> x" + Math.multiplyExact(entry.getValue(), requestedMultiplier);
                        } catch (ArithmeticException exception) {
                            quantity += " -> exceeds supported quantity";
                        }
                    }
                    quantity += " (available " + entry.getKey().getAvailableQuantity() + ")";
                    lines.add(new DisplayLine(quantity, TextColor.ANSI.WHITE));
                });

        if (!craft.getFluidIngredients().isEmpty()) {
            lines.add(new DisplayLine(showRequestedTotals ? "Fluid inputs (requested total)" : "Fluid inputs / craft",
                    TextColor.ANSI.YELLOW_BRIGHT));
            craft.getFluidIngredients().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(Comparator.comparing(Fluid::displayName,
                            String.CASE_INSENSITIVE_ORDER)))
                    .forEach(entry -> {
                        String quantity = "  %s %d mB".formatted(
                                entry.getKey().displayName(), entry.getValue());
                        if (showRequestedTotals) quantity += requestedQuantity(entry.getValue(), requestedMultiplier);
                        var tankMachine = plan.machine() == null ? craft.getRequiredMachine() : plan.machine();
                        if (tankMachine != Machines.NONE) {
                            quantity += " (available " + tankMachine.getFluidTank().available(entry.getKey()) + " mB)";
                        }
                        lines.add(new DisplayLine(quantity, TextColor.ANSI.WHITE));
                    });
        }

        lines.add(new DisplayLine(showRequestedTotals ? "Outputs (requested total)" : "Outputs / craft",
                TextColor.ANSI.CYAN_BRIGHT));
        craft.getProducts().entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(item -> item.name,
                        String.CASE_INSENSITIVE_ORDER)))
                .forEach(entry -> {
                    Progression.Tier tier = entry.getKey() instanceof Tool tool
                            ? craft.getToolOutputTiers().get(tool) : null;
                    String toolTier = entry.getKey() instanceof Tool
                            ? " — " + (tier == null ? "tier unspecified"
                            : "%s (%s)".formatted(tier, tier.getCasingMaterial())) : "";
                    String quantity = "  %s x%d%s".formatted(
                            entry.getKey().displayName(), entry.getValue(), toolTier);
                    if (showRequestedTotals) {
                        try {
                            quantity += " -> x" + Math.multiplyExact(entry.getValue(), requestedMultiplier);
                        } catch (ArithmeticException exception) {
                            quantity += " -> exceeds supported quantity";
                        }
                    }
                    lines.add(new DisplayLine(quantity, TextColor.ANSI.WHITE));
                });

        if (!craft.getFluidProducts().isEmpty()) {
            lines.add(new DisplayLine(showRequestedTotals ? "Fluid outputs (requested total)" : "Fluid outputs / craft",
                    TextColor.ANSI.CYAN_BRIGHT));
            craft.getFluidProducts().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(Comparator.comparing(Fluid::displayName,
                            String.CASE_INSENSITIVE_ORDER)))
                    .forEach(entry -> {
                        String quantity = "  %s %d mB".formatted(
                                entry.getKey().displayName(), entry.getValue());
                        if (showRequestedTotals) quantity += requestedQuantity(entry.getValue(), requestedMultiplier);
                        lines.add(new DisplayLine(quantity, TextColor.ANSI.WHITE));
                    });
        }

        if (energyRelevant) {
            lines.add(new DisplayLine("Base: %d EU / %d ticks (%.1f s)".formatted(
                    craft.getRequiredEnergy(), craft.getCraftDurationTicks(),
                    craft.getCraftDurationTicks() / 20.0), TextColor.ANSI.CYAN_BRIGHT));
        } else {
            lines.add(new DisplayLine("Electrical power is introduced when you build a generator.",
                    TextColor.ANSI.WHITE));
        }
        if (requestedMultiplier == null) {
            lines.add(new DisplayLine("Crafting paused: enter a valid multiplier.", TextColor.ANSI.RED_BRIGHT));
        } else if (!plan.craftable()) {
            String reason = plan.reason();
            String diagnostic = reason.toLowerCase(java.util.Locale.ROOT);
            if (!energyRelevant && (diagnostic.contains("energy") || diagnostic.contains("voltage")
                    || diagnostic.contains("network limit"))) {
                reason = "Unlock powered recipes by building your first generator.";
            }
            lines.add(new DisplayLine("Unavailable: " + reason, TextColor.ANSI.WHITE));
        } else if (plan.parallel() < requestedMultiplier) {
            String reason = plan.limitingCondition().isBlank() ? "Current machine or resources are limiting."
                    : plan.limitingCondition();
            lines.add(new DisplayLine("Limited: x%d / x%d — %s".formatted(
                    plan.parallel(), requestedMultiplier, reason), TextColor.ANSI.YELLOW_BRIGHT));
            plan.outputs().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey(Comparator.comparing(item -> item.name,
                            String.CASE_INSENSITIVE_ORDER)))
                    .forEach(entry -> lines.add(new DisplayLine("Feasible output: %s x%d"
                            .formatted(entry.getKey().displayName(), entry.getValue()),
                            TextColor.ANSI.YELLOW_BRIGHT)));
        } else {
            String ready = energyRelevant
                    ? "Ready: x%d | %d EU | %d ticks (%.1f s)".formatted(
                            plan.parallel(), plan.totalEnergy(), plan.durationTicks(),
                            plan.durationTicks() / 20.0)
                    : "Ready: x%d | %d ticks (%.1f s)".formatted(
                            plan.parallel(), plan.durationTicks(), plan.durationTicks() / 20.0);
            lines.add(new DisplayLine(ready, TextColor.ANSI.GREEN_BRIGHT));
            if (plan.requiredAmperage() > 0) {
                lines.add(new DisplayLine("%,d A at %s · %d overclocks".formatted(
                        plan.requiredAmperage(), plan.operatingVoltage(), plan.overclockLevels()),
                        TextColor.ANSI.DEFAULT));
            }
        }
        if (plan.subTickParallelBonus() > 0) {
            lines.add(new DisplayLine("Sub-tick capacity: +%,d parallel".formatted(plan.subTickParallelBonus()),
                    TextColor.ANSI.DEFAULT));
        }
        content.setLines(lines, recipeChanged);
        update();
    }

    private static String requestedQuantity(long amount, long multiplier) {
        try {
            return " -> " + Math.multiplyExact(amount, multiplier) + " mB";
        } catch (ArithmeticException exception) {
            return " -> exceeds supported quantity";
        }
    }

    private record DisplayLine(String text, TextColor color) { }

    private static final class CraftInfoContent extends AbstractInteractableComponent<CraftInfoContent> {
        private List<DisplayLine> lines = List.of();
        private int scrollOffset;
        private int lastColumns;
        private int lastRows;

        private void setLines(List<DisplayLine> lines, boolean resetScroll) {
            this.lines = List.copyOf(lines);
            if (resetScroll) scrollOffset = 0;
            clampScroll();
            invalidate();
        }

        private void scrollBy(int amount) {
            if (amount == 0) return;
            scrollOffset += amount;
            clampScroll();
            invalidate();
        }

        @Override
        protected Interactable.Result handleKeyStroke(KeyStroke key) {
            if (key.getKeyType() == KeyType.ArrowUp) {
                scrollBy(-1);
                return Interactable.Result.HANDLED;
            }
            if (key.getKeyType() == KeyType.ArrowDown) {
                scrollBy(1);
                return Interactable.Result.HANDLED;
            }
            if (key.getKeyType() == KeyType.PageUp) {
                scrollBy(-4);
                return Interactable.Result.HANDLED;
            }
            if (key.getKeyType() == KeyType.PageDown) {
                scrollBy(4);
                return Interactable.Result.HANDLED;
            }
            return super.handleKeyStroke(key);
        }

        private List<DisplayLine> visibleLines(int columns, int rows) {
            lastColumns = Math.max(0, columns);
            lastRows = Math.max(0, rows);
            List<DisplayLine> wrapped = wrapLines(lastColumns);
            clampScroll(wrapped.size(), lastRows);
            int end = Math.min(wrapped.size(), scrollOffset + lastRows);
            List<DisplayLine> visible = new ArrayList<>(wrapped.subList(scrollOffset, end));
            if (!visible.isEmpty() && lastColumns >= 3) {
                if (scrollOffset > 0) {
                    int first = 0;
                    DisplayLine line = visible.get(first);
                    visible.set(first, new DisplayLine(mark(line.text(), lastColumns, '^'), line.color()));
                }
                if (end < wrapped.size()) {
                    int last = visible.size() - 1;
                    DisplayLine line = visible.get(last);
                    visible.set(last, new DisplayLine(mark(line.text(), lastColumns, 'v'), line.color()));
                }
            }
            return List.copyOf(visible);
        }

        private List<DisplayLine> wrapLines(int columns) {
            if (columns <= 0) return List.of();
            List<DisplayLine> result = new ArrayList<>();
            for (DisplayLine line : lines) {
                String remaining = line.text();
                if (remaining.isEmpty()) {
                    result.add(line);
                    continue;
                }
                StringBuilder current = new StringBuilder();
                int currentWidth = 0;
                for (int codePoint : remaining.codePoints().toArray()) {
                    String character = new String(Character.toChars(codePoint));
                    int characterWidth = TerminalTextUtils.getColumnWidth(character);
                    if (characterWidth > columns) {
                        if (!current.isEmpty()) {
                            result.add(new DisplayLine(current.toString(), line.color()));
                            current.setLength(0);
                            currentWidth = 0;
                        }
                        result.add(new DisplayLine("?", line.color()));
                    } else {
                        if (currentWidth + characterWidth > columns) {
                            result.add(new DisplayLine(current.toString(), line.color()));
                            current.setLength(0);
                            currentWidth = 0;
                        }
                        current.append(character);
                        currentWidth += characterWidth;
                    }
                }
                if (!current.isEmpty()) result.add(new DisplayLine(current.toString(), line.color()));
            }
            return result;
        }

        private static String mark(String text, int columns, char marker) {
            String clipped = clip(text, Math.max(0, columns - 2));
            return clip(clipped + " " + marker, columns);
        }

        private void clampScroll() {
            if (lastColumns > 0 && lastRows > 0) {
                clampScroll(wrapLines(lastColumns).size(), lastRows);
            } else {
                scrollOffset = Math.max(0, scrollOffset);
            }
        }

        private void clampScroll(int totalLines, int visibleRows) {
            scrollOffset = Math.clamp(scrollOffset, 0, Math.max(0, totalLines - visibleRows));
        }

        @Override
        protected InteractableRenderer<CraftInfoContent> createDefaultRenderer() {
            return new InteractableRenderer<>() {
                @Override
                public TerminalSize getPreferredSize(CraftInfoContent component) {
                    return new TerminalSize(28, Math.clamp(component.lines.size(), 1, 8));
                }

                @Override
                public void drawComponent(TextGUIGraphics graphics, CraftInfoContent component) {
                    graphics.applyThemeStyle(component.getThemeDefinition().getNormal()).fill(' ');
                    List<DisplayLine> visible = component.visibleLines(
                            graphics.getSize().getColumns(), graphics.getSize().getRows());
                    for (int row = 0; row < visible.size(); row++) {
                        DisplayLine line = visible.get(row);
                        graphics.setForegroundColor(DesktopTheme.semantic(component, line.color()));
                        graphics.putString(0, row, line.text());
                    }
                }

                @Override
                public com.googlecode.lanterna.TerminalPosition getCursorLocation(CraftInfoContent component) {
                    return null;
                }
            };
        }

        private static String clip(String text, int maxColumns) {
            StringBuilder result = new StringBuilder();
            int width = 0;
            for (int codePoint : text.codePoints().toArray()) {
                String character = new String(Character.toChars(codePoint));
                int characterWidth = TerminalTextUtils.getColumnWidth(character);
                if (width + characterWidth > maxColumns) break;
                result.append(character);
                width += characterWidth;
            }
            return result.toString();
        }
    }
}
