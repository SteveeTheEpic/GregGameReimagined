package de.stevee.API.Quest;

import de.stevee.API.Craft.Recipe;
import de.stevee.API.Registry.ContentBootstrap;
import de.stevee.API.Items.Item;
import de.stevee.API.Items.Items;
import de.stevee.API.Machine.Machine;
import de.stevee.API.Machine.Machines;
import de.stevee.API.Progression.Progression;
import de.stevee.API.Progression.Progression.Tier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class QuestCampaign {
    private final List<QuestDefinition> quests = new ArrayList<>();

    private QuestCampaign() { }

    public static List<QuestDefinition> create() {
        QuestCampaign campaign = new QuestCampaign();
        campaign.addIntroduction();
        campaign.addTierCampaign();
        campaign.addSupportingLines();
        return List.copyOf(campaign.quests);
    }

    private void addIntroduction() {
        add("main.starter-wood", "A Place to Begin", "Gather wood with the starter Omni Tool.",
                "first-steps", "First Steps", true, true,
                QuestDefinition.GoalMode.ALL, goals(item("Wood", 5, "Gather Wood x5")),
                "tools.starter");
        add("main.first-tools", "First Tools", "Turn planks into the first tool upgrade.",
                "first-steps", "First Steps", true, true, QuestDefinition.GoalMode.ALL,
                goals(recipe("Omnitool Wooden", "Recipe the Wooden Omni Tool")),
                "tools.wooden");
        add("main.essentials", "Gather the Essentials", "Collect stone and fuel-bearing materials for a first workshop.",
                "first-steps", "First Steps", true, true, QuestDefinition.GoalMode.ALL,
                goals(item(Items.COBBLESTONE, 8, "Gather Cobblestone x8")),
                "materials.starter");
        add("main.workshop", "A Better Workshop", "Build a Furnace so basic materials can be smelted.",
                "first-steps", "First Steps", true, true, QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.FURNACE, "Construct a Furnace")),
                "recipes.primitive-processing");
        add("main.fuel", "Steam for Power", "Build a boiler, feed it coal and water, and produce the first steam.",
                "first-steps", "First Steps", true, true, QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.BOILER, "Construct a Boiler"),
                        recipe("Boiler Steam Generation", "Generate steam from coal and water")),
                "power.fuels");
        add("main.metals", "First Metals", "Recover Iron and Copper ingots from their ores.",
                "primitive-industry", "Primitive Industry", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(item("Iron Ingot", 2, "Produce Iron Ingots x2"),
                        item("Copper Ingot", 2, "Produce Copper Ingots x2")),
                "materials.metals");
        add("main.steel", "Steel in the Fire", "Combine iron and coke into the alloy that anchors the first factory.",
                "primitive-industry", "Primitive Industry", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Steel Alloy Smelting", "Complete the Steel alloy smelting recipe")),
                Progression.tierKey(Tier.ULV, "parts"));
        add("main.ulv-parts", "Primitive Components", "Prepare the first casing and circuit for industrial machines.",
                "primitive-industry", "Primitive Industry", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("ULV Casing", "Recipe a ULV Casing"),
                        recipe("Primitive Circuit", "Recipe a Primitive Circuit")),
                Progression.tierKey(Tier.ULV, "machines"));
        add("main.first-generator", "The First Generator", "Build a steam turbine and supply it from the boiler.",
                "power-generation", "Power Generation", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.GENERATORS.get(Progression.Tier.ULV), "Construct a ULV Generator"),
                        generator(Machines.GENERATORS.get(Progression.Tier.ULV),
                                "Transfer boiler steam to the ULV Steam Turbine and produce energy")),
                Progression.tierKey(Tier.ULV, "power"),
                Progression.tierKey(Tier.LV, "parts"),
                Progression.tierKey(Tier.LV, "machines"), "energy.grid");
        add("main.powered-machine", "Your First Powered Machine",
                "Complete a recipe that actually consumes energy from the generator.",
                "power-generation", "Power Generation", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Stone", "Smelt Cobblestone into Stone using generator power")),
                "power.operation");
        add("main.stone", "Stone Takes Shape", "Use the powered Furnace to turn cobblestone into stone.",
                "first-steps", "First Steps", true, true, QuestDefinition.GoalMode.ALL,
                goals(recipe("Stone", "Complete the Stone recipe")),
                "materials.primitive");
        add("main.ulv-industry", "Industrial Foundations",
                "Construct a Macerator and successfully process a recipe with it.",
                "primitive-industry", "Primitive Industry", true, true,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.MACERATOR, "Construct a Macerator"),
                        operated(Machines.MACERATOR, "Successfully operate the Macerator")),
                Progression.tierKey(Tier.LV, "parts"));
    }

    private void addTierCampaign() {
        List<Progression.Tier> tiers = Progression.getInstance().getTiers();
        String previousOperation = "main.ulv-industry";
        for (int index = 1; index < tiers.size(); index++) {
            Progression.Tier tier = tiers.get(index);
            String tierId = tier.name().toLowerCase(Locale.ROOT);
            String chapterId = "tier-" + tierId;
            String chapterName = tier.name() + " — " + tier.getCircuitFamily();
            String partsId = "main." + tierId + "-components";
            String infrastructureId = "main." + tierId + "-infrastructure";
            String operationId = "main." + tierId + "-factory";

            add(partsId, tier.getCasingMaterial() + " and " + tier.getCircuitFamily(),
                    "Produce this tier's casing and circuit before assembling its infrastructure.",
                    chapterId, chapterName, true, true, QuestDefinition.GoalMode.ALL,
                    goals(recipe(tier.name() + " Casing", "Recipe " + tier.getCasingMaterial() + " Casing"),
                            recipe(tier.circuitName(), "Recipe " + tier.circuitName())),
                    Progression.tierKey(tier, "machines"), Progression.tierKey(tier, "power"));

            String fuelQuestId = addFuelQuest(tier, partsId, chapterId, chapterName);
            Machine station = Progression.getInstance().stationFor(tier);
            Machine generator = Machines.GENERATORS.get(tier);
            Machine storage = Machines.ENERGY_STORAGE.get(tier);
            List<QuestGoal> infrastructureGoals = new ArrayList<>(goals(
                    machine(station, "Construct " + station.getName()),
                    machine(storage, "Construct " + storage.getName())));
            if (tier != Progression.Tier.ZPM) {
                infrastructureGoals.add(machine(generator, "Construct " + generator.getName()));
                infrastructureGoals.add(generator(generator,
                        "Fuel the generator and verify that it produces energy"));
            }
            if (station.isMultiblock()) {
                infrastructureGoals.add(formed(station,
                        "Form " + station.getName() + " with all required parts and abilities"));
            }
            add(infrastructureId, tier.getCircuitFamily() + " Infrastructure",
                    tier == Progression.Tier.ZPM
                            ? "Build the ZPM workstation and energy buffer after commissioning either advanced power branch."
                            : "Build the tier's workstation, generator, and energy buffer. The buffer enables its voltage.",
                    chapterId, chapterName, true, true,
                    QuestDefinition.GoalMode.ALL, infrastructureGoals,
                    Progression.tierKey(tier, "factory"));

            if (index + 1 < tiers.size()) {
                Progression.Tier next = tiers.get(index + 1);
                add(operationId, tier.getCircuitFamily() + " Factory Online",
                        "Complete a real recipe on " + station.getName() + " using the tier's available power.",
                        chapterId, chapterName, true, true, QuestDefinition.GoalMode.ALL,
                        goals(operated(station, "Successfully operate " + station.getName())),
                        Progression.tierKey(next, "parts"));
            } else {
                add(operationId, "Beyond the Last Voltage",
                        "Complete the Maximum Alloy smelting chain to prove the endgame factory is operational.",
                        "endgame", "Endgame", true, true, QuestDefinition.GoalMode.ALL,
                        goals(recipe("Maximum Alloy Alloy Smelting", "Produce a Maximum Alloy Ingot")),
                        "progression.endgame");
            }
            previousOperation = operationId;
        }
    }

    private String addFuelQuest(Progression.Tier tier, String partsId,
                                String chapterId, String chapterName) {
        List<QuestGoal> fuelGoals;
        String questId;
        String title;
        String description;
        if (tier == Progression.Tier.LV) {
            questId = "main.lv-fuel";
            title = "Coal Tar to Benzene";
            description = "Recover coal tar in a coke oven and fractionate benzene for the LV gas turbine.";
            fuelGoals = goals(machine(Machines.COKE_OVEN, "Construct a Coke Oven"),
                    machine(Machines.DISTILLATION_COLUMN, "Construct a Distillation Column"),
                    recipe("Coal Carbonization and Tar Recovery", "Recover coal tar from coal"),
                    recipe("Coal Tar Fractionation", "Fractionate coal tar into benzene"));
        } else if (tier == Progression.Tier.MV) {
            questId = "main.mv-fuel";
            title = "Nitrobenzene Fuel";
            description = "Produce hydrogen, nitrogen, ammonia, nitric acid, and nitrobenzene for the MV turbine.";
            fuelGoals = goals(machine(Machines.ELECTROLYZER, "Construct an Electrolyzer"),
                    machine(Machines.CHEMICAL_REACTOR, "Construct a Chemical Reactor"),
                    machine(Machines.DISTILLATION_COLUMN, "Construct a Distillation Column"),
                    recipe("Brine Electrolysis", "Produce hydrogen by brine electrolysis"),
                    recipe("Atmospheric Fractionation", "Separate nitrogen and oxygen from air"),
                    recipe("Ammonia Synthesis", "Synthesize ammonia from nitrogen and hydrogen"),
                    recipe("Nitric Acid Synthesis", "Synthesize nitric acid from ammonia"),
                    recipe("Benzene Nitration", "Produce nitrobenzene from benzene and nitric acid"));
        } else if (tier == Progression.Tier.HV) {
            return null;
        } else if (tier == Progression.Tier.ZPM) {
            questId = "main.zpm-fuel";
            title = "Hydrogen Plasma";
            description = "Establish plasma generation as one of two available ZPM power branches.";
            fuelGoals = goals(machine(Machines.FUSION_REACTOR, "Construct a Fusion Reactor"),
                    recipe("Hydrogen Plasma Production", "Produce hydrogen plasma from hydrogen"),
                    machine(Machines.GENERATORS.get(tier), "Construct the ZPM Plasma Generator"),
                    generator(Machines.GENERATORS.get(tier),
                            "Fuel the ZPM Plasma Generator and verify that it produces energy"));
        } else {
            return null;
        }
        add(questId, title, description, chapterId, chapterName, true,
                tier != Progression.Tier.ZPM, QuestDefinition.GoalMode.ALL,
                fuelGoals, "fuel." + tier.name().toLowerCase(Locale.ROOT));
        return questId;
    }

    private void addSupportingLines() {
        add("side.power-storage", "Store the Current", "Construct a ULV Energy Buffer to increase stored capacity.",
                "power-generation", "Power Generation", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.ENERGY_STORAGE.get(Progression.Tier.ULV),
                        "Construct a ULV Energy Buffer")),
                "power.storage");
        add("side.pin-item", "Keep a Material Close", "Pin any inventory item for quick reference.",
                "logistics", "Logistics", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(new QuestGoal(QuestGoal.Type.ITEM_PINNED, "", 1, "Pin an inventory item")),
                "logistics.pins");
        add("side.bulk-steel", "Scale the Foundry", "Produce four Steel Ingots for casings and machine parts.",
                "materials", "Materials and Processing", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(item("Steel Ingot", 4, "Produce Steel Ingots x4")),
                "materials.bulk-processing");
        add("side.first-multiblock", "A Frame That Holds", "Form the Industrial Assembler using its valid structure.",
                "multiblocks", "Multiblocks", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(formed(Machines.INDUSTRIAL_ASSEMBLER,
                        "Form the Industrial Assembler with its required parts and abilities")),
                "multiblock.industrial-assembly");

        String matrixQuest = "side.pattern-matrix";
        add(matrixQuest, "The Titanium Pattern Matrix",
                "Recipe the actual matrix from Titanium Plates and an Advanced Electronic Component.",
                "automation", "Automation", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(item("Titanium Pattern Matrix", 1, "Recipe the Titanium Pattern Matrix")),
                "automation.patterns");
        add("side.configure-pattern", "A Repeatable Plan", "Configure a reusable pattern from a registered recipe.",
                "automation", "Automation", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(new QuestGoal(QuestGoal.Type.PATTERN_CONFIGURED, "", 1,
                        "Configure a crafting pattern")),
                "automation.production");
        add("side.automated-production", "Let the Factory Repeat", "Complete one Auto Crafting production request.",
                "automation", "Automation", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(new QuestGoal(QuestGoal.Type.AUTOCRAFT_REQUEST_COMPLETED, "", 1,
                        "Complete an Auto Crafting request")),
                "automation.chains");

        Machine chemicalReactor = Machines.CHEMICAL_REACTOR;
        add("side.chemical-rubber", "Rubber and Insulation",
                "Wash natural latex, vulcanize a rubber sheet, and make insulated copper cable.",
                "chemistry", "Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(chemicalReactor, "Construct a Chemical Reactor"),
                        recipe("Natural Latex Washing", "Wash harvested latex into rubber solution"),
                        recipe("Latex Coagulation and Vulcanization", "Coagulate and vulcanize the rubber sheet"),
                        recipe("Copper Cable Insulation", "Insulate copper wire for electrical service")),
                "chemistry.polymers");
        add("side.chemical-feedstocks", "Air, Brine, and Petroleum",
                "Separate atmospheric gases, electrolyze brine, and fractionate crude oil into industrial feedstocks.",
                "chemistry", "Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.DISTILLATION_COLUMN, "Construct a Distillation Column"),
                        machine(Machines.ELECTROLYZER, "Construct an Electrolyzer"),
                        recipe("Atmospheric Fractionation", "Separate atmospheric nitrogen and oxygen"),
                        recipe("Brine Electrolysis", "Produce hydrogen, chlorine, and caustic solution"),
                        recipe("Crude Oil Fractionation", "Refine crude oil into naphtha")),
                "chemistry.feedstocks");
        add("side.sulfuric-acid", "The Contact Process",
                "Build a chemical reactor and synthesize sulfuric acid through the industrial contact process.",
                "chemistry", "Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(largeMachine(Machines.CHEMICAL_REACTOR),
                                "Construct and form a Large Chemical Reactor"),
                        recipe("Sulfur Roasting", "Roast sulfur to sulfur dioxide"),
                        recipe("Contact Process Oxidation", "Oxidize sulfur dioxide to sulfur trioxide"),
                        recipe("Sulfur Trioxide Absorption", "Absorb sulfur trioxide to produce sulfuric acid")),
                "chemistry.acids");
        add("side.polymer-chemistry", "Petrochemicals and Polymers",
                "Recover coal-tar aromatics, crack naphtha, and polymerize industrial rubber feedstocks.",
                "chemistry", "Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.COKE_OVEN, "Construct a Coke Oven"),
                        machine(largeMachine(Machines.CHEMICAL_REACTOR),
                                "Construct and form a Large Chemical Reactor"),
                        recipe("Coal Carbonization and Tar Recovery", "Recover coke and coal tar"),
                        recipe("Coal Tar Fractionation", "Separate benzene from coal tar"),
                        recipe("Boiler Steam Generation", "Generate boiler steam for petrochemical cracking"),
                        recipe("Naphtha Steam Cracking", "Crack naphtha into olefin feedstocks"),
                        recipe("Styrene Monomer Synthesis", "Synthesize styrene from benzene and ethylene"),
                        recipe("Synthetic Rubber Emulsion Polymerization",
                                "Polymerize butadiene and styrene into synthetic rubber")),
                "chemistry.polymers");
        add("side.hydrometallurgy", "Leaching and Electrorefining",
                "Use washing, acid leaching, and electrochemical reduction to recover copper and aluminium.",
                "metallurgy", "Metallurgy", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.ORE_WASHER, "Construct an Ore Washer"),
                        machine(largeMachine(Machines.CHEMICAL_REACTOR),
                                "Construct and form a Large Chemical Reactor"),
                        recipe("Copper Ore Washing", "Concentrate copper ore by washing"),
                        recipe("Copper Concentrate Leaching", "Leach copper concentrate with hydrochloric acid"),
                        recipe("Copper Chloride Electrowinning", "Recover copper by electrowinning"),
                        recipe("Bayer Digestion", "Digest aluminium ore in caustic solution"),
                        recipe("Alumina Precipitation", "Precipitate alumina from sodium aluminate"),
                        recipe("Hall-Heroult Aluminium Reduction",
                                "Reduce alumina by the Hall-Heroult electrolysis process")),
                "metallurgy.hydrometallurgy");
        add("side.semiconductor-fabrication", "From Silicon to Integrated Circuits",
                "Purify silicon, prepare doped wafers, apply photolithography, and assemble integrated circuits.",
                "electronics", "Electronics", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.INDUSTRIAL_ASSEMBLER,
                                "Construct and form the Industrial Assembler"),
                        recipe("Silica Carbothermic Reduction", "Reduce silica to metallurgical silicon"),
                        recipe("Trichlorosilane Formation", "Form volatile trichlorosilane"),
                        recipe("Trichlorosilane Fractional Distillation",
                                "Purify trichlorosilane by fractional distillation"),
                        recipe("Polycrystalline Silicon Deposition", "Deposit high-purity silicon"),
                        recipe("Silicon Wafer Slicing", "Slice purified silicon into wafers"),
                        recipe("Phosphine Dopant Synthesis", "Prepare phosphine dopant gas"),
                        recipe("Silicon Wafer Doping", "Dope silicon wafers with phosphine"),
                        recipe("Photoresist Formulation", "Formulate semiconductor photoresist"),
                        recipe("Photolithography and Etching",
                                "Pattern and etch a resist-coated silicon wafer"),
                        recipe("Integrated Circuit Assembly", "Assemble an integrated circuit")),
                "electronics.semiconductors");
        add("side.chromium-chain", "Recover the Chromium",
                "Complete the registered crushing, concentration, and reduction route.",
                "chemistry", "Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Chromium Ore Crushing", "Crush Chromium Ore"),
                        recipe("Chromium Concentration", "Concentrate the crushed ore"),
                        recipe("Chromium Reduction", "Reduce Chromium Concentrate")),
                "chemistry.ore-recovery");
        Machine largeMacerator = largeMachine(Machines.MACERATOR);
        Machine largeChemicalReactor = largeMachine(Machines.CHEMICAL_REACTOR);
        Machine largeCentrifuge = largeMachine(Machines.CENTRIFUGE);
        add("side.platinum-preparation", "Prepare the Precious Ore",
                "Build and operate a large Macerator to prepare platinum-bearing ore at IV.",
                "platinum-group", "Platinum-group Metals", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(largeMacerator, "Construct the Large Macerator"),
                        recipe("Platinum Ore Crushing", "Crush platinum-bearing ore")),
                "chemistry.platinum");
        add("side.precious-concentrate", "The Precious Concentrate",
                "Leach prepared ore with sulfuric acid in a large Chemical Reactor to recover a platinum-group concentrate.",
                "platinum-group", "Platinum-group Metals", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(largeChemicalReactor, "Construct a Large Chemical Reactor"),
                        recipe("Platinum-group Leaching", "Produce platinum-group concentrate")),
                "chemistry.platinum.separation");
        add("side.platinum-metals", "Six Valuable Metals",
                "Separate the concentrate and recover all six platinum-group metals.",
                "platinum-group", "Platinum-group Metals", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(largeCentrifuge, "Construct a Large Centrifuge"),
                        recipe("Platinum-group Separation", "Separate the platinum-group concentrate"),
                        item(Items.PLATINUM_DUST, 1, "Recover Platinum Dust"),
                        item(Items.PALLADIUM_DUST, 1, "Recover Palladium Dust"),
                        item(Items.RHODIUM_DUST, 1, "Recover Rhodium Dust"),
                        item(Items.RUTHENIUM_DUST, 1, "Recover Ruthenium Dust"),
                        item(Items.OSMIUM_DUST, 1, "Recover Osmium Dust"),
                        item(Items.IRIDIUM_DUST, 1, "Recover Iridium Dust")),
                "chemistry.platinum.intermetallics");
        add("side.advanced-intermetallics", "Advanced Intermetallics",
                "Use recovered metals to produce Osmiridium and Ruridit.",
                "platinum-group", "Platinum-group Metals", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Osmiridium Alloy Smelting", "Smelt Osmiridium"),
                        recipe("Ruridit Alloy Smelting", "Smelt Ruridit")),
                "chemistry.platinum.catalysts");
        add("side.platinum-industry", "Platinum in Industry",
                "Mount Platinum, Palladium, and Rhodium on a Ruridit support to make an industrial catalyst.",
                "platinum-group", "Platinum-group Metals", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Platinum Dust Smelting", "Refine Platinum Dust into an ingot"),
                        recipe("Platinum-group Catalyst Production", "Produce a platinum-group catalyst")),
                "chemistry.platinum.industry");
        add("side.fluorine-supply", "Establish the Fluorine Supply",
                "Process Fluorite in an Electrolyzer to supply fluorine for advanced refining.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(Machines.ELECTROLYZER, "Construct an Electrolyzer"),
                        recipe("Fluorite Fluorination", "Produce fluorine from Fluorite")),
                "chemistry.fluorine");
        add("side.naquadah-ore", "A Rare Industrial Material",
                "Reach LuV industry and obtain Naquadah-bearing ore.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(item(Items.NAQUADAH_ORE, 1, "Obtain Naquadah-bearing Ore")),
                "chemistry.naquadah.raw");
        add("side.naquadah-concentrate", "Concentrate the Naquadah",
                "Prepare Naquadah-bearing ore in the large Macerator.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Naquadah Ore Concentration", "Produce Naquadah Concentrate")),
                "chemistry.naquadah.concentrate");
        add("side.naquadah-recovery", "Fluorine-based Recovery",
                "Use fluorine in a large Chemical Reactor to recover Naquadah from its concentrate.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Naquadah Fluorination", "Recover Naquadah Dust")),
                "chemistry.naquadah.recovery");
        add("side.enriched-naquadah", "Enriched Naquadah",
                "Enrich recovered Naquadah with fluorine, hydrogen, and a platinum-group catalyst.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Naquadah Enrichment", "Produce Enriched Naquadah Dust")),
                "chemistry.naquadah.enriched");
        add("side.naquadria", "Beyond Conventional Materials",
                "Use high-tier chemical processing and fluorine to produce Naquadria.",
                "naquadah", "Naquadah and Advanced Chemistry", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(recipe("Naquadria Synthesis", "Produce Naquadria Dust")),
                "chemistry.naquadah.advanced");
        Machine naquadahReactor = Machines.LARGE_GENERATORS.stream()
                .filter(machine -> machine.getFamily().equals(Machines.NAQUADAH_FUEL_REACTOR.getFamily()))
                .findFirst().orElseThrow();
        add("side.naquadah-fuel", "Naquadah Fuel Reactor",
                "Build the alternative ZPM power branch from enriched Naquadah, fluorine chemistry, and a platinum-group catalyst; it does not require a plasma generator.",
                "endgame-power", "Endgame Power", false, false,
                QuestDefinition.GoalMode.ALL,
                goals(machine(largeMachine(Machines.CHEMICAL_REACTOR),
                        "Construct and form a Large Chemical Reactor with a LuV energy hatch"),
                        recipe("Naquadah Fuel Synthesis",
                                "Produce Naquadah fuel from enriched Naquadah, nitric acid, and a PGM catalyst"),
                        machine(naquadahReactor, "Construct the Large Naquadah Fuel Reactor"),
                        formed(naquadahReactor, "Form the large reactor with two dynamo outputs"),
                        generator(naquadahReactor,
                                "Transfer Naquadah fuel and produce power")),
                "fuel.naquadah");
    }

    private void add(String id, String name, String description, String chapterId, String chapterName,
                     boolean main, boolean mandatory, QuestDefinition.GoalMode goalMode,
                     List<QuestGoal> goals, String... rewards) {
        Progression.QuestRule rule = Progression.questRule(id);
        quests.add(new QuestDefinition(id, name, description, chapterId, chapterName, main, mandatory,
                rule.mode(), rule.prerequisites(), goalMode, goals, List.of(rewards)));
    }

    private static List<QuestGoal> goals(QuestGoal... goals) { return List.of(goals); }
    private static QuestGoal item(String id, long amount, String description) {
        return new QuestGoal(QuestGoal.Type.ITEM_PRODUCED, id, amount, description);
    }
    private static QuestGoal item(Item item, long amount, String description) {
        return new QuestGoal(QuestGoal.Type.ITEM_PRODUCED, item.id(), amount, description);
    }
    private static QuestGoal recipe(String id, String description) {
        return new QuestGoal(QuestGoal.Type.RECIPE_COMPLETED, id, 1, description);
    }
    private static QuestGoal machine(Machine machine, String description) {
        return new QuestGoal(QuestGoal.Type.MACHINE_CONSTRUCTED, machine.name, 1, description);
    }
    private static QuestGoal operated(Machine machine, String description) {
        return new QuestGoal(QuestGoal.Type.MACHINE_OPERATED, machine.name, 1, description);
    }
    private static QuestGoal generator(Machine machine, String description) {
        return new QuestGoal(QuestGoal.Type.GENERATOR_PRODUCED, machine.name, 1, description);
    }
    private static QuestGoal formed(Machine machine, String description) {
        return new QuestGoal(QuestGoal.Type.MULTIBLOCK_FORMED, machine.name, 1, description);
    }
    private static Machine largeMachine(Machine singleBlock) {
        return Machines.LARGE_PRODUCTION_MACHINES.stream()
                .filter(machine -> machine.getFamily().equals(singleBlock.getFamily()))
                .findFirst().orElseThrow(() ->
                        new IllegalStateException("No multiblock for machine family " + singleBlock.getFamily()));
    }
}
