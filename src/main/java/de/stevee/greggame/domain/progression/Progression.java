package de.stevee.greggame.domain.progression;

import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.crafting.Recipe;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.quest.QuestDefinition;
import de.stevee.greggame.domain.quest.QuestService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Getter
public final class Progression {
    private static final Progression INSTANCE = new Progression();
    private final List<Tier> tiers = List.of(Tier.values());
    private final Map<String, QuestRule> questRules = createQuestRules();
    private final Map<String, Progression.Tier> materialTiers = Map.ofEntries(
            Map.entry("Iron", Progression.Tier.ULV), Map.entry("Copper", Progression.Tier.ULV),
            Map.entry("Tin", Progression.Tier.ULV), Map.entry("Gold", Progression.Tier.LV),
            Map.entry("Steel", Progression.Tier.LV), Map.entry("Lead", Progression.Tier.LV),
            Map.entry("Nickel", Progression.Tier.LV), Map.entry("Silver", Progression.Tier.LV),
            Map.entry("Zinc", Progression.Tier.LV), Map.entry("Tungsten", Progression.Tier.HV),
            Map.entry("Chrome", Progression.Tier.LV), Map.entry("Manganese", Progression.Tier.MV),
            Map.entry("Molybdenum", Progression.Tier.HV), Map.entry("Vanadium", Progression.Tier.HV),
            Map.entry("Cobalt", Progression.Tier.HV), Map.entry("Osmium", Progression.Tier.LUV),
            Map.entry("Iridium", Progression.Tier.LUV),
            Map.entry("Platinum", Progression.Tier.IV), Map.entry("Palladium", Progression.Tier.IV),
            Map.entry("Rhodium", Progression.Tier.IV), Map.entry("Ruthenium", Progression.Tier.IV),
            Map.entry("Wrought Iron", Progression.Tier.ULV),
            Map.entry("Bronze", Progression.Tier.ULV),
            Map.entry("Brass", Progression.Tier.LV), Map.entry("Electrum", Progression.Tier.LV),
            Map.entry("Invar", Progression.Tier.MV), Map.entry("Kanthal", Progression.Tier.MV),
            Map.entry("Aluminium", Progression.Tier.MV),
            Map.entry("Stainless Steel", Progression.Tier.HV),
            Map.entry("Titanium", Progression.Tier.HV),
            Map.entry("Tungstensteel", Progression.Tier.IV),
            Map.entry("HSS-G", Progression.Tier.LUV),
            Map.entry("Rhodium-Plated Palladium", Progression.Tier.LUV),
            Map.entry("Magnetohydrodynamically Constrained Star Matter", Progression.Tier.UXV),
            Map.entry("MagMatter", Progression.Tier.UXV),
            Map.entry("Osmiridium", Progression.Tier.ZPM),
            Map.entry("Ruridit", Progression.Tier.ZPM),
            Map.entry("Naquadah", Progression.Tier.LUV),
            Map.entry("Enriched Naquadah", Progression.Tier.ZPM),
            Map.entry("Naquadria", Progression.Tier.UEV),
            Map.entry("Naquadah Alloy", Progression.Tier.UV),
            Map.entry("Neutronium", Progression.Tier.UHV),
            Map.entry("Cosmic Neutronium", Progression.Tier.UEV),
            Map.entry("Hypogen", Progression.Tier.UEV),
            Map.entry("Infinity", Progression.Tier.UEV),
            Map.entry("SpaceTime", Progression.Tier.UMV),
            Map.entry("Transcendent Metal", Progression.Tier.UIV),
            Map.entry("Eternity Alloy", Progression.Tier.MAX),
            Map.entry("Maximum Alloy", Progression.Tier.MAX)
    );

    private Progression() {
        for (Progression.Tier tier : tiers) {
            registerItem(tier.casingName());
            registerItem(tier.circuitName());
        }
    }

    public static Progression getInstance() { return INSTANCE; }

    /** The highest voltage supported by both generation and storage, independent of stored EU. */
    public static Energy.VF networkVoltage() {
        return Energy.getAvailableTier();
    }

