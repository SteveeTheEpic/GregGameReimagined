package de.stevee.greggame.domain.crafting;

import de.stevee.greggame.data.recipe.BuiltInRecipes;
import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineDevelopment;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.NanochipComplex;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;
import de.stevee.greggame.domain.quest.QuestDefinition;
import de.stevee.greggame.domain.quest.QuestGoal;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgressionReachabilityTest {
    @Test
    void freshWorldHasAProductionRouteForEveryRecipeAndMandatoryQuest() {
        assertCampaignReachable(Machines.NAQUADAH_FUEL_REACTOR.getFamily(), "main.zpm-fuel");
        assertCampaignReachable(Machines.GENERATORS.get(Tier.ZPM).getFamily(), "side.naquadah-fuel");
    }

    private static void assertCampaignReachable(String disabledGeneratorFamily, String requiredPowerQuest) {
        ContentBootstrap.initialize();
        var campaign = new Campaign(disabledGeneratorFamily);
        campaign.explore();
        var missingQuests = QuestService.getInstance().getDefinitions().stream()
                .filter(quest -> quest.mandatory() || quest.id().equals(requiredPowerQuest)
                        || quest.id().endsWith("-extraction") || quest.id().endsWith("-supply")
                        || quest.id().startsWith("side.stargate-")
                        || quest.id().equals("side.nanochip-complex") || quest.id().equals("side.nano-forge"))
                .filter(quest -> !campaign.completed.contains(quest.id()))
                .map(quest -> quest.id() + " " + quest.goals().stream()
                        .filter(goal -> !campaign.canMeet(goal)).map(QuestGoal::target).toList())
                .toList();
        var missingRecipes = campaign.recipes.stream().map(Recipe::id)
                .filter(id -> !campaign.crafted.contains(id)).toList();
        assertTrue(missingQuests.isEmpty(), () -> "Unreachable quests via " + requiredPowerQuest + ": " + missingQuests);
        assertEquals(VF.MAX, campaign.grid);
        assertTrue(missingRecipes.isEmpty(), () -> "Unreachable recipes via " + requiredPowerQuest + ": " + missingRecipes);
    }

    // Follow repeatable sources from a fresh world. A reached route can be repeated for
    // materials and machines consumed by upgrades. Quantities and timing are tested separately.
    private static final class Campaign {
        private final String disabledGeneratorFamily;
        private final List<Recipe> recipes = BuiltInRecipes.generate();
        private final Set<Item> stock = new HashSet<>(Set.of(Items.Omnitool, Machines.NONE, Machines.CRAFTING_TABLE));
        private final Set<Item> produced = new HashSet<>();
        private final Set<Fluid> fluids = new HashSet<>(Set.of(Fluids.WATER, Fluids.AIR, Fluids.CRUDE_OIL));
        private final Set<String> unlocked = new HashSet<>(QuestService.ProgressSnapshot.empty().unlocked());
        private final Set<String> completed = new HashSet<>();
        private final Set<String> crafted = new HashSet<>();
        private final Set<String> operated = new HashSet<>();
        private final Set<String> commissioned = new HashSet<>();
        private VF grid = VF.ULV;

        private Campaign(String disabledGeneratorFamily) {
            this.disabledGeneratorFamily = disabledGeneratorFamily;
        }

        private void explore() {
            int previous;
            do {
                previous = reachedCount();
                int toolTier = Arrays.stream(Tier.values()).filter(tier -> stock.contains(Items.omnitool(tier)))
                        .mapToInt(Tier::ordinal).max().orElseThrow();
                ItemRegistry.all().stream().filter(item -> item.farmable && item.requiredTier <= toolTier)
                        .forEach(item -> {
                            stock.add(item);
                            produced.add(item);
                        });
                updateGrid();
                recipes.forEach(this::tryRecipe);
                if (canRunNanochip()) operated.add(Machines.NANOCHIP_ASSEMBLY_COMPLEX.id());
                QuestService.getInstance().getDefinitions().stream()
                        .filter(quest -> quest.prerequisitesMet(completed))
                        .filter(quest -> quest.goalMode() == QuestDefinition.GoalMode.ALL
                                ? quest.goals().stream().allMatch(this::canMeet)
                                : quest.goals().stream().anyMatch(this::canMeet))
                        .filter(quest -> completed.add(quest.id()))
                        .forEach(quest -> unlocked.addAll(quest.rewards()));
            } while (reachedCount() != previous);
        }

        private int reachedCount() {
            return stock.size() + produced.size() + fluids.size() + completed.size()
                    + crafted.size() + operated.size() + commissioned.size() + grid.ordinal();
        }

        private void updateGrid() {
            int bufferTier = Machines.ENERGY_STORAGE.values().stream().filter(stock::contains)
                    .mapToInt(storage -> storage.getStorageVoltageTier().ordinal()).max().orElse(VF.ULV.ordinal());
            for (Machine generator : Machines.machines) {
                VF voltage = generator.getVoltageTier();
                if (voltage.ordinal() > grid.ordinal() && voltage.ordinal() <= bufferTier && canGenerate(generator)) {
                    grid = voltage;
                }
            }
        }

        private void tryRecipe(Recipe recipe) {
            if (!unlocked(recipe.unlockKey()) || !unlocked(recipe.machine().getOperationUnlockKey())
                    || recipe.energyPerTick() > 0 && grid.ordinal() < recipe.voltage().ordinal()
                    || !stock.containsAll(recipe.itemInputs().keySet())
                    || !fluids.containsAll(recipe.fluidInputs().keySet())
                    || recipe.requiredTools().entrySet().stream().anyMatch(entry ->
                            !stock.contains(entry.getKey()) || entry.getKey().getTier() < entry.getValue().ordinal())) {
                return;
            }
            for (Machine machine : Machines.machines) {
                if (!stock.contains(machine) || !recipe.matchesMachine(machine)
                        || !unlocked(machine.getOperationUnlockKey()) || !canForm(machine)
                        || !supports(machine, recipe.voltage(), recipe.energyPerTick())
                        || !canDevelop(machine, recipe.requiredDevelopmentTier())
                        || recipe.requiredCoilTemperature() > 0 && !hasCoil(machine, recipe.requiredCoilTemperature())) {
                    continue;
                }
                if (!recipe.fluidInputs().isEmpty() || !recipe.fluidOutputs().isEmpty()) {
                    long capacity = machine.getFluidTank().capacity();
                    if (capacity < recipe.fluidInputs().values().stream().mapToLong(Long::longValue).sum()
                            || capacity < recipe.fluidOutputs().values().stream().mapToLong(Long::longValue).sum()) continue;
                }
                operated.add(machine.id());
                if (recipe.commissions(machine)) commissioned.add(machine.id());
                crafted.add(recipe.id());
                stock.addAll(recipe.itemOutputs().keySet());
                produced.addAll(recipe.itemOutputs().keySet());
                fluids.addAll(recipe.fluidOutputs().keySet());
            }
        }

        private boolean canDevelop(Machine machine, int tier) {
            if (tier == 1) return true;
            var development = MachineDevelopment.forMachine(machine);
            if (development == null) return false;
            var progression = Progression.getInstance();
            for (int stage = 2; stage <= tier; stage++) {
                Tier requirement = development.requiredVoltage(stage);
                if (grid.ordinal() < requirement.getVoltage().ordinal()
                        || !stock.contains(progression.circuit(requirement))
                        || !supports(machine, requirement.getVoltage(), 0)) return false;
            }
            return true;
        }

        private boolean supports(Machine machine, VF voltage, long draw) {
            if (voltage.ordinal() > machine.getMaximumOperatingTier().ordinal()
                    || draw > voltage.getVoltage() * voltage.getMaxAmperage()
                    && !stock.contains(Machines.STELLAR_ENERGY_BANK)) return false;
            if (!machine.isMultiblock()) return voltage.ordinal() <= machine.getEffectiveVoltageTier().ordinal();
            var structure = machine.getAssembly().getDefinition();
            int hatches = structure.standardParts(hasCoil(machine, 0)).getOrDefault(MachinePart.ENERGY_INPUT, 0);
            VF hatch = machine.getEffectiveVoltageTier();
            while (hatch.ordinal() < voltage.ordinal()) {
                if (hatches == 0 || hatch == grid) return false;
                hatch = Progression.nextNetworkVoltage(hatch);
                var progression = Progression.getInstance();
                if (!stock.contains(progression.circuit(progression.tierForVoltage(hatch.ordinal())))) return false;
            }
            return draw <= voltage.getVoltage() * machine.getPortAmperage() * hatches;
        }

        private boolean canForm(Machine machine) {
            if (!machine.isMultiblock()) return true;
            var structure = machine.getAssembly().getDefinition();
            return structure.validate(structure.standardParts(hasCoil(machine, 0)), machine.getVoltageTier().ordinal(),
                    structure.requiredCasing(), structure.requiredCasingCount()).formed();
        }

        private boolean hasCoil(Machine machine, int temperature) {
            return machine.hasHeatingCoils() && Arrays.stream(HeatingCoil.values())
                    .anyMatch(coil -> coil.temperature() >= temperature && stock.contains(coil.item()));
        }

        private boolean canGenerate(Machine machine) {
            return machine.isGenerator() && !machine.getFamily().equals(disabledGeneratorFamily)
                    && stock.contains(machine) && canForm(machine)
                    && (machine.getGeneratorFuelFluid() == null || fluids.contains(machine.getGeneratorFuelFluid()))
                    && (machine.getGeneratorFuel() == null || stock.contains(machine.getGeneratorFuel()));
        }

        private boolean canRunNanochip() {
            var machine = Machines.NANOCHIP_ASSEMBLY_COMPLEX;
            return grid.ordinal() >= machine.getVoltageTier().ordinal() && stock.contains(machine) && canForm(machine)
                    && stock.containsAll(List.of(Items.PrintedCircuitBoard, Items.SolderingAlloy, Items.COPPER_WIRE))
                    && NanochipComplex.PRIMITIVE_LINE.stream().map(Items.NANOCHIP_MODULES::get).allMatch(stock::contains);
        }

        private boolean unlocked(String key) {
            return key == null || unlocked.contains(key);
        }

        private boolean canMeet(QuestGoal goal) {
            return switch (goal.type()) {
                case ITEM_PRODUCED -> produced.contains(ItemRegistry.get(goal.target()));
                case RECIPE_COMPLETED -> crafted.contains(goal.target());
                case MACHINE_CONSTRUCTED -> stock.contains(MachineRegistry.get(goal.target()));
                case MACHINE_OPERATED -> operated.contains(goal.target());
                case STATION_COMMISSIONED -> commissioned.contains(goal.target());
                case MULTIBLOCK_FORMED -> {
                    var machine = MachineRegistry.get(goal.target());
                    yield stock.contains(machine) && canForm(machine);
                }
                case GENERATOR_PRODUCED -> canGenerate(MachineRegistry.get(goal.target()));
                case GRID_VOLTAGE -> grid.ordinal() >= VF.valueOf(goal.target()).ordinal();
                case POWERED_RECIPE_COMPLETED -> recipes.stream()
                        .anyMatch(recipe -> recipe.energyPerTick() > 0 && crafted.contains(recipe.id()));
                case ITEM_LOGISTICS_TRANSFERRED -> {
                    String[] endpoints = goal.target().split("\\|", -1);
                    Machine source = MachineRegistry.get(endpoints[0]);
                    Machine destination = MachineRegistry.get(endpoints[1]);
                    Item item = ItemRegistry.get(endpoints[2]);
                    yield stock.contains(source) && stock.contains(destination) && recipes.stream()
                            .anyMatch(recipe -> crafted.contains(recipe.id())
                                    && recipe.matchesMachine(source) && recipe.getProducts().containsKey(item))
                            && recipes.stream().anyMatch(recipe -> crafted.contains(recipe.id())
                                    && recipe.matchesMachine(destination) && recipe.getIngredients().containsKey(item));
                }
                case ITEM_PINNED, PATTERN_CONFIGURED, AUTOCRAFT_REQUEST_COMPLETED -> false;
            };
        }
    }
}
