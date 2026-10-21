package de.stevee.API.Craft;

import de.stevee.API.Items.Item;
import de.stevee.API.Items.ItemRegistry;
import de.stevee.API.Items.Items;
import de.stevee.API.Items.Tool;
import de.stevee.API.Material.Material;
import de.stevee.API.Material.MaterialTags;
import de.stevee.API.Material.Materials;
import de.stevee.API.Fluid.Fluid;
import de.stevee.API.Fluid.FluidRegistry;
import de.stevee.API.Fluid.Fluids;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Machine.MachineCatalog;
import de.stevee.API.Craft.recipes.MaterialRecipes;
import de.stevee.API.services.QuestService;

import java.util.*;

public final class RecipeCatalog {
    private static final Map<String, String> DOCUMENTED_CONTENT_EXCEPTIONS = Map.of(
            Items.None.id(), "Sentinel item used for missing-content and error states",
            Items.Lapis.id(), "Legacy farmable raw resource with no current processing recipe",
            Machines.TEST_MACHINE.id(), "Test fixture machine excluded from production content");
    private static final Map<String, Integer> counts = new LinkedHashMap<>();
    private static Set<String> auditedItemIds;
    private static Set<String> auditedFluidIds;
    private static Set<String> auditedRecipeIds;
    private static Set<String> auditedSourceItemIds;

    private RecipeCatalog() { }

    public static void record(String category) {
        counts.merge(category, 1, Integer::sum);
    }

    public static Map<String, Integer> countsByCategory() {
        return Collections.unmodifiableMap(counts);
    }

    public static int count() { return RecipeRegistry.byId().size(); }