    public static Energy.VF nextNetworkVoltage(Energy.VF current) {
        var ladder = Energy.VF.values();
        int next = current.ordinal() + 1;
        return next < ladder.length ? ladder[next] : null;
    }

    public Tier tier(String id) {
        for (Tier tier : tiers) if (tier.name().equalsIgnoreCase(id)) return tier;
        return null;
    }

    public Tier tierForVoltage(int voltageOrdinal) {
        Tier result = tiers.get(0);
        for (Tier tier : tiers) {
            if (tier.getVoltage().ordinal() > voltageOrdinal) break;
            result = tier;
        }
        return result;
    }

    public Tier materialTier(String materialName) {
        return materialTiers.getOrDefault(materialName, Tier.ULV);
    }

    public Machine stationFor(Tier tier) {
        return switch (tier) {
            case ULV -> Machines.MACERATOR;
            case LV -> Machines.BENDER;
            case MV -> Machines.INDUSTRIAL_ASSEMBLER;
            case HV -> Machines.BLAST_FURNACE;
            case EV -> Machines.ADVANCED_ASSEMBLER;
            case IV -> Machines.ASSEMBLY_LINE;
            case LUV -> Machines.INDUSTRIAL_FURNACE;
            case ZPM -> Machines.TRANSDIMENSIONAL_REACTOR;
            case UV -> Machines.QUANTUM_FABRICATOR;
            case UHV -> Machines.EVENT_HORIZON_FORGE;
            case UEV -> Machines.EXOTIC_MATTER_ASSEMBLER;
            case UIV -> Machines.COSMIC_ASSEMBLER;
            case UMV -> Machines.TRANSCENDENT_ASSEMBLER;
            case UXV -> Machines.SPACETIME_FABRICATOR;
            case OpV -> Machines.TEMPORAL_ASSEMBLER;
            case MAX -> Machines.SLAM;
        };
    }

    public boolean isUnlocked(Tier tier) {
        return Machines.machines.stream().anyMatch(machine -> machine.isAvailable()
                && machine.getVoltageTier().ordinal() >= tier.getVoltage().ordinal());
    }

    public boolean isEnergyRelevant() {
        return Machines.GENERATORS.values().stream().anyMatch(generator -> generator.getCount() > 0);
    }

    public Item casing(Tier tier) { return Items.find(tier.casingName()); }
    public Item circuit(Tier tier) { return Items.find(tier.circuitName()); }

    /** Returns the stable unlock identifier used by quests, recipes, and machine gates. */
    public static String tierKey(Tier tier, String milestone) {
        if (tier == null || milestone == null || milestone.isBlank()) {
            throw new IllegalArgumentException("Tier and progression milestone are required");
        }
        return "tier." + tier.name().toLowerCase(Locale.ROOT) + "." + milestone;
    }

    /** Whether the player has a built generator and energy buffer capable of this voltage tier. */
    public static boolean canAccess(Energy.VF voltage) {
        if (voltage == null) return false;
        return MachineRegistry.all().stream()
                .filter(Machine::isGenerator)
                .filter(generator -> generator.getCount() > 0)
                .anyMatch(generator -> generator.getVoltageTier().ordinal() >= voltage.ordinal()
                        && networkVoltage().ordinal() >= voltage.ordinal());
    }

    /** Free recipes do not require an electrical progression unlock. */
    public static boolean allowsRecipe(Recipe recipe) {
        return recipe != null && (recipe.getRequiredEnergy() == 0 || canAccess(recipe.getRequiredVoltage()));
    }

    /** Resolves recipe and machine unlock gates from the shared quest unlock state. */
    public static String recipeLock(Recipe recipe) {
        if (recipe == null) return "invalid recipe";
        String recipeUnlock = recipe.unlockKey();
        if (recipeUnlock != null && QuestService.getInstance().isUnlocked(recipeUnlock)) {
            return recipeUnlock;
        }
        String machineUnlock = recipe.machine().getOperationUnlockKey();
        return machineUnlock != null && QuestService.getInstance().isUnlocked(machineUnlock)
                ? machineUnlock : null;
    }

