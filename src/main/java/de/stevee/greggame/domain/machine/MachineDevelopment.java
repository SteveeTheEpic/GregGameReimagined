package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.progression.Progression.Tier;

/** Development stages are independent of the installed voltage hatch. */
public enum MachineDevelopment {
    NANITE_LAB("Nanite Lab", "Swarm replication and seed recovery", Tier.UEV, Tier.UIV, Tier.UMV),
    ORBITAL_DISPATCH("Orbital Dispatch", "Orbital cargo and deep-orbit surveys", Tier.UHV, Tier.UEV, Tier.UIV),
    STELLAR_OBSERVATORY("Stellar Observatory", "Stellar simulations and bulk deposits", Tier.UXV, Tier.OpV, Tier.MAX),
    QUANTUM_CONTROL("Quantum Control", "Direct material conversion", Tier.UHV, Tier.UEV, Tier.UMV),
    BLAST_CONTROL("Blast Control", "High-volume alloy smelting", Tier.ZPM, Tier.UV, Tier.UHV),
    THERMAL_CONTROL("Thermal Control", "Molten casting and plasma production", Tier.MAX, Tier.MAX, Tier.MAX),
    PRECISION_LAB("Precision Lab", "Wafer and conductor fabrication", Tier.MAX, Tier.MAX, Tier.MAX),
    SINGULARITY_CONTROL("Singularity Control", "Stock densification", Tier.MAX, Tier.MAX, Tier.MAX);

    private final String title;
    private final String operation;
    private final Tier[] requirements;

    MachineDevelopment(String title, String operation, Tier... requirements) {
        this.title = title;
        this.operation = operation;
        this.requirements = requirements;
    }

    public String title() { return title; }
    public String operation() { return operation; }
    public Tier requiredVoltage(int developmentTier) { return requirements[developmentTier - 2]; }

    public static MachineDevelopment forMachine(Machine machine) {
        Machine definition = machine.getDefinition();
        if (definition == Machines.NANO_FORGE) return NANITE_LAB;
        if (definition == Machines.SPACE_ELEVATOR) return ORBITAL_DISPATCH;
        if (definition == Machines.EYE_OF_HARMONY) return STELLAR_OBSERVATORY;
        if (definition == Machines.QUANTUM_FORCE_TRANSFORMER) return QUANTUM_CONTROL;
        if (definition == Machines.MEGA_BLAST_FURNACE) return BLAST_CONTROL;
        if (definition == Machines.GODFORGE) return THERMAL_CONTROL;
        if (definition == Machines.PRECISE_ASSEMBLER) return PRECISION_LAB;
        if (definition == Machines.BLACK_HOLE_COMPRESSOR) return SINGULARITY_CONTROL;
        return null;
    }
}
