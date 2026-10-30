package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.progression.Progression;

import java.util.List;
import java.util.Map;
import java.util.Comparator;
import java.util.stream.Collectors;

/** Read-only catalog of machine definitions; independent of owned machine quantity. */
public final class MachineCatalog {
    private MachineCatalog() { }

    public static List<Machine> definitions() {
        return MachineRegistry.all().stream()
                .sorted(java.util.Comparator.comparing(Machine::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public static Map<MachineRole, List<Machine>> byRole() {
        return definitions().stream().collect(Collectors.groupingBy(
                Machine::getRole, () -> new java.util.EnumMap<>(MachineRole.class), Collectors.toList()));
    }

    public static Map<String, List<Machine>> byFamily() {
        return definitions().stream().collect(Collectors.groupingBy(
                Machine::getFamily, Collectors.toUnmodifiableList()));
    }

    public static List<String> supportedCategories(Machine machine) {
        return supportedRecipes(machine).stream()
                .map(Recipe::category).distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    public static List<Recipe> supportedRecipes(Machine machine) {
        if (machine == null) return List.of();
        return RecipeRegistry.all().stream()
                .filter(recipe -> supportsRecipe(machine, recipe))
                .sorted(Comparator.comparing(Recipe::category, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Recipe::displayName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Recipe::id, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private static boolean supportsRecipe(Machine machine, Recipe recipe) {
        boolean sameMachine = recipe.machine() == machine || recipe.machine() == machine.getDefinition();
        if (!sameMachine && !machine.canPerformFamilyOf(recipe.machine())) return false;
        int supportedTier = machine.isMultiblock()
                ? (machine.isInstance() ? machine.getEffectiveVoltageTier().ordinal()
                : machine.getMaximumOperatingTier().ordinal())
                : machine.getVoltageTier().ordinal();
        return recipe.voltage().ordinal() <= supportedTier;
    }

    public static Machine counterpart(Machine machine) {
        if (machine == null) return null;
        return MachineRegistry.all().stream()
                .filter(candidate -> candidate != machine
                        && candidate.getRole() == machine.getRole()
                        && candidate.getFamily().equals(machine.getFamily())
                        && candidate.getVariant() != machine.getVariant())
                .findFirst().orElse(null);
    }

    public static Recipe constructionRecipe(Machine machine) {
        if (machine == null) return null;
        return RecipeRegistry.all().stream()
                .filter(recipe -> recipe.itemOutputs().containsKey(machine))
                .findFirst().orElse(null);
    }

    public static boolean supportsVoltage(Machine machine, de.stevee.greggame.domain.energy.Energy.VF voltage) {
        if (machine == null || voltage == null) return false;
        if (machine.getVoltageTier().ordinal() >= voltage.ordinal()
                || machine.isMultiblock()
                && machine.getMaximumOperatingTier().ordinal() >= voltage.ordinal()) return true;
        return MachineRegistry.all().stream().anyMatch(candidate ->
                candidate.getRole() == machine.getRole()
                        && candidate.getVariant() == MachineVariant.MULTIBLOCK
                        && candidate.getFamily().equals(machine.getFamily())
                        && candidate.getMaximumOperatingTier().ordinal() >= voltage.ordinal());
    }

    public static List<String> validate() {
        List<String> errors = new java.util.ArrayList<>();
        List<Machine> authoredMachines = authoredDefinitions();
        Map<String, List<Machine>> displayNames = authoredMachines.stream()
                .collect(Collectors.groupingBy(machine -> machine.displayName().toLowerCase(java.util.Locale.ROOT)));
        displayNames.forEach((name, machines) -> {
            if (machines.size() > 1) {
                errors.add("Duplicate machine display name: " + name);
            }
        });
        Map<String, List<Machine>> families = authoredMachines.stream()
                .collect(Collectors.groupingBy(Machine::getFamily));
        for (Map.Entry<String, List<Machine>> family : families.entrySet()) {
            boolean hasSingleBlock = family.getValue().stream()
                    .anyMatch(machine -> machine.getVariant() == MachineVariant.SINGLE_BLOCK);
            boolean hasMultiblock = family.getValue().stream()
                    .anyMatch(machine -> machine.getVariant() == MachineVariant.MULTIBLOCK);
            boolean productionFamily = family.getValue().stream()
                    .anyMatch(machine -> machine.getRole() == MachineRole.PRODUCTION
                            && machine != Machines.TEST_MACHINE);
            boolean standaloneSpecialMachine = family.getValue().stream()
                    .anyMatch(machine -> machine == Machines.ELECTRIC_BLAST_FURNACE);
            if (!standaloneSpecialMachine && (productionFamily
                    || family.getValue().stream().anyMatch(machine -> machine.getRole() == MachineRole.GENERATOR))
                    && !(hasSingleBlock && hasMultiblock)) {
                errors.add(family.getKey()
                        + ": production family must have single-block and multiblock variants");
            }
        }
        for (Machine machine : authoredMachines) {
            if (machine != Machines.TEST_MACHINE
                    && machine.getRole() == MachineRole.PRODUCTION
                    && machine.getVariant() == MachineVariant.SINGLE_BLOCK
                    && machine.getVoltageTier() == de.stevee.greggame.domain.energy.Energy.VF.LV) {
                Recipe construction = constructionRecipe(machine);
                if (construction == null) {
                    errors.add(machine.id() + ": LV production machine has no construction recipe");
                } else if (construction.unlockKey() != null
                        && !construction.unlockKey().equals(
                        Progression.tierKey(Progression.Tier.LV, "machines"))) {
                    errors.add(machine.id() + ": LV production machine is gated beyond the initial LV unlock");
                }
            }
            if (machine.isGenerator()) {
                if (machine.getRole() != MachineRole.GENERATOR) {
                    errors.add(machine.id() + ": generator has a non-generator role");
                }
                if (machine.getGeneratorEuPerTick() < 1 || machine.getGeneratorBurnTicks() < 1) {
                    errors.add(machine.id() + ": generator output and burn duration must be positive");
                }
                if (machine.getGeneratorFuelFluid() == null && machine.getGeneratorFuel() == null) {
                    errors.add(machine.id() + ": generator fuel is missing");
                }
                if (machine.getGeneratorFuelFluid() != null
                        && FluidRegistry.get(machine.getGeneratorFuelFluid().id())
                        != machine.getGeneratorFuelFluid()) {
                    errors.add(machine.id() + ": generator fluid fuel is not canonically registered");
                }
                if (machine.getGeneratorFuelFluid() != null
                        && machine.getFluidTank().capacity() < machine.getGeneratorFluidConsumption()) {
                    errors.add(machine.id() + ": generator fuel consumption exceeds tank capacity");
                }
                if (machine.getGeneratorFuel() != null
                        && ItemRegistry.get(machine.getGeneratorFuel().id()) != machine.getGeneratorFuel()) {
                    errors.add(machine.id() + ": generator item fuel is not canonically registered");
                }
            }
            if (machine.isEnergyStorage() && machine.getRole() != MachineRole.ENERGY_STORAGE) {
                errors.add(machine.id() + ": energy storage has a non-storage role");
            }
            if (machine.isMultiblock()
                    && machine.getVariant() != MachineVariant.MULTIBLOCK) {
                errors.add(machine.id() + ": multiblock structure is not classified as a multiblock variant");
            }
        }
        return List.copyOf(errors);
    }

    private static List<Machine> authoredDefinitions() {
        java.util.Set<Machine> authored = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (java.lang.reflect.Field field : Machines.class.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isPublic(field.getModifiers())
                    || !java.lang.reflect.Modifier.isStatic(field.getModifiers())
                    || field.getName().equals("machines")) continue;
            try {
                Object value = field.get(null);
                if (value instanceof Machine machine) authored.add(machine);
                else if (value instanceof Map<?, ?> map) {
                    map.values().stream().filter(Machine.class::isInstance)
                            .map(Machine.class::cast).forEach(authored::add);
                } else if (value instanceof Iterable<?> iterable) {
                    java.util.stream.StreamSupport.stream(iterable.spliterator(), false)
                            .filter(Machine.class::isInstance)
                            .map(Machine.class::cast).forEach(authored::add);
                }
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("Cannot inspect machine catalog field " + field, exception);
            }
        }
        return authored.stream().toList();
    }
}
