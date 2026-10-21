package de.stevee.API.Craft;

import de.stevee.API.Progression.Progression.Tier;
import de.stevee.API.Progression.Progression;

/** Manufacturing fidelity class, independent of electrical progression. */
public enum RealismTier {
    TIER_1("Foundational"),
    TIER_2("Industrial"),
    TIER_3("Advanced"),
    TIER_4("High-fidelity"),
    TIER_5("Extreme endgame");

    private final String displayName;

    RealismTier(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public static RealismTier forProcess(String category, String name, Progression.Tier progressionTier) {
        String process = (category + " " + name).toLowerCase(java.util.Locale.ROOT);
        if (process.contains("alloy production")) {
            if (containsAny(process, "steel", "bronze", "brass", "electrum", "invar")) return TIER_2;
            if (containsAny(process, "kanthal", "stainless", "tungstensteel")) return TIER_3;
        }
        if (containsAny(process, "neutronium", "infinity", "hypogen", "spacetime",
                "transcendent", "eternity", "maximum", "naquadah", "cosmic")) {
            return TIER_5;
        }
        if (containsAny(process, "semiconductor", "wafer", "photolithography", "integrated circuit",
                "advanced electronics", "silicon purification")) {
            return TIER_4;
        }
        if (containsAny(process, "electronics", "battery", "precision", "chemical", "electrolysis",
                "refining", "alloy", "wire and cable", "ore beneficiation")) {
            return TIER_3;
        }
        if (containsAny(process, "machine construction", "components", "fasteners",
                "metal forming", "smelting", "ore processing", "energy storage", "power generation")) {
            return progressionTier.ordinal() == 0 ? TIER_1 : TIER_2;
        }
        return progressionTier.ordinal() >= 8 ? TIER_5
                : progressionTier.ordinal() >= 5 ? TIER_4
                : progressionTier.ordinal() >= 3 ? TIER_3
                : progressionTier.ordinal() >= 1 ? TIER_2 : TIER_1;
    }

    private static boolean containsAny(String value, String... terms) {
        for (String term : terms) {
            if (value.contains(term)) return true;
        }
        return false;
    }
}