    public static boolean isRecipeUnlocked(Recipe recipe) {
        return recipeLock(recipe) == null;
    }

    /** Evaluates quest dependencies from the authoritative progression graph. */
    public static boolean prerequisitesMet(QuestDefinition quest, Set<String> completedQuestIds) {
        if (quest == null || completedQuestIds == null) return false;
        QuestRule rule = getInstance().questRules.get(quest.id());
        if (rule == null) return false;
        return rule.prerequisitesMet(completedQuestIds);
    }

    public static QuestRule questRule(String questId) {
        QuestRule rule = getInstance().questRules.get(questId);
        if (rule == null) throw new IllegalArgumentException("No progression rule for quest: " + questId);
        return rule;
    }

    public static List<String> validateQuestRules(Set<String> questIds) {
        List<String> errors = new java.util.ArrayList<>();
        Progression progression = getInstance();
        questIds.stream().filter(id -> !progression.questRules.containsKey(id))
                .forEach(id -> errors.add("Quest has no progression rule: " + id));
        progression.questRules.forEach((id, rule) -> {
            if (!questIds.contains(id)) errors.add("Progression rule references an unknown quest: " + id);
            rule.prerequisites().stream().filter(prerequisite -> !questIds.contains(prerequisite))
                    .forEach(prerequisite -> errors.add("Quest rule references an unknown prerequisite: "
                            + id + " -> " + prerequisite));
        });
        return List.copyOf(errors);
    }

