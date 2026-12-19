package de.stevee.greggame.domain.machine.structure;

import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.state.GameStateLock;
import lombok.Getter;

import java.util.*;

public final class MultiblockAssembly {
    private final Machine machine;
    @Getter
    private final StructureDefinition definition;
    private final EnumMap<MachinePart, Integer> parts = new EnumMap<>(MachinePart.class);
    private int tier;
    private int energyHatchTier;
    private String casingName;
    private int casingCount;
    private FormationResult lastResult = new FormationResult(false, List.of("Not checked"), Set.of());

    public MultiblockAssembly(Machine machine, StructureDefinition definition, int tier) {
        this.machine = Objects.requireNonNull(machine);
        this.definition = Objects.requireNonNull(definition);
        this.energyHatchTier = tier;
        setTier(tier);
    }

    public void setEnergyHatchTier(int tier) {
        synchronized (GameStateLock.LOCK) {
            if (tier < 0 || tier >= de.stevee.greggame.domain.energy.Energy.VF.values().length) {
                throw new IllegalArgumentException("Energy hatch tier is out of range");
            }
            energyHatchTier = tier;
        }
    }

    public int getEnergyHatchTier() {
        synchronized (GameStateLock.LOCK) { return energyHatchTier; }
    }

    public void setTier(int tier) {
        synchronized (GameStateLock.LOCK) {
            if (tier < 0) throw new IllegalArgumentException("Tier cannot be negative");
            this.tier = tier;
            revalidate();
        }
    }

    public int getTier() {
        synchronized (GameStateLock.LOCK) { return tier; }
    }

    public Map<MachinePart, Integer> getParts() {
        synchronized (GameStateLock.LOCK) { return Map.copyOf(parts); }
    }
    public FormationResult getLastResult() {
        synchronized (GameStateLock.LOCK) { return lastResult; }
    }
    public String getCasingName() {
        synchronized (GameStateLock.LOCK) { return casingName; }
    }
    public int getCasingCount() {
        synchronized (GameStateLock.LOCK) { return casingCount; }
    }

    public void setCasing(String casingName, int casingCount) {
        synchronized (GameStateLock.LOCK) {
            if (casingCount < 0) throw new IllegalArgumentException("Casing count cannot be negative");
            this.casingName = casingCount == 0 ? null : Objects.requireNonNull(casingName);
            this.casingCount = casingCount;
            if (casingCount > 0) parts.put(MachinePart.CASING, casingCount);
            else parts.remove(MachinePart.CASING);
            revalidate();
        }
    }

    public void setPartCount(MachinePart part, int count) {
        synchronized (GameStateLock.LOCK) {
            if (count < 0) throw new IllegalArgumentException("Part count cannot be negative");
            Objects.requireNonNull(part);
            if (count == 0) parts.remove(part);
            else parts.put(part, count);
            revalidate();
        }
    }

    public FormationResult validateAndForm() {
        synchronized (GameStateLock.LOCK) {
            lastResult = definition.validate(parts, tier, casingName, casingCount);
            machine.setFormed(lastResult.formed());
            return lastResult;
        }
    }

    /** Configures the parts included with a controller. Heating coils are installed separately. */
    public FormationResult configureStandard() {
        synchronized (GameStateLock.LOCK) {
            parts.clear();
            parts.putAll(definition.standardParts(machine.getHeatingCoil() != null));
            casingName = definition.requiredCasing();
            casingCount = definition.requiredCasingCount();
            return validateAndForm();
        }
    }

    private void revalidate() { validateAndForm(); }
}
