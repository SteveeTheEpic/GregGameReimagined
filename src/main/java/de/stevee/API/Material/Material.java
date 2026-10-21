package de.stevee.API.Material;

import lombok.Getter;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class Material {
    private final String id;
    private final String displayName;
    private final Category category;
    private final String chemicalSymbol;
    private final int atomicNumber;
    @Getter
    private int requiredTier;
    private boolean oreFarmable;
    private Set<FLAGS> flags = new HashSet<>();
    private boolean frozen;

    public Material(String id) {
        this(id, id, Category.INTERMEDIATE, "", 0);
    }

    public Material(String id, String displayName, Category category, String chemicalSymbol, int atomicNumber) {
        if (id == null || id.isBlank() || displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("Material identity and display name are required");
        }
        if (category == null) throw new IllegalArgumentException("Material category is required");
        if (category == Category.ELEMENT) {
            if (chemicalSymbol == null || chemicalSymbol.isBlank() || atomicNumber < 1) {
                throw new IllegalArgumentException("Elements require a symbol and atomic number");
            }
        } else if (chemicalSymbol != null && !chemicalSymbol.isBlank() || atomicNumber != 0) {
            throw new IllegalArgumentException("Only elements may define a symbol and atomic number");
        }
        this.id = id;
        this.displayName = displayName;
        this.category = category;
        this.chemicalSymbol = chemicalSymbol == null ? "" : chemicalSymbol;
        this.atomicNumber = atomicNumber;
    }

    public Material addFlag(FLAGS flags) {
        return addFlags(flags);
    }

    public Material setRequiredTier(int requiredTier) {
        ensureMutable();
        if (requiredTier < 0) throw new IllegalArgumentException("Required tier cannot be negative");
        this.requiredTier = requiredTier;
        return this;
    }

    public Material setOreFarmable(boolean oreFarmable) {
        ensureMutable();
        this.oreFarmable = oreFarmable;
        return this;
    }

    public boolean isOreFarmable() {
        return oreFarmable;
    }

    public Material addFlags(FLAGS... flags) {
        ensureMutable();
        if (flags == null) throw new IllegalArgumentException("Material flags are required");
        this.flags.addAll(Arrays.stream(flags).toList());
        return this;
    }

    public boolean hasFlag(FLAGS flag) {
        return flags.contains(flag);
    }

    public String id() {
        return id;
    }
    public String displayName() { return displayName; }
    public Category category() { return category; }
    public String chemicalSymbol() { return chemicalSymbol; }
    public int atomicNumber() { return atomicNumber; }

    public Set<FLAGS> flags() {
        return Set.copyOf(flags);
    }

    void freeze() {
        flags = Set.copyOf(flags);
        frozen = true;
    }

    private void ensureMutable() {
        if (frozen) throw new IllegalStateException("Registered material definitions are immutable");
    }

    public enum Category {
        ELEMENT,
        ALLOY,
        COMPOUND,
        MINERAL,
        INTERMEDIATE,
        SPECULATIVE
    }

    public enum FLAGS {
        HAND_CRAFTABLE(""),
        ORE("Ore"),
        CRUSHED_ORE("Crushed Ore"),
        CONCENTRATE("Concentrate"),
        INGOT("Ingot"),
        ROD("Rod"),
        PLATE("Plate"),
        SHEET("Sheet"),
        WIRE("Wire"),
        FINE_WIRE("Fine Wire"),
        FOIL("Foil"),
        DUST("Dust"),
        GEAR("Gear"),
        BOLT("Bolt"),
        SCREW("Screw"),
        CABLE("Cable"),
        ROTOR("Rotor");

        private final String displayName;
        FLAGS(String displayName) {
            this.displayName = displayName;
        }
        public String displayName() {
            return displayName;
        }
    }
}
