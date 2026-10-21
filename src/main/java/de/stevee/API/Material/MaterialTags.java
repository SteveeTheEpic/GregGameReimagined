package de.stevee.API.Material;

import static de.stevee.API.Material.Material.FLAGS.*;

/** Stable material-form tags backed by canonical registered item definitions. */
public final class MaterialTags {
    public static final MaterialFormTag ORES = new MaterialFormTag("ores", ORE);
    public static final MaterialFormTag CRUSHED_ORES = new MaterialFormTag("crushed_ores", CRUSHED_ORE);
    public static final MaterialFormTag CONCENTRATES = new MaterialFormTag("concentrates", CONCENTRATE);
    public static final MaterialFormTag DUSTS = new MaterialFormTag("dusts", DUST);
    public static final MaterialFormTag INGOTS = new MaterialFormTag("ingots", INGOT);
    public static final MaterialFormTag PLATES = new MaterialFormTag("plates", PLATE);
    public static final MaterialFormTag SHEETS = new MaterialFormTag("sheets", SHEET);
    public static final MaterialFormTag RODS = new MaterialFormTag("rods", ROD);
    public static final MaterialFormTag GEARS = new MaterialFormTag("gears", GEAR);
    public static final MaterialFormTag BOLTS = new MaterialFormTag("bolts", BOLT);
    public static final MaterialFormTag SCREWS = new MaterialFormTag("screws", SCREW);
    public static final MaterialFormTag ROTORS = new MaterialFormTag("rotors", ROTOR);
    public static final MaterialFormTag WIRES = new MaterialFormTag("wires", WIRE);
    public static final MaterialFormTag FINE_WIRES = new MaterialFormTag("fine_wires", FINE_WIRE);
    public static final MaterialFormTag FOILS = new MaterialFormTag("foils", FOIL);
    public static final MaterialFormTag CABLES = new MaterialFormTag("cables", CABLE);

    public static MaterialFormTag forForm(Material.FLAGS form) {
        return switch (form) {
            case ORE -> ORES;
            case CRUSHED_ORE -> CRUSHED_ORES;
            case CONCENTRATE -> CONCENTRATES;
            case DUST -> DUSTS;
            case INGOT -> INGOTS;
            case PLATE -> PLATES;
            case SHEET -> SHEETS;
            case ROD -> RODS;
            case GEAR -> GEARS;
            case BOLT -> BOLTS;
            case SCREW -> SCREWS;
            case ROTOR -> ROTORS;
            case WIRE -> WIRES;
            case FINE_WIRE -> FINE_WIRES;
            case FOIL -> FOILS;
            case CABLE -> CABLES;
            case HAND_CRAFTABLE -> throw new IllegalArgumentException(
                    "Hand-craftable is not a material item form");
        };
    }

    private MaterialTags() { }
}