    private static Map<String, QuestRule> createQuestRules() {
        Map<String, QuestRule> rules = new LinkedHashMap<>();
        putRule(rules, "main.starter-wood", QuestDefinition.PrerequisiteMode.ALL);
        putRule(rules, "main.first-tools", QuestDefinition.PrerequisiteMode.ALL, "main.starter-wood");
        putRule(rules, "main.essentials", QuestDefinition.PrerequisiteMode.ALL, "main.first-tools");
        putRule(rules, "main.workshop", QuestDefinition.PrerequisiteMode.ALL, "main.essentials");
        putRule(rules, "main.fuel", QuestDefinition.PrerequisiteMode.ALL, "main.workshop");
        putRule(rules, "main.metals", QuestDefinition.PrerequisiteMode.ALL, "main.fuel");
        putRule(rules, "main.steam-workshop", QuestDefinition.PrerequisiteMode.ALL, "main.metals");
        putRule(rules, "main.steel", QuestDefinition.PrerequisiteMode.ALL, "main.metals", "main.stone");
        putRule(rules, "main.ulv-parts", QuestDefinition.PrerequisiteMode.ALL, "main.steel");
        putRule(rules, "main.first-generator", QuestDefinition.PrerequisiteMode.ALL,
                "main.fuel", "main.metals");
        putRule(rules, "main.powered-machine", QuestDefinition.PrerequisiteMode.ALL, "main.first-generator");
        putRule(rules, "main.stone", QuestDefinition.PrerequisiteMode.ALL, "main.workshop");
        putRule(rules, "main.ulv-industry", QuestDefinition.PrerequisiteMode.ALL,
                "main.ulv-parts", "main.powered-machine");

        String previousOperation = "main.ulv-industry";
        List<Tier> tiers = List.of(Tier.values());
        for (int index = 1; index < tiers.size(); index++) {
            Tier tier = tiers.get(index);
            String id = tier.name().toLowerCase(Locale.ROOT);
            String partsId = "main." + id + "-components";
            String infrastructureId = "main." + id + "-infrastructure";
            String operationId = "main." + id + "-factory";
            putRule(rules, partsId, QuestDefinition.PrerequisiteMode.ALL, previousOperation);

            String fuelQuestId = switch (tier) {
                case LV -> "main.lv-fuel";
                case MV -> "main.mv-fuel";
                case ZPM -> "main.zpm-fuel";
                default -> null;
            };
            if (fuelQuestId != null) {
                putRule(rules, fuelQuestId, QuestDefinition.PrerequisiteMode.ALL, partsId);
            }
            if (tier == Tier.ZPM) {
                putRule(rules, infrastructureId, QuestDefinition.PrerequisiteMode.ANY,
                        fuelQuestId, "side.naquadah-fuel");
            } else {
                putRule(rules, infrastructureId, QuestDefinition.PrerequisiteMode.ALL,
                        fuelQuestId == null ? partsId : fuelQuestId);
            }
            putRule(rules, operationId, QuestDefinition.PrerequisiteMode.ALL, infrastructureId);
            if (tier.ordinal() >= Tier.EV.ordinal()) {
                if (tier == Tier.UMV) {
                    putRule(rules, "side." + id + "-extraction", QuestDefinition.PrerequisiteMode.ALL,
                            infrastructureId, "side.uiv-extraction");
                } else {
                    putRule(rules, "side." + id + "-extraction", QuestDefinition.PrerequisiteMode.ALL, infrastructureId);
                }
                putRule(rules, "side." + id + "-supply", QuestDefinition.PrerequisiteMode.ALL,
                        "side." + id + "-extraction");
            }
            previousOperation = operationId;
        }

        for (GeologicalDeposit deposit : GeologicalDeposit.values()) {
            putRule(rules, deposit.questId(), QuestDefinition.PrerequisiteMode.ALL,
                    "main." + deposit.tier().name().toLowerCase(Locale.ROOT) + "-infrastructure");
        }
        putRule(rules, "side.steam-demand", QuestDefinition.PrerequisiteMode.ALL,
                "main.steam-workshop", "main.first-generator");
        putRule(rules, "side.lv-production-lines", QuestDefinition.PrerequisiteMode.ALL, "main.lv-infrastructure");
        putRule(rules, "side.mv-aluminium-throughput", QuestDefinition.PrerequisiteMode.ALL, "main.mv-infrastructure");
        putRule(rules, "side.hv-byproducts", QuestDefinition.PrerequisiteMode.ALL,
                "main.hv-infrastructure", "side.hydrometallurgy");
        putRule(rules, "side.ev-titanium-throughput", QuestDefinition.PrerequisiteMode.ALL, "main.ev-infrastructure");
        putRule(rules, "side.iv-shared-metallurgy", QuestDefinition.PrerequisiteMode.ALL, "main.iv-infrastructure");
        putRule(rules, "side.power-storage", QuestDefinition.PrerequisiteMode.ALL, "main.first-generator");
        putRule(rules, "side.pin-item", QuestDefinition.PrerequisiteMode.ALL, "main.first-tools");
        putRule(rules, "side.bulk-steel", QuestDefinition.PrerequisiteMode.ALL, "main.steel");
        putRule(rules, "side.first-multiblock", QuestDefinition.PrerequisiteMode.ALL, "main.mv-components");
        putRule(rules, "side.pattern-matrix", QuestDefinition.PrerequisiteMode.ALL, "main.mv-infrastructure");
        putRule(rules, "side.configure-pattern", QuestDefinition.PrerequisiteMode.ALL, "side.pattern-matrix");
        putRule(rules, "side.automated-production", QuestDefinition.PrerequisiteMode.ALL,
                "side.configure-pattern");
        putRule(rules, "side.chemical-rubber", QuestDefinition.PrerequisiteMode.ALL, "side.polymer-chemistry");
        putRule(rules, "side.chemical-feedstocks", QuestDefinition.PrerequisiteMode.ALL,
                "main.lv-infrastructure", "main.mv-infrastructure");
        putRule(rules, "side.sulfuric-acid", QuestDefinition.PrerequisiteMode.ALL,
                "side.chemical-feedstocks", "main.mv-infrastructure");
        putRule(rules, "side.polymer-chemistry", QuestDefinition.PrerequisiteMode.ALL,
                "side.chemical-feedstocks", "main.mv-infrastructure");
        putRule(rules, "side.hydrometallurgy", QuestDefinition.PrerequisiteMode.ALL,
                "side.sulfuric-acid", "main.mv-infrastructure");
        putRule(rules, "side.semiconductor-fabrication", QuestDefinition.PrerequisiteMode.ALL,
                "side.polymer-chemistry", "side.sulfuric-acid", "main.mv-infrastructure");
        putRule(rules, "side.chromium-chain", QuestDefinition.PrerequisiteMode.ALL, "main.lv-infrastructure");
        putRule(rules, "side.platinum-preparation", QuestDefinition.PrerequisiteMode.ALL,
                "main.iv-infrastructure");
        putRule(rules, "side.precious-concentrate", QuestDefinition.PrerequisiteMode.ALL,
                "side.platinum-preparation");
        putRule(rules, "side.platinum-metals", QuestDefinition.PrerequisiteMode.ALL,
                "side.precious-concentrate");
        putRule(rules, "side.advanced-intermetallics", QuestDefinition.PrerequisiteMode.ALL,
                "side.platinum-metals", "main.luv-factory");
        putRule(rules, "side.platinum-industry", QuestDefinition.PrerequisiteMode.ALL,
                "side.advanced-intermetallics");
        putRule(rules, "side.fluorine-supply", QuestDefinition.PrerequisiteMode.ALL,
                "side.chemical-feedstocks", "main.mv-infrastructure");
        putRule(rules, "side.naquadah-ore", QuestDefinition.PrerequisiteMode.ALL,
                "main.luv-infrastructure");
        putRule(rules, "side.naquadah-concentrate", QuestDefinition.PrerequisiteMode.ALL,
                "side.naquadah-ore");
        putRule(rules, "side.naquadah-recovery", QuestDefinition.PrerequisiteMode.ALL,
                "side.naquadah-concentrate", "side.fluorine-supply");
        putRule(rules, "side.enriched-naquadah", QuestDefinition.PrerequisiteMode.ALL,
                "side.naquadah-recovery", "side.platinum-industry");
        putRule(rules, "side.naquadria", QuestDefinition.PrerequisiteMode.ALL,
                "side.enriched-naquadah", "main.uv-infrastructure");
        putRule(rules, "side.naquadah-fuel", QuestDefinition.PrerequisiteMode.ALL,
                "main.zpm-components", "side.platinum-industry", "side.enriched-naquadah");
        putRule(rules, "side.nanochip-complex", QuestDefinition.PrerequisiteMode.ALL, "main.uev-infrastructure");
        putRule(rules, "side.nano-forge", QuestDefinition.PrerequisiteMode.ALL, "main.uhv-factory");
        putRule(rules, "side.stargate-survey", QuestDefinition.PrerequisiteMode.ALL,
                "main.max-factory", "side.max-extraction");
        putRule(rules, "side.stargate-thermal", QuestDefinition.PrerequisiteMode.ALL, "side.stargate-survey");
        putRule(rules, "side.stargate-quantum", QuestDefinition.PrerequisiteMode.ALL, "side.stargate-thermal");
        putRule(rules, "side.stargate-power", QuestDefinition.PrerequisiteMode.ALL, "side.stargate-quantum");
        putRule(rules, "side.stargate-parts", QuestDefinition.PrerequisiteMode.ALL, "side.stargate-power");
        putRule(rules, "side.stargate-compression", QuestDefinition.PrerequisiteMode.ALL, "side.stargate-power");
        putRule(rules, "side.stargate-assembly", QuestDefinition.PrerequisiteMode.ALL, "side.stargate-parts");
        putRule(rules, "side.stargate-activation", QuestDefinition.PrerequisiteMode.ALL, "side.stargate-assembly");
        return Map.copyOf(rules);
    }

