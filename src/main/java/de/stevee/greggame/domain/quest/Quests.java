package de.stevee.greggame.domain.quest;

import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/**
 * Authoritative catalog of quest definitions. Objective progress and completion remain
 * in {@code QuestService}; these shared objects contain immutable campaign content only.
 */
public final class Quests {
    public static final Map<String, QuestDefinition> ALL = load();

    public static final QuestDefinition MAIN_STARTER_WOOD = require("main.starter-wood");
    public static final QuestDefinition MAIN_FIRST_TOOLS = require("main.first-tools");
    public static final QuestDefinition MAIN_ESSENTIALS = require("main.essentials");
    public static final QuestDefinition MAIN_WORKSHOP = require("main.workshop");
    public static final QuestDefinition MAIN_FUEL = require("main.fuel");
    public static final QuestDefinition MAIN_METALS = require("main.metals");
    public static final QuestDefinition MAIN_STEAM_WORKSHOP = require("main.steam-workshop");
    public static final QuestDefinition MAIN_STEEL = require("main.steel");
    public static final QuestDefinition MAIN_ULV_PARTS = require("main.ulv-parts");
    public static final QuestDefinition MAIN_FIRST_GENERATOR = require("main.first-generator");
    public static final QuestDefinition MAIN_POWERED_MACHINE = require("main.powered-machine");
    public static final QuestDefinition MAIN_STONE = require("main.stone");
    public static final QuestDefinition MAIN_ULV_INDUSTRY = require("main.ulv-industry");

    public static final QuestDefinition MAIN_LV_COMPONENTS = require("main.lv-components");
    public static final QuestDefinition MAIN_LV_INFRASTRUCTURE = require("main.lv-infrastructure");
    public static final QuestDefinition MAIN_LV_FACTORY = require("main.lv-factory");
    public static final QuestDefinition MAIN_LV_FUEL = require("main.lv-fuel");
    public static final QuestDefinition MAIN_MV_COMPONENTS = require("main.mv-components");
    public static final QuestDefinition MAIN_MV_INFRASTRUCTURE = require("main.mv-infrastructure");
    public static final QuestDefinition MAIN_MV_FACTORY = require("main.mv-factory");
    public static final QuestDefinition MAIN_MV_FUEL = require("main.mv-fuel");
    public static final QuestDefinition MAIN_HV_COMPONENTS = require("main.hv-components");
    public static final QuestDefinition MAIN_HV_INFRASTRUCTURE = require("main.hv-infrastructure");
    public static final QuestDefinition MAIN_HV_FACTORY = require("main.hv-factory");
    public static final QuestDefinition MAIN_EV_COMPONENTS = require("main.ev-components");
    public static final QuestDefinition MAIN_EV_INFRASTRUCTURE = require("main.ev-infrastructure");
    public static final QuestDefinition MAIN_EV_FACTORY = require("main.ev-factory");
    public static final QuestDefinition MAIN_IV_COMPONENTS = require("main.iv-components");
    public static final QuestDefinition MAIN_IV_INFRASTRUCTURE = require("main.iv-infrastructure");
    public static final QuestDefinition MAIN_IV_FACTORY = require("main.iv-factory");
    public static final QuestDefinition MAIN_LUV_COMPONENTS = require("main.luv-components");
    public static final QuestDefinition MAIN_LUV_INFRASTRUCTURE = require("main.luv-infrastructure");
    public static final QuestDefinition MAIN_LUV_FACTORY = require("main.luv-factory");
    public static final QuestDefinition MAIN_ZPM_COMPONENTS = require("main.zpm-components");
    public static final QuestDefinition MAIN_ZPM_INFRASTRUCTURE = require("main.zpm-infrastructure");
    public static final QuestDefinition MAIN_ZPM_FACTORY = require("main.zpm-factory");
    public static final QuestDefinition MAIN_ZPM_FUEL = require("main.zpm-fuel");
    public static final QuestDefinition MAIN_UV_COMPONENTS = require("main.uv-components");
    public static final QuestDefinition MAIN_UV_INFRASTRUCTURE = require("main.uv-infrastructure");
    public static final QuestDefinition MAIN_UV_FACTORY = require("main.uv-factory");
    public static final QuestDefinition MAIN_UHV_COMPONENTS = require("main.uhv-components");
    public static final QuestDefinition MAIN_UHV_INFRASTRUCTURE = require("main.uhv-infrastructure");
    public static final QuestDefinition MAIN_UHV_FACTORY = require("main.uhv-factory");
    public static final QuestDefinition MAIN_UEV_COMPONENTS = require("main.uev-components");
    public static final QuestDefinition MAIN_UEV_INFRASTRUCTURE = require("main.uev-infrastructure");
    public static final QuestDefinition MAIN_UEV_FACTORY = require("main.uev-factory");
    public static final QuestDefinition MAIN_UIV_COMPONENTS = require("main.uiv-components");
    public static final QuestDefinition MAIN_UIV_INFRASTRUCTURE = require("main.uiv-infrastructure");
    public static final QuestDefinition MAIN_UIV_FACTORY = require("main.uiv-factory");
    public static final QuestDefinition MAIN_UMV_COMPONENTS = require("main.umv-components");
    public static final QuestDefinition MAIN_UMV_INFRASTRUCTURE = require("main.umv-infrastructure");
    public static final QuestDefinition MAIN_UMV_FACTORY = require("main.umv-factory");
    public static final QuestDefinition MAIN_UXV_COMPONENTS = require("main.uxv-components");
    public static final QuestDefinition MAIN_UXV_INFRASTRUCTURE = require("main.uxv-infrastructure");
    public static final QuestDefinition MAIN_UXV_FACTORY = require("main.uxv-factory");
    public static final QuestDefinition MAIN_OPV_COMPONENTS = require("main.opv-components");
    public static final QuestDefinition MAIN_OPV_INFRASTRUCTURE = require("main.opv-infrastructure");
    public static final QuestDefinition MAIN_OPV_FACTORY = require("main.opv-factory");
    public static final QuestDefinition MAIN_MAX_COMPONENTS = require("main.max-components");
    public static final QuestDefinition MAIN_MAX_INFRASTRUCTURE = require("main.max-infrastructure");
    public static final QuestDefinition MAIN_MAX_FACTORY = require("main.max-factory");

