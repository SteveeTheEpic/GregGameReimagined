package de.stevee.greggame.domain.machine.structure;

import de.stevee.greggame.domain.machine.HeatingCoil;

import java.util.*;

/** Declarative component and ability requirements for a logical TUI multiblock assembly. */
public final class StructureDefinition {
    private final String id;
    private final Map<MachinePart, Integer> minimumCounts;
    private final Map<MachinePart, Integer> maximumCounts;
    private final Set<MachinePart> allowedParts;
    private final Set<MachineAbility> requiredAbilities;
    private final int minimumTier;
    private final int maximumTier;
    private final int maximumParts;
    private final String requiredCasing;
    private final int requiredCasingCount;

    private StructureDefinition(Builder builder) {
        id = builder.id;
        minimumCounts = Map.copyOf(builder.minimumCounts);
        maximumCounts = Map.copyOf(builder.maximumCounts);
        allowedParts = Set.copyOf(builder.allowedParts);
        requiredAbilities = Set.copyOf(builder.requiredAbilities);
        minimumTier = builder.minimumTier;
        maximumTier = builder.maximumTier;
        maximumParts = builder.maximumParts;
        requiredCasing = builder.requiredCasing;
        requiredCasingCount = builder.requiredCasingCount;
    }

    public static Builder builder(String id) { return new Builder(id); }
    public String id() { return id; }
    public Set<MachineAbility> requiredAbilities() { return requiredAbilities; }
    public String requiredCasing() { return requiredCasing; }
    public int requiredCasingCount() { return requiredCasingCount; }
    public Set<MachinePart> allowedParts() { return allowedParts; }
    public Map<MachinePart, Integer> minimumCounts() { return minimumCounts; }

    public Map<MachinePart, Integer> standardParts(boolean heatingCoilsInstalled) {
        var parts = new EnumMap<MachinePart, Integer>(MachinePart.class);
        if (heatingCoilsInstalled) parts.put(MachinePart.HEATING_COIL, HeatingCoil.BLOCKS_PER_SET);
        minimumCounts.forEach((part, count) -> {
            if (part != MachinePart.HEATING_COIL && count > 0) parts.put(part, count);
        });
        for (MachinePart part : allowedParts) {
            if (part.ability().filter(requiredAbilities::contains).isPresent()
                    && maximumCount(part) > 0) parts.putIfAbsent(part, 1);
        }
        return parts;
    }

    public int maximumCount(MachinePart part) {
        return allowedParts.contains(part) ? Math.min(maximumParts, maximumCounts.getOrDefault(part, maximumParts)) : 0;
    }

    public FormationResult validate(Map<MachinePart, Integer> parts, int tier) {
        return validate(parts, tier, null, 0);
    }

    public FormationResult validate(Map<MachinePart, Integer> parts, int tier,
                                    String casingName, int casingCount) {
        List<String> errors = new ArrayList<>();
        EnumSet<MachineAbility> abilities = EnumSet.noneOf(MachineAbility.class);
        long total = 0;
        for (Map.Entry<MachinePart, Integer> entry : parts.entrySet()) {
            MachinePart part = entry.getKey();
            int count = entry.getValue();
            if (count < 0) {
                errors.add(part + " count cannot be negative");
                continue;
            }
            if (count > 0 && !allowedParts.contains(part)) {
                errors.add("Unexpected machine part: " + part);
                continue;
            }
            total += count;
            if (count > 0) part.ability().ifPresent(abilities::add);
            int maximum = maximumCounts.getOrDefault(part, Integer.MAX_VALUE);
            if (count > maximum) errors.add("Allows at most " + maximum + " " + part + "; found " + count);
        }
        for (Map.Entry<MachinePart, Integer> requirement : minimumCounts.entrySet()) {
            int actual = parts.getOrDefault(requirement.getKey(), 0);
            if (actual < requirement.getValue()) {
                errors.add("Requires at least " + requirement.getValue() + " "
                        + requirement.getKey() + "; found " + actual);
            }
        }
        if (total > maximumParts) errors.add("Too many machine parts: " + total);
        if (requiredCasing != null) {
            if (!requiredCasing.equals(casingName)) {
                errors.add("Requires " + requiredCasing + " casing; found "
                        + (casingName == null ? "no tiered casing" : casingName));
            }
            if (casingCount < requiredCasingCount) {
                errors.add("Requires at least " + requiredCasingCount + " "
                        + requiredCasing + "; found " + casingCount);
            }
        }
        if (tier < minimumTier || tier > maximumTier) {
            errors.add("Tier " + tier + " is outside the required range " + minimumTier + "-" + maximumTier);
        }
        if (!abilities.containsAll(requiredAbilities)) {
            EnumSet<MachineAbility> missing = EnumSet.copyOf(requiredAbilities);
            missing.removeAll(abilities);
            errors.add("Missing abilities: " + missing);
        }
        return new FormationResult(errors.isEmpty(), errors, abilities);
    }

    public static final class Builder {
        private final String id;
        private final Map<MachinePart, Integer> minimumCounts = new EnumMap<>(MachinePart.class);
        private final Map<MachinePart, Integer> maximumCounts = new EnumMap<>(MachinePart.class);
        private final Set<MachinePart> allowedParts = EnumSet.noneOf(MachinePart.class);
        private final Set<MachineAbility> requiredAbilities = EnumSet.noneOf(MachineAbility.class);
        private int minimumTier;
        private int maximumTier = Integer.MAX_VALUE;
        private int maximumParts = Integer.MAX_VALUE;
        private String requiredCasing;
        private int requiredCasingCount;

        private Builder(String id) {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("Structure id is required");
            this.id = id;
        }

        public Builder requires(MachinePart part, int minimum) {
            if (minimum < 0) throw new IllegalArgumentException("Minimum count cannot be negative");
            minimumCounts.put(Objects.requireNonNull(part), minimum);
            allowedParts.add(part);
            return this;
        }

        public Builder allowsAtMost(MachinePart part, int maximum) {
            if (maximum < 0) throw new IllegalArgumentException("Maximum count cannot be negative");
            maximumCounts.put(Objects.requireNonNull(part), maximum);
            allowedParts.add(part);
            return this;
        }

        public Builder allows(MachinePart part) {
            allowedParts.add(Objects.requireNonNull(part));
            return this;
        }

        public Builder requiresCasing(String casingName, int count) {
            if (casingName == null || casingName.isBlank() || count < 1) {
                throw new IllegalArgumentException("A casing name and positive count are required");
            }
            requiredCasing = casingName;
            requiredCasingCount = count;
            requires(MachinePart.CASING, count);
            return this;
        }

        public Builder requiresAbilities(MachineAbility... abilities) {
            requiredAbilities.addAll(List.of(abilities));
            return this;
        }

        public Builder tierRange(int minimum, int maximum) {
            if (minimum < 0 || maximum < minimum) throw new IllegalArgumentException("Invalid tier range");
            minimumTier = minimum;
            maximumTier = maximum;
            return this;
        }

        public Builder maximumParts(int maximum) {
            if (maximum < 0) throw new IllegalArgumentException("Maximum parts cannot be negative");
            maximumParts = maximum;
            return this;
        }

        public StructureDefinition build() { return new StructureDefinition(this); }
    }
}