    private static void putRule(Map<String, QuestRule> rules, String id,
                                QuestDefinition.PrerequisiteMode mode, String... prerequisites) {
        QuestRule previous = rules.put(id, new QuestRule(mode, List.of(prerequisites)));
        if (previous != null) throw new IllegalStateException("Duplicate progression rule for quest " + id);
    }

    /**
     * Applies tier-operation unlock keys once machine definitions are initialized.
     * ULV remains available without a power progression quest.
     */
    public static void configureMachineUnlocks() {
        for (Tier tier : Tier.values()) {
            if (tier != Tier.ULV) {
                getInstance().stationFor(tier).setOperationUnlockKey(tierKey(tier, "factory"));
            }
        }
    }

    private static void registerItem(String name) {
        if (Items.find(name) == null) throw new IllegalStateException("Missing canonical progression item: " + name);
    }

    /**
     * Technological tier order and tier-specific construction requirements.
     * Tier codes follow the established GregTech voltage convention.
     */
    @Getter
    @RequiredArgsConstructor
    public enum Tier {
        ULV(Energy.VF.ULV, "Wrought Iron", "Wrought Iron Casing", "Primitive", 1),
        LV(Energy.VF.LV, "Steel", "Steel Casing", "Basic", 2),
        MV(Energy.VF.MV, "Aluminium", "Aluminium Casing", "Good", 4),
        HV(Energy.VF.HV, "Stainless Steel", "Stainless Steel Casing", "Advanced", 8),
        EV(Energy.VF.EV, "Titanium", "Titanium Casing", "Elite", 16),
        IV(Energy.VF.IV, "Tungstensteel", "Tungstensteel Casing", "Master", 24),
        LUV(Energy.VF.LuV, "Rhodium-Plated Palladium", "Rhodium-Plated Palladium Casing", "Ultimate", 32),
        ZPM(Energy.VF.ZPM, "Iridium", "Iridium Casing", "Superconductor", 40),
        UV(Energy.VF.UV, "Osmium", "Osmium Casing", "Infinite", 48),
        UHV(Energy.VF.UHV, "Neutronium", "Neutronium Casing", "Bio", 56),
        UEV(Energy.VF.UEV, "Infinity", "Infinity Casing", "Exotic", 64),
        UIV(Energy.VF.UIV, "Transcendent Metal", "Transcendent Metal Casing", "Cosmic", 72),
        UMV(Energy.VF.UMV, "SpaceTime", "SpaceTime Casing", "Transcendent", 80),
        UXV(Energy.VF.UXV, "Magnetohydrodynamically Constrained Star Matter", "Magnetohydrodynamically Constrained Star Matter Casing", "UXV", 88),
        OpV(Energy.VF.OpV, "Transcendent Metal", "Reinforced Transcendent Metal Casing", "OpV", 96),
        MAX(Energy.VF.MAX, "Eternity Alloy", "Eternity Alloy Casing", "Maximum", 112);