    public static final QuestDefinition SIDE_STEAM_DEMAND = require("side.steam-demand");
    public static final QuestDefinition SIDE_LV_PRODUCTION_LINES = require("side.lv-production-lines");
    public static final QuestDefinition SIDE_MV_ALUMINIUM_THROUGHPUT = require("side.mv-aluminium-throughput");
    public static final QuestDefinition SIDE_HV_BYPRODUCTS = require("side.hv-byproducts");
    public static final QuestDefinition SIDE_EV_TITANIUM_THROUGHPUT = require("side.ev-titanium-throughput");
    public static final QuestDefinition SIDE_IV_SHARED_METALLURGY = require("side.iv-shared-metallurgy");
    public static final QuestDefinition SIDE_DEPOSIT_RIVER_GRAVEL_BAR = require("side.deposit.river-gravel-bar");
    public static final QuestDefinition SIDE_DEPOSIT_SALT_FLATS = require("side.deposit.salt-flats");
    public static final QuestDefinition SIDE_DEPOSIT_IRON_RIDGE = require("side.deposit.iron-ridge");
    public static final QuestDefinition SIDE_DEPOSIT_COPPER_BASIN = require("side.deposit.copper-basin");
    public static final QuestDefinition SIDE_DEPOSIT_TUNGSTEN_RANGE = require("side.deposit.tungsten-range");
    public static final QuestDefinition SIDE_DEPOSIT_LEAD_SILVER_BASIN = require("side.deposit.lead-silver-basin");

