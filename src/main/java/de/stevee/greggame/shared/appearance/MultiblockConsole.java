package de.stevee.greggame.shared.appearance;

import de.stevee.greggame.domain.energy.Energy.VF;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.Machines;

public enum MultiblockConsole {
    EXTRACTION("EXTRACTION ARRAY", "▥ ▧ ▥"),
    SPACE_ELEVATOR("SPACE ELEVATOR · MINING CONTROL", "⇡ ║ ⇡"),
    EYE_OF_HARMONY("EYE OF HARMONY · SIMULATION", "◈ ◎ ◈"),
    QUANTUM("QUANTUM FORCE TRANSFORMER · LINE BYPASSES", "▰ ◈ ▱"),
    GODFORGE("FORGE OF THE GODS · THERMAL CONTROL", "≋ ☼ ≋"),
    GATE_ASSEMBLY("GENERAL ADVANCED ASSEMBLY LINE", "▰ ╬ ▰"),
    STARGATE("STARGATE · WORMHOLE CONTROL", "◁ ◎ ▷"),
    NANOCHIP("NANOCHIP VACUUM BUS", "▣ ╬ ▣"),
    ORBITAL("ORBITAL CONTROL", "◁ ◎ ▷"),
    PLASMA("PLASMA CONTAINMENT", "≋ ◈ ≋"),
    STELLAR("STELLAR CONTROL", "✧ ◇ ✧");

    private final String title;
    private final String emblem;

    MultiblockConsole(String title, String emblem) {
        this.title = title;
        this.emblem = emblem;
    }

    public String title() { return title; }
    public String emblem() { return emblem; }

    public static MultiblockConsole forMachine(Machine machine) {
        VF tier = machine.getDefinition().getVoltageTier();
        if (!machine.isMultiblock() || tier.ordinal() < VF.UV.ordinal()) return null;
        if (machine.getDefinition() == Machines.SPACE_ELEVATOR) return SPACE_ELEVATOR;
        if (machine.getDefinition() == Machines.EYE_OF_HARMONY) return EYE_OF_HARMONY;
        if (machine.getDefinition() == Machines.NANOCHIP_ASSEMBLY_COMPLEX) return NANOCHIP;
        if (machine.getDefinition() == Machines.QUANTUM_FORCE_TRANSFORMER) return QUANTUM;
        if (machine.getDefinition() == Machines.GODFORGE) return GODFORGE;
        if (machine.getDefinition() == Machines.GENERAL_ADVANCED_ASSEMBLY_LINE) return GATE_ASSEMBLY;
        if (machine.getDefinition() == Machines.STARGATE) return STARGATE;
        if (Machines.TIER_PLANTS.containsValue(machine.getDefinition())) return EXTRACTION;
        return switch (tier) {
            case UV, UHV, UEV, UIV -> ORBITAL;
            case UMV, UXV -> PLASMA;
            default -> STELLAR;
        };
    }

    public static String structure(Machine machine) {
        if (!machine.isInstance()) return "Blueprint";
        if (!machine.isFormed()) return "Structure incomplete";
        if (machine.isProductionPaused()) return "Production paused";
        return "Structure online";
    }

    public String readout(Machine machine) {
        return switch (this) {
            case EXTRACTION -> machine.getMaxParallel() + " parallel";
            case SPACE_ELEVATOR, EYE_OF_HARMONY -> machine.getEffectiveVoltageTier() + " hatch";
            case NANOCHIP -> "12 module slots";
            case ORBITAL, QUANTUM, STARGATE -> machine.getEffectiveVoltageTier() + " hatch";
            case GATE_ASSEMBLY -> "3 billion units per Stargate component";
            case GODFORGE, PLASMA -> machine.hasHeatingCoils() ? "%,d K".formatted(machine.getHeatingCoilTemperature())
                    : "%,d EU/t limit".formatted(machine.getMaxPowerPerTick(machine.getEffectiveVoltageTier()));
            case STELLAR -> "%,d EU/t limit".formatted(machine.getMaxPowerPerTick(machine.getEffectiveVoltageTier()));
        };
    }

    public VF artworkTier(VF defaultTier) {
        return switch (this) {
            case SPACE_ELEVATOR -> VF.UEV;
            case EYE_OF_HARMONY -> VF.OpV;
            default -> defaultTier;
        };
    }
}