        private final Energy.VF voltage;
        private final String casingMaterial;
        private final String casingItemName;
        private final String circuitFamily;
        private final int maximumParallel;

        public String casingName() { return casingItemName; }
        public String circuitName() { return circuitFamily + " Circuit"; }

        public static final int IRON_INGOTS_PER_FOUNDRY_STOCK = 5_000;
        public static final int COPPER_INGOTS_PER_FOUNDRY_STOCK = 1_250;

        public int bulkFoundryStockPerBatch() {
            return switch (this) {
                case UEV -> 2;
                case UIV -> 5;
                case UMV -> 20;
                case UXV -> 25;
                case OpV -> 30;
                case MAX -> 40;
                default -> 0;
            };
        }

        public int bulkIronPerBatch() { return bulkFoundryStockPerBatch() * IRON_INGOTS_PER_FOUNDRY_STOCK; }
        public int bulkCopperPerBatch() { return bulkFoundryStockPerBatch() * COPPER_INGOTS_PER_FOUNDRY_STOCK; }
    }

    public record QuestRule(QuestDefinition.PrerequisiteMode mode, List<String> prerequisites) {
        public QuestRule {
            prerequisites = List.copyOf(prerequisites);
        }

        public boolean prerequisitesMet(Set<String> completedQuestIds) {
            if (completedQuestIds == null) return false;
            if (prerequisites.isEmpty()) return true;
            return mode == QuestDefinition.PrerequisiteMode.ALL
                    ? completedQuestIds.containsAll(prerequisites)
                    : prerequisites.stream().anyMatch(completedQuestIds::contains);
        }
    }
}