    public static final QuestDefinition SIDE_POWER_STORAGE = require("side.power-storage");
    public static final QuestDefinition SIDE_PIN_ITEM = require("side.pin-item");
    public static final QuestDefinition SIDE_BULK_STEEL = require("side.bulk-steel");
    public static final QuestDefinition SIDE_FIRST_MULTIBLOCK = require("side.first-multiblock");
    public static final QuestDefinition SIDE_PATTERN_MATRIX = require("side.pattern-matrix");
    public static final QuestDefinition SIDE_CONFIGURE_PATTERN = require("side.configure-pattern");
    public static final QuestDefinition SIDE_AUTOMATED_PRODUCTION = require("side.automated-production");
    public static final QuestDefinition SIDE_CHEMICAL_RUBBER = require("side.chemical-rubber");
    public static final QuestDefinition SIDE_CHEMICAL_FEEDSTOCKS = require("side.chemical-feedstocks");
    public static final QuestDefinition SIDE_SULFURIC_ACID = require("side.sulfuric-acid");
    public static final QuestDefinition SIDE_POLYMER_CHEMISTRY = require("side.polymer-chemistry");
    public static final QuestDefinition SIDE_HYDROMETALLURGY = require("side.hydrometallurgy");
    public static final QuestDefinition SIDE_SEMICONDUCTOR_FABRICATION = require("side.semiconductor-fabrication");
    public static final QuestDefinition SIDE_CHROMIUM_CHAIN = require("side.chromium-chain");
    public static final QuestDefinition SIDE_PLATINUM_PREPARATION = require("side.platinum-preparation");
    public static final QuestDefinition SIDE_PRECIOUS_CONCENTRATE = require("side.precious-concentrate");
    public static final QuestDefinition SIDE_PLATINUM_METALS = require("side.platinum-metals");
    public static final QuestDefinition SIDE_ADVANCED_INTERMETALLICS = require("side.advanced-intermetallics");
    public static final QuestDefinition SIDE_PLATINUM_INDUSTRY = require("side.platinum-industry");
    public static final QuestDefinition SIDE_FLUORINE_SUPPLY = require("side.fluorine-supply");
    public static final QuestDefinition SIDE_NAQUADAH_ORE = require("side.naquadah-ore");
    public static final QuestDefinition SIDE_NAQUADAH_CONCENTRATE = require("side.naquadah-concentrate");
    public static final QuestDefinition SIDE_NAQUADAH_RECOVERY = require("side.naquadah-recovery");
    public static final QuestDefinition SIDE_ENRICHED_NAQUADAH = require("side.enriched-naquadah");
    public static final QuestDefinition SIDE_NAQUADRIA = require("side.naquadria");
    public static final QuestDefinition SIDE_NAQUADAH_FUEL = require("side.naquadah-fuel");
    public static final QuestDefinition SIDE_STARGATE_SURVEY = require("side.stargate-survey");
    public static final QuestDefinition SIDE_STARGATE_THERMAL = require("side.stargate-thermal");
    public static final QuestDefinition SIDE_STARGATE_QUANTUM = require("side.stargate-quantum");
    public static final QuestDefinition SIDE_STARGATE_POWER = require("side.stargate-power");
    public static final QuestDefinition SIDE_STARGATE_PARTS = require("side.stargate-parts");
    public static final QuestDefinition SIDE_STARGATE_COMPRESSION = require("side.stargate-compression");
    public static final QuestDefinition SIDE_STARGATE_ASSEMBLY = require("side.stargate-assembly");
    public static final QuestDefinition SIDE_STARGATE_ACTIVATION = require("side.stargate-activation");

    private Quests() { }

    public static QuestDefinition require(String id) {
        QuestDefinition quest = ALL.get(id);
        if (quest == null) throw new IllegalArgumentException("Unknown quest definition: " + id);
        return quest;
    }

    public static List<String> validate() {
        List<String> errors = new ArrayList<>();
        errors.addAll(Progression.validateQuestRules(ALL.keySet()));
        Map<QuestDefinition, String> named = new java.util.IdentityHashMap<>();
        for (QuestDefinition quest : ALL.values()) {
            Progression.QuestRule rule = Progression.questRule(quest.id());
            if (quest.prerequisiteMode() != rule.mode()
                    || !quest.prerequisites().equals(rule.prerequisites())) {
                errors.add("Quest prerequisites disagree with progression rule: " + quest.id());
            }
        }
        for (var field : Quests.class.getDeclaredFields()) {
            if (!Modifier.isPublic(field.getModifiers()) || !Modifier.isStatic(field.getModifiers())
                    || !Modifier.isFinal(field.getModifiers())
                    || field.getType() != QuestDefinition.class) continue;
            try {
                QuestDefinition quest = (QuestDefinition) field.get(null);
                if (quest == null || ALL.get(quest.id()) != quest) {
                    errors.add("Named quest field is not the registered catalog instance: " + field.getName());
                } else if (named.put(quest, field.getName()) != null) {
                    errors.add("Quest definition has multiple named fields: " + quest.id());
                }
            } catch (IllegalAccessException exception) {
                throw new IllegalStateException("Cannot inspect quest catalog field " + field, exception);
            }
        }
        ALL.values().stream().filter(quest -> !named.containsKey(quest))
                .forEach(quest -> errors.add("Quest has no named public definition: " + quest.id()));
        return List.copyOf(errors);
    }