    public static synchronized void freezeCatalog() {
        if (auditedItemIds != null) return;
        auditedItemIds = ItemRegistry.byId().keySet();
        auditedFluidIds = FluidRegistry.byId().keySet();
        auditedRecipeIds = RecipeRegistry.byId().keySet();
        auditedSourceItemIds = ItemRegistry.all().stream()
                .filter(item -> item.farmable || item.showing || item.getQuantity() > 0)
                .map(Item::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public static List<String> validate() {
        List<String> errors = new ArrayList<>();
        List<Recipe> catalogRecipes = RecipeRegistry.all().stream()
                .filter(recipe -> auditedRecipeIds == null || auditedRecipeIds.contains(recipe.id()))
                .toList();
        Map<String, List<Recipe>> displayNames = catalogRecipes.stream()
                .collect(java.util.stream.Collectors.groupingBy(
                        craft -> craft.displayName().toLowerCase(Locale.ROOT)));
        displayNames.forEach((name, recipes) -> {
            if (recipes.size() > 1) {
                errors.add("Duplicate craft display name: " + name + " (" + recipes.stream()
                        .map(Recipe::getId).sorted(String.CASE_INSENSITIVE_ORDER)
                        .collect(java.util.stream.Collectors.joining(", ")) + ")");
            }
        });
        for (Recipe craft : catalogRecipes) {
            if (craft.getIngredients().isEmpty() && craft.getFluidIngredients().isEmpty()
                    || craft.getProducts().isEmpty() && craft.getFluidProducts().isEmpty()) {
                errors.add(craft.getId() + ": missing ingredients or outputs");
            }
            for (Item item : craft.getIngredients().keySet()) {
                if (!Items.Items_List.contains(item)) errors.add(craft.getId() + ": unregistered input " + item.name);
            }
            for (Item item : craft.getProducts().keySet()) {
                if (!Items.Items_List.contains(item)) errors.add(craft.getId() + ": unregistered output " + item.name);
                if (item instanceof Tool && !craft.getToolOutputTiers().containsKey(item)) {
                    errors.add(craft.getId() + ": tool output is missing its result tier");
                }
            }
            if (craft.getRequiredMachine() == null) {
                errors.add(craft.getId() + ": missing machine requirement");
            } else if (!MachineCatalog.supportsVoltage(craft.getRequiredMachine(), craft.getRequiredVoltage())) {
                errors.add(craft.getId() + ": " + craft.getRequiredMachine().displayName()
                        + " does not support required " + craft.getRequiredVoltage() + " voltage");
            } else if ((!craft.getFluidIngredients().isEmpty() || !craft.getFluidProducts().isEmpty())
                    && craft.getRequiredMachine().getFluidTank().capacity() < 1) {
                errors.add(craft.getId() + ": fluid recipe requires a machine with a tank");
            } else if (!craft.getFluidIngredients().isEmpty() || !craft.getFluidProducts().isEmpty()) {
                long inputCapacity = totalVolume(craft.getFluidIngredients());
                long outputCapacity = totalVolume(craft.getFluidProducts());
                long machineCapacity = craft.getRequiredMachine().getFluidTank().capacity();
                if (inputCapacity > machineCapacity || outputCapacity > machineCapacity) {
                    errors.add(craft.getId() + ": single-craft fluid volume exceeds machine tank capacity");
                }
            }
        }
        errors.addAll(RecipeRegistry.validate());
        errors.addAll(MachineCatalog.validate());
        errors.addAll(MaterialRecipes.validateAlloyDefinitions());
        CoverageReport coverage = coverageReport();
        for (Machine machine : Machines.machines) {
            if (!machine.isGenerator() || machine.getGeneratorFuelFluid() == null) continue;
            RouteStatus fuelStatus = coverage.fluidStatuses()
                    .get(machine.getGeneratorFuelFluid().id());
            if (fuelStatus == null || fuelStatus == RouteStatus.UNRESOLVED) {
                errors.add(machine.id() + ": generator fuel has no reachable production route: "
                        + machine.getGeneratorFuelFluid().id());
            }
        }
        coverage.unresolvedItems().forEach(id -> errors.add("No reachable production route for item " + id
                + " (" + String.join(" | ", coverage.blockedRoutes().getOrDefault(id, List.of("no recipe")))
                + ")"));
        coverage.unresolvedFluids().forEach(id -> errors.add("No reachable source or production route for fluid " + id));
        return List.copyOf(errors);
    }

    private static long totalVolume(Map<Fluid, Long> fluids) {
        long total = 0;
        for (long volume : fluids.values()) total = Math.addExact(total, volume);
        return total;
    }

    public static CoverageReport coverageReport() {
        Set<String> itemIds = auditedItemIds == null ? ItemRegistry.byId().keySet() : auditedItemIds;
        Set<String> fluidIds = auditedFluidIds == null ? FluidRegistry.byId().keySet() : auditedFluidIds;
        Set<String> recipeIds = auditedRecipeIds == null ? RecipeRegistry.byId().keySet() : auditedRecipeIds;
        Set<String> sourceItemIds = auditedSourceItemIds == null
                ? ItemRegistry.all().stream().filter(item -> item.farmable || item.showing || item.getQuantity() > 0)
                .map(Item::id).collect(java.util.stream.Collectors.toUnmodifiableSet())
                : auditedSourceItemIds;
        List<Recipe> recipes = RecipeRegistry.all().stream()
                .filter(recipe -> recipeIds.contains(recipe.id())).toList();
        Set<Item> recipeItems = new HashSet<>();
        Set<Fluid> recipeFluids = new HashSet<>();
        recipes.forEach(recipe -> {
            recipeItems.addAll(recipe.itemInputs().keySet());
            recipeItems.addAll(recipe.itemOutputs().keySet());
            recipeItems.add(recipe.machine());
            recipeItems.addAll(recipe.requiredTools().keySet());
            recipeFluids.addAll(recipe.fluidInputs().keySet());
            recipeFluids.addAll(recipe.fluidOutputs().keySet());
        });
        Set<Item> reachableItems = new HashSet<>();
        Set<Item> exceptions = Set.of(Items.None, Machines.NONE, Machines.TEST_MACHINE);
        for (Item item : ItemRegistry.all().stream().filter(item -> itemIds.contains(item.id())).toList()) {
            if (item.farmable || sourceItemIds.contains(item.id()) || exceptions.contains(item)) {
                reachableItems.add(item);
            }
        }
        Set<Fluid> reachableFluids = new HashSet<>(Set.of(Fluids.WATER, Fluids.AIR, Fluids.CRUDE_OIL));
        boolean changed;
        do {
            changed = false;
            for (Recipe recipe : recipes) {
                if (!QuestService.getInstance().isUnlockReachable(recipe.unlockKey())) continue;
                if (recipe.itemInputs().keySet().stream().anyMatch(input -> !reachableItems.contains(input))
                        || recipe.fluidInputs().keySet().stream().anyMatch(input -> !reachableFluids.contains(input))
                        || recipe.requiredTools().keySet().stream().anyMatch(tool -> !reachableItems.contains(tool))) {
                    continue;
                }
                Machine machine = recipe.machine();
                if (machine != Machines.NONE && !reachableItems.contains(machine)) continue;
                changed |= reachableItems.addAll(recipe.itemOutputs().keySet());
                changed |= reachableFluids.addAll(recipe.fluidOutputs().keySet());
            }
        } while (changed);

        Map<String, RouteStatus> itemStatuses = new LinkedHashMap<>();
        for (Item item : ItemRegistry.all().stream().filter(item -> itemIds.contains(item.id())).toList()) {
            RouteStatus status = exceptions.contains(item) ? RouteStatus.INTENTIONAL_EXCEPTION
                    : item.farmable || sourceItemIds.contains(item.id()) ? RouteStatus.SOURCE
                    : reachableItems.contains(item) ? RouteStatus.ROUTABLE : RouteStatus.UNRESOLVED;
            itemStatuses.put(item.id(), status);
        }
        Map<String, RouteStatus> fluidStatuses = new LinkedHashMap<>();
        for (Fluid fluid : FluidRegistry.all().stream().filter(fluid -> fluidIds.contains(fluid.id())).toList()) {
            RouteStatus status = reachableFluids.contains(fluid)
                    ? Set.of(Fluids.WATER, Fluids.AIR, Fluids.CRUDE_OIL).contains(fluid)
                    ? RouteStatus.SOURCE : RouteStatus.ROUTABLE
                    : RouteStatus.UNRESOLVED;
            fluidStatuses.put(fluid.id(), status);
        }
        List<String> unresolvedItems = itemStatuses.entrySet().stream()
                .filter(entry -> entry.getValue() == RouteStatus.UNRESOLVED)
                .map(Map.Entry::getKey).toList();
        List<String> unresolvedFluids = fluidStatuses.entrySet().stream()
                .filter(entry -> entry.getValue() == RouteStatus.UNRESOLVED)
                .map(Map.Entry::getKey).toList();
        Map<String, List<String>> blockedRoutes = new LinkedHashMap<>();
        for (String id : unresolvedItems) {
            Item item = ItemRegistry.get(id);
            List<String> blockers = recipes.stream()
                    .filter(recipe -> recipe.itemOutputs().containsKey(item))
                    .map(recipe -> {
                        List<String> missing = new ArrayList<>();
                        recipe.itemInputs().keySet().stream().filter(input -> !reachableItems.contains(input))
                                .forEach(input -> missing.add("item " + input.id()));
                        recipe.fluidInputs().keySet().stream().filter(input -> !reachableFluids.contains(input))
                                .forEach(input -> missing.add("fluid " + input.id()));
                        if (!QuestService.getInstance().isUnlockReachable(recipe.unlockKey())) {
                            missing.add("unlock " + recipe.unlockKey());
                        }
                        recipe.requiredTools().keySet().stream().filter(tool -> !reachableItems.contains(tool))
                                .forEach(tool -> missing.add("tool " + tool.id()));
                        if (recipe.machine() != Machines.NONE && !reachableItems.contains(recipe.machine())) {
                            missing.add("machine " + recipe.machine().id());
                        }
                        return recipe.id() + ": " + (missing.isEmpty() ? "unknown dependency" : String.join(", ", missing));
                    }).toList();
            blockedRoutes.put(id, blockers);
        }
        List<String> unreferencedItems = ItemRegistry.all().stream()
                .filter(item -> itemIds.contains(item.id()) && !recipeItems.contains(item))
                .map(Item::id).toList();
        List<String> unreferencedFluids = FluidRegistry.all().stream()
                .filter(fluid -> fluidIds.contains(fluid.id()) && !recipeFluids.contains(fluid))
                .map(Fluid::id).toList();
        return new CoverageReport(itemStatuses, fluidStatuses, unresolvedItems, unresolvedFluids,
                blockedRoutes, unreferencedItems, unreferencedFluids, DOCUMENTED_CONTENT_EXCEPTIONS);
    }

    public enum RouteStatus { SOURCE, ROUTABLE, INTENTIONAL_EXCEPTION, UNRESOLVED }

    public record CoverageReport(Map<String, RouteStatus> itemStatuses,
                                 Map<String, RouteStatus> fluidStatuses,
                                 List<String> unresolvedItems,
                                 List<String> unresolvedFluids,
                                 Map<String, List<String>> blockedRoutes,
                                 List<String> unreferencedItems,
                                 List<String> unreferencedFluids,
                                 Map<String, String> documentedExceptions) {
        public CoverageReport {
            itemStatuses = Map.copyOf(itemStatuses);
            fluidStatuses = Map.copyOf(fluidStatuses);
            unresolvedItems = List.copyOf(unresolvedItems);
            unresolvedFluids = List.copyOf(unresolvedFluids);
            blockedRoutes = Map.copyOf(blockedRoutes);
            unreferencedItems = List.copyOf(unreferencedItems);
            unreferencedFluids = List.copyOf(unreferencedFluids);
            documentedExceptions = Map.copyOf(documentedExceptions);
        }

        public long routedItemCount() {
            return itemStatuses.values().stream()
                    .filter(status -> status == RouteStatus.SOURCE || status == RouteStatus.ROUTABLE
                            || status == RouteStatus.INTENTIONAL_EXCEPTION)
                    .count();
        }
    }

    public static Item item(String name) {
        Item item = Items.find(name);
        if (item == null) throw new IllegalStateException("Recipe database references missing item: " + name);
        return item;
    }

    public static Item materialItem(Material material, Material.FLAGS form) {
        return MaterialTags.forForm(form).get(material);
    }
}
