package de.stevee.greggame.domain.material;

import de.stevee.greggame.domain.progression.Progression;

import static de.stevee.greggame.domain.material.Material.FLAGS.*;

/** Central material identities and classifications for this GT-inspired standalone game. */
public final class Materials {
    public static final MaterialRegistry materialRegistry = new MaterialRegistry();

    public static final Material IRON = element("Iron", "Iron", "Fe", 26, true, false);
    public static final Material COPPER = element("Copper", "Copper", "Cu", 29, true, true);
    public static final Material TIN = element("Tin", "Tin", "Sn", 50, true, true);
    public static final Material GOLD = element("Gold", "Gold", "Au", 79, true, true);
    public static final Material ALUMINIUM = element("Aluminium", "Aluminium", "Al", 13, true, true);
    public static final Material LEAD = element("Lead", "Lead", "Pb", 82, true, false);
    public static final Material NICKEL = element("Nickel", "Nickel", "Ni", 28, true, true);
    public static final Material SILVER = element("Silver", "Silver", "Ag", 47, true, true);
    public static final Material ZINC = element("Zinc", "Zinc", "Zn", 30, true, true);
    public static final Material TUNGSTEN = element("Tungsten", "Tungsten", "W", 74, true, false);
    public static final Material CHROME = element("Chrome", "Chromium", "Cr", 24, true, false);
    public static final Material MANGANESE = element("Manganese", "Manganese", "Mn", 25, true, false);
    public static final Material TITANIUM = element("Titanium", "Titanium", "Ti", 22, true, false);
    public static final Material MOLYBDENUM = element("Molybdenum", "Molybdenum", "Mo", 42, true, false);
    public static final Material VANADIUM = element("Vanadium", "Vanadium", "V", 23, true, false);
    public static final Material COBALT = element("Cobalt", "Cobalt", "Co", 27, true, true);
    public static final Material RUTHENIUM = platinumGroupElement("Ruthenium", "Ru", 44);
    public static final Material RHODIUM = platinumGroupElement("Rhodium", "Rh", 45);
    public static final Material PALLADIUM = platinumGroupElement("Palladium", "Pd", 46);
    public static final Material PLATINUM = platinumGroupElement("Platinum", "Pt", 78);
    public static final Material OSMIUM = element("Osmium", "Osmium", "Os", 76, true, true);
    public static final Material IRIDIUM = element("Iridium", "Iridium", "Ir", 77, true, true);

    public static final Material WROUGHT_IRON = alloy("Wrought Iron", false);
    public static final Material STEEL = alloy("Steel", false);
    public static final Material BRONZE = alloy("Bronze", false);
    public static final Material BRASS = alloy("Brass", false);
    public static final Material ELECTRUM = alloy("Electrum", true);
    public static final Material INVAR = alloy("Invar", false);
    public static final Material KANTHAL = alloy("Kanthal", false);
    public static final Material STAINLESS_STEEL = alloy("Stainless Steel", false);
    public static final Material TUNGSTENSTEEL = alloy("Tungstensteel", false);
    public static final Material HSS_G = alloy("HSS-G", false);
    public static final Material OSMIRIDIUM = alloy("Osmiridium", true);
    public static final Material RHODIUM_PLATED_PALLADIUM = simpleAlloy("Rhodium-Plated Palladium");
    public static final Material MHD_STAR_MATTER = speculativeMetal("Magnetohydrodynamically Constrained Star Matter");
    public static final Material MAGMATTER = speculativeMetal("MagMatter");
    public static final Material RURIDIT = simpleAlloy("Ruridit");
    public static final Material NAQUADAH = speculativeMetal("Naquadah");
    public static final Material ENRICHED_NAQUADAH = speculativeMetal("Enriched Naquadah");
    public static final Material NAQUADRIA = speculativeMetal("Naquadria");
    public static final Material NAQUADAH_ALLOY = alloy("Naquadah Alloy", true);
    public static final Material NEUTRONIUM = speculative("Neutronium");
    public static final Material COSMIC_NEUTRONIUM = speculative("Cosmic Neutronium");
    public static final Material INFINITY = speculative("Infinity");
    public static final Material HYPOGEN = speculative("Hypogen");
    public static final Material SPACETIME = speculative("SpaceTime");
    public static final Material TRANSCENDENT_METAL = speculative("Transcendent Metal");
    public static final Material ETERNITY_ALLOY = alloy("Eternity Alloy", true);
    public static final Material MAXIMUM_ALLOY = alloy("Maximum Alloy", true);

    static {
        java.util.Arrays.stream(Materials.class.getDeclaredFields())
                .filter(field -> java.lang.reflect.Modifier.isPublic(field.getModifiers())
                        && java.lang.reflect.Modifier.isStatic(field.getModifiers())
                        && Material.class.isAssignableFrom(field.getType()))
                .sorted(java.util.Comparator.comparing(java.lang.reflect.Field::getName))
                .forEach(field -> {
                    try {
                        materialRegistry.register((Material) field.get(null));
                    } catch (IllegalAccessException exception) {
                        throw new ExceptionInInitializerError(exception);
                    }
                });
    }

    private Materials() { }

    private static Material element(String id, String displayName, String symbol, int atomicNumber,
                                   boolean hasOre, boolean conductive) {
        return material(id, displayName, Material.Category.ELEMENT, symbol, atomicNumber, hasOre, conductive);
    }

    private static Material alloy(String id, boolean conductive) {
        return material(id, id, Material.Category.ALLOY, "", 0, false, conductive);
    }

    private static Material simpleAlloy(String id) {
        return new Material(id, id, Material.Category.ALLOY, "", 0)
                .addFlags(DUST, INGOT, PLATE);
    }

    private static Material platinumGroupElement(String id, String symbol, int atomicNumber) {
        return new Material(id, id, Material.Category.ELEMENT, symbol, atomicNumber)
                .addFlags(DUST, INGOT, PLATE);
    }

    private static Material speculativeMetal(String id) {
        return new Material(id, id, Material.Category.SPECULATIVE, "", 0)
                .addFlags(DUST, INGOT, PLATE);
    }

    private static Material speculative(String id) {
        return material(id, id, Material.Category.SPECULATIVE, "", 0, false, true);
    }

    private static Material material(String id, String displayName, Material.Category category,
                                     String symbol, int atomicNumber, boolean hasOre, boolean conductive) {
        Material material = new Material(id, displayName, category, symbol, atomicNumber)
                .addFlags(INGOT, DUST, PLATE, ROD, GEAR, BOLT, SCREW, ROTOR);
        if (hasOre) material.addFlag(ORE).setOreFarmable(true);
        if (id.equals("Chrome")) material.addFlags(CRUSHED_ORE, CONCENTRATE);
        if (conductive) material.addFlags(WIRE, FINE_WIRE, FOIL, CABLE);
        if (id.equals("Iron") || id.equals("Copper")) material.setRequiredTier(1);
        Progression.Tier miningTier = Progression.getInstance().materialTier(id);
        if (id.equals("Aluminium")) {
            // The first Aluminium plates commission the MV workshop and its Omni Tool.
            miningTier = Progression.Tier.LV;
        } else if (id.equals("Titanium")) {
            // Titanium is an input to the HV tool, so MV tools must be able to gather its ore.
            miningTier = Progression.Tier.MV;
        }
        material.setRequiredTier(Math.max(material.getRequiredTier(), miningTier.ordinal()));
        return material;
    }
}