    public static final QuestDefinition SIDE_EV_EXTRACTION = require("side.ev-extraction");
    public static final QuestDefinition SIDE_EV_SUPPLY = require("side.ev-supply");
    public static final QuestDefinition SIDE_IV_EXTRACTION = require("side.iv-extraction");
    public static final QuestDefinition SIDE_IV_SUPPLY = require("side.iv-supply");
    public static final QuestDefinition SIDE_LUV_EXTRACTION = require("side.luv-extraction");
    public static final QuestDefinition SIDE_LUV_SUPPLY = require("side.luv-supply");
    public static final QuestDefinition SIDE_ZPM_EXTRACTION = require("side.zpm-extraction");
    public static final QuestDefinition SIDE_ZPM_SUPPLY = require("side.zpm-supply");
    public static final QuestDefinition SIDE_UV_EXTRACTION = require("side.uv-extraction");
    public static final QuestDefinition SIDE_UV_SUPPLY = require("side.uv-supply");
    public static final QuestDefinition SIDE_UHV_EXTRACTION = require("side.uhv-extraction");
    public static final QuestDefinition SIDE_UHV_SUPPLY = require("side.uhv-supply");
    public static final QuestDefinition SIDE_UEV_EXTRACTION = require("side.uev-extraction");
    public static final QuestDefinition SIDE_UEV_SUPPLY = require("side.uev-supply");
    public static final QuestDefinition SIDE_UIV_EXTRACTION = require("side.uiv-extraction");
    public static final QuestDefinition SIDE_UIV_SUPPLY = require("side.uiv-supply");
    public static final QuestDefinition SIDE_UMV_EXTRACTION = require("side.umv-extraction");
    public static final QuestDefinition SIDE_UMV_SUPPLY = require("side.umv-supply");
    public static final QuestDefinition SIDE_UXV_EXTRACTION = require("side.uxv-extraction");
    public static final QuestDefinition SIDE_UXV_SUPPLY = require("side.uxv-supply");
    public static final QuestDefinition SIDE_OPV_EXTRACTION = require("side.opv-extraction");
    public static final QuestDefinition SIDE_OPV_SUPPLY = require("side.opv-supply");
    public static final QuestDefinition SIDE_MAX_EXTRACTION = require("side.max-extraction");
    public static final QuestDefinition SIDE_MAX_SUPPLY = require("side.max-supply");
    public static final QuestDefinition SIDE_NANOCHIP_COMPLEX = require("side.nanochip-complex");
    public static final QuestDefinition SIDE_NANO_FORGE = require("side.nano-forge");

    private static Map<String, QuestDefinition> load() {
        Map<String, QuestDefinition> quests = new LinkedHashMap<>();
        for (QuestDefinition quest : QuestCampaign.create()) {
            if (quests.putIfAbsent(quest.id(), quest) != null) {
                throw new IllegalStateException("Duplicate quest ID: " + quest.id());
            }
        }
        for (Tier tier : Tier.values()) {
            if (tier == Tier.ULV) continue;
            String id = tier.name().toLowerCase(java.util.Locale.ROOT);
            requirePresent(quests, "main." + id + "-components");
            requirePresent(quests, "main." + id + "-infrastructure");
            requirePresent(quests, "main." + id + "-factory");
        }
        return Collections.unmodifiableMap(quests);
    }

    private static void requirePresent(Map<String, QuestDefinition> quests, String id) {
        if (!quests.containsKey(id)) throw new IllegalStateException("Missing named quest definition: " + id);
    }
}
