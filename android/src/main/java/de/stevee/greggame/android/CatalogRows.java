package de.stevee.greggame.android;

import de.stevee.greggame.android.GameDashboard.Row;
import de.stevee.greggame.android.GameDashboard.RowStatus;
import de.stevee.greggame.android.GameDashboard.Tone;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.crafting.RecipeVisibility;
import de.stevee.greggame.domain.crafting.autocrafting.AutomationVisibility;
import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.domain.inventory.InventoryPins;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.quest.QuestService;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class CatalogRows {
    private static final ThreadLocal<NumberFormat> QUANTITIES = ThreadLocal.withInitial(NumberFormat::getIntegerInstance);
    private final List<InventoryEntry> inventory = new ArrayList<>();
    private final List<RecipeEntry> recipes = new ArrayList<>();
    private List<RecipeEntry> visibleRecipes = List.of();
    private List<RecipeEntry> filteredRecipes = List.of();
    private CraftAccess access;
    private String craftQuery;

    CatalogRows(Consumer<Item> inspectItem, Consumer<Recipe> inspectRecipe) {
        for (Item item : ItemRegistry.all()) {
            String title = item.displayName();
            inventory.add(new InventoryEntry(item, normalize(title), inventoryRow(item, title, ""),
                    inventoryRow(item, title, "Pinned"), () -> inspectItem.accept(item)));
        }
        for (Recipe recipe : RecipeRegistry.all()) {
            String title = recipe.displayName();
            String detail = recipe.category() + " · " + recipe.voltage();
            var row = new Row(title, detail, "Max —", Tone.NORMAL, -1, null, true,
                    () -> recipeStatus(detail, recipe.getPlan(), false));
            recipes.add(new RecipeEntry(recipe, normalize(title + " " + detail), row, () -> inspectRecipe.accept(recipe)));
        }
    }

    void inventory(String query, BiConsumer<Row, Runnable> add) {
        Set<String> pins = Set.copyOf(InventoryPins.snapshot());
        if (!pins.isEmpty()) {
            for (InventoryEntry entry : inventory) {
                if (pins.contains(entry.item().id()) && AutomationVisibility.showsItem(entry.item())
                        && (entry.search() + " pinned").contains(query)) {
                    add.accept(entry.pinnedRow(), entry.open());
                }
            }
        }
        for (InventoryEntry entry : inventory) {
            if (entry.search().contains(query) && entry.item().getQuantity() > 0
                    && !pins.contains(entry.item().id()) && AutomationVisibility.showsItem(entry.item())) {
                add.accept(entry.row(), entry.open());
            }
        }
    }

    void craft(VF voltage, String query, BiConsumer<Row, Runnable> add) {
        boolean hasGenerator = MachineRegistry.all().stream()
                .anyMatch(machine -> machine.isGenerator() && machine.getCount() > 0);
        var current = new CraftAccess(voltage, hasGenerator, QuestService.getInstance().getUnlockedKeys());
        if (!current.equals(access)) {
            access = current;
            var visible = RecipeVisibility.craftMenuAt(voltage, hasGenerator);
            visibleRecipes = recipes.stream().filter(entry -> visible.test(entry.recipe()))
                    .collect(de.stevee.greggame.shared.util.StreamLists.toReadOnlyList());
            craftQuery = null;
        }
        if (!query.equals(craftQuery)) {
            craftQuery = query;
            filteredRecipes = query.isEmpty() ? visibleRecipes
                    : visibleRecipes.stream().filter(entry -> entry.search().contains(query))
                    .collect(de.stevee.greggame.shared.util.StreamLists.toReadOnlyList());
        }
        for (RecipeEntry entry : filteredRecipes) add.accept(entry.row(), entry.open());
    }

    static RowStatus recipeStatus(String detail, Recipe.Plan plan, boolean showDiagnostic) {
        String badge = plan.craftable() ? "Max " + quantity(plan.parallel()) : showDiagnostic ? "Blocked" : "Max ×0";
        if (showDiagnostic) {
            detail += plan.craftable() ? "\n%,d EU · %,d ticks".formatted(plan.totalEnergy(), plan.durationTicks())
                    : "\n" + plan.reason();
        }
        return new RowStatus(detail, badge, plan.craftable() ? Tone.READY : Tone.WAITING);
    }

    static String quantity(long count) {
        return "×" + QUANTITIES.get().format(count);
    }

    static String normalize(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    private static Row inventoryRow(Item item, String title, String detail) {
        return new Row(title, detail, "", Tone.NORMAL, -1, null, true, null, item::getQuantity);
    }

    private record InventoryEntry(Item item, String search, Row row, Row pinnedRow, Runnable open) {}
    private record RecipeEntry(Recipe recipe, String search, Row row, Runnable open) {}
    private record CraftAccess(VF voltage, boolean hasGenerator, Set<String> unlocks) {}
}
