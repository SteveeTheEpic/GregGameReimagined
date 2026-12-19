package de.stevee.greggame.domain.fluid;

public final class Fluids {
    public static final Fluid WATER = new Fluid("water", "Water");
    public static final Fluid PURIFIED_WATER_3 = new Fluid("purified_water_3", "Grade 3 Purified Water");
    public static final Fluid PURIFIED_WATER_4 = new Fluid("purified_water_4", "Grade 4 Purified Water");
    public static final Fluid PURIFIED_WATER_5 = new Fluid("purified_water_5", "Grade 5 Purified Water");
    public static final Fluid PURIFIED_WATER_6 = new Fluid("purified_water_6", "Grade 6 Purified Water");
    public static final Fluid PURIFIED_WATER_7 = new Fluid("purified_water_7", "Grade 7 Purified Water");
    public static final Fluid PURIFIED_WATER_8 = new Fluid("purified_water_8", "Grade 8 Purified Water");
    public static final Fluid STEAM = new Fluid("steam", "Steam");
    public static final Fluid RUBBER_SOLUTION = new Fluid("rubber_solution", "Rubber Solution");
    public static final Fluid WASTE_FLUID = new Fluid("waste_fluid", "Waste Fluid");
    public static final Fluid AIR = new Fluid("air", "Atmospheric Air");
    public static final Fluid OXYGEN = new Fluid("oxygen", "Oxygen");
    public static final Fluid NITROGEN = new Fluid("nitrogen", "Nitrogen");
    public static final Fluid HYDROGEN = new Fluid("hydrogen", "Hydrogen");
    public static final Fluid CHLORINE = new Fluid("chlorine", "Chlorine");
    public static final Fluid FLUORINE = new Fluid("fluorine", "Fluorine");
    public static final Fluid HYDROCHLORIC_ACID = new Fluid("hydrochloric_acid", "Hydrochloric Acid");
    public static final Fluid SULFUR_DIOXIDE = new Fluid("sulfur_dioxide", "Sulfur Dioxide");
    public static final Fluid SULFUR_TRIOXIDE = new Fluid("sulfur_trioxide", "Sulfur Trioxide");
    public static final Fluid SULFURIC_ACID = new Fluid("sulfuric_acid", "Sulfuric Acid");
    public static final Fluid CAUSTIC_SOLUTION = new Fluid("caustic_solution", "Sodium Hydroxide Solution");
    public static final Fluid SODIUM_ALUMINATE_SOLUTION =
            new Fluid("sodium_aluminate_solution", "Sodium Aluminate Solution");
    public static final Fluid TRICHLOROSILANE = new Fluid("trichlorosilane", "Trichlorosilane");
    public static final Fluid PURIFIED_TRICHLOROSILANE =
            new Fluid("purified_trichlorosilane", "Purified Trichlorosilane");
    public static final Fluid PHOTORESIST = new Fluid("photoresist", "Photoresist");
    public static final Fluid ETCHANT = new Fluid("etchant", "Semiconductor Etchant");
    public static final Fluid PHOSPHINE = new Fluid("phosphine", "Phosphine Dopant Gas");
    public static final Fluid CARBON_MONOXIDE = new Fluid("carbon_monoxide", "Carbon Monoxide");
    public static final Fluid CARBON_DIOXIDE = new Fluid("carbon_dioxide", "Carbon Dioxide");
    public static final Fluid CRUDE_OIL = new Fluid("crude_oil", "Crude Oil");
    public static final Fluid NAPHTHA = new Fluid("naphtha", "Naphtha");
    public static final Fluid COAL_TAR = new Fluid("coal_tar", "Coal Tar");
    public static final Fluid BENZENE = new Fluid("benzene", "Benzene");
    public static final Fluid ETHYLENE = new Fluid("ethylene", "Ethylene");
    public static final Fluid BUTADIENE = new Fluid("butadiene", "Butadiene");
    public static final Fluid STYRENE = new Fluid("styrene", "Styrene");
    public static final Fluid AMMONIA = new Fluid("ammonia", "Ammonia");
    public static final Fluid NITRIC_ACID = new Fluid("nitric_acid", "Nitric Acid");
    public static final Fluid NITROBENZENE = new Fluid("nitrobenzene", "Nitrobenzene");
    public static final Fluid HYDROGEN_PLASMA = new Fluid("hydrogen_plasma", "Hydrogen Plasma");
    public static final Fluid MOLTEN_ETERNITY = new Fluid("molten_eternity", "Molten Eternity Alloy");
    public static final Fluid MOLTEN_SPACETIME = new Fluid("molten_spacetime", "Molten SpaceTime");
    public static final Fluid MOLTEN_COPPER = new Fluid("molten_copper", "Molten Copper");
    public static final Fluid MOLTEN_IRON = new Fluid("molten_iron", "Molten Iron");
    public static final Fluid UU_MATTER = new Fluid("uu_matter", "UU-Matter");
    public static final Fluid SHIFTED_PLASMA = new Fluid("shifted_plasma", "Dimensionally Shifted Plasma");
    public static final Fluid STABILIZED_PLASMA = new Fluid("stabilized_plasma", "Stabilized Stellar Plasma");
    public static final Fluid NAQUADAH_FUEL = new Fluid("naquadah_fuel", "Naquadah Fuel");

    private Fluids() { }

    public static Fluid register(String id, String displayName) {
        return new Fluid(id, displayName);
    }
}
