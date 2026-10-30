package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.crafting.modifier.Modifier;
import de.stevee.greggame.domain.crafting.modifier.ModifierStats;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.machine.module.Module;
import de.stevee.greggame.domain.machine.structure.FormationResult;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.machine.structure.MultiblockAssembly;
import de.stevee.greggame.domain.machine.structure.StructureDefinition;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.fluid.FluidTank;
import de.stevee.greggame.domain.fluid.Fluid;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

public class Machine extends Item {
    private final ArrayList<Module> modules = new ArrayList<>();
    private final ArrayList<Machine> ownedInstances = new ArrayList<>();
    @Getter
    private final int maxModules;
    private final Machine definition;
    private final long instanceNumber;
    private long maxUsage;
    private Energy.VF voltageTier;
    private volatile boolean formed = true;
    private int maxParallel = 1;
    private String description = "Industrial processing machine";
    private String requiredCircuit = "";
    private MultiblockAssembly assembly;
    private Item generatorFuel;
    private long generatorEuPerTick;
    private int generatorBurnTicks;
    private long energyStorageCapacity;
    private Energy.VF storageVoltageTier;
    private String operationUnlockKey;
    @Getter
    private final FluidTank fluidTank = new FluidTank(0);
    private MachineRole role = MachineRole.PRODUCTION;
    private MachineVariant variant = MachineVariant.SINGLE_BLOCK;
    private String family;
    private String customName = "";
    private Energy.VF maximumOperatingTier;
    private Energy.VF energyHatchTier;
    private boolean overclockingEnabled;
    private Fluid generatorFuelFluid;
    private long generatorFluidConsumption;
    private boolean heatingCoilCapable;
    private HeatingCoil heatingCoil;

    public Machine(String name) { this(name, Energy.VF.ULV.getVoltage(), 4); }
    public Machine(String name, long maxUsage) { this(name, maxUsage, 4); }
    public Machine(String name, long maxUsage, int maxModules) {
        this(name, maxUsage, maxModules, true);
    }

    private Machine(String name, long maxUsage, int maxModules, boolean canonical) {
        super(name, name, false, 0, canonical);
        this.maxUsage = Math.max(0, maxUsage);
        this.voltageTier = Energy.VF.forVoltage(maxUsage);
        this.maximumOperatingTier = this.voltageTier;
        this.maxModules = Math.max(0, maxModules);
        this.definition = this;
        this.instanceNumber = 0;
        if (canonical) MachineRegistry.register(this);
        family = name;
    }

    private Machine(Machine template, long instanceNumber) {
        super(template.id() + ".instance." + instanceNumber,
                template.displayName() + " #" + instanceNumber, false, 0, false, false);
        this.definition = template.definition;
        this.instanceNumber = instanceNumber;
        this.maxModules = template.maxModules;
        this.maxUsage = template.maxUsage;
        this.voltageTier = template.voltageTier;
        this.maximumOperatingTier = template.maximumOperatingTier;
        this.energyHatchTier = template.energyHatchTier;
        this.overclockingEnabled = template.overclockingEnabled;
        this.maxParallel = template.maxParallel;
        this.description = template.description;
        this.requiredCircuit = template.requiredCircuit;
        this.generatorFuel = template.generatorFuel;
        this.generatorEuPerTick = template.generatorEuPerTick;
        this.generatorBurnTicks = template.generatorBurnTicks;
        this.energyStorageCapacity = template.energyStorageCapacity;
        this.storageVoltageTier = template.storageVoltageTier;
        this.operationUnlockKey = template.operationUnlockKey;
        this.role = template.role;
        this.variant = template.variant;
        this.family = template.family;
        this.generatorFuelFluid = template.generatorFuelFluid;
        this.generatorFluidConsumption = template.generatorFluidConsumption;
        this.heatingCoilCapable = template.heatingCoilCapable;
        this.heatingCoil = template.heatingCoil;
        this.modules.addAll(template.modules);
        this.quantity = 1;
        this.fluidTank.setCapacity(template.fluidTank.capacity());
        this.fluidTank.restore(template.fluidTank.snapshot());
        if (template.assembly != null) {
            this.assembly = new MultiblockAssembly(this, template.assembly.getDefinition(),
                    template.assembly.getTier());
            this.assembly.setEnergyHatchTier(template.assembly.getEnergyHatchTier());
            this.assembly.setCasing(template.assembly.getCasingName(), template.assembly.getCasingCount());
            template.assembly.getParts().forEach((part, count) -> {
                if (part != MachinePart.CASING) this.assembly.setPartCount(part, count);
            });
            this.formed = this.assembly.validateAndForm().formed();
        } else {
            this.formed = template.formed;
        }
    }

    public Machine getDefinition() {
        synchronized (GameStateLock.LOCK) { return definition; }
    }

    public boolean isInstance() {
        synchronized (GameStateLock.LOCK) { return definition != this; }
    }

    public long getInstanceNumber() {
        synchronized (GameStateLock.LOCK) { return instanceNumber; }
    }

    public String getCustomName() {
        synchronized (GameStateLock.LOCK) { return customName; }
    }

    public void setCustomName(String customName) {
        String normalized = customName == null ? "" : customName.trim();
        if (normalized.length() > 48 || normalized.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Machine name must be at most 48 characters");
        }
        synchronized (GameStateLock.LOCK) {
            if (definition == this) throw new IllegalStateException("Machine definitions cannot be renamed");
            this.customName = normalized;
            super.setDisplayName(normalized.isEmpty()
                    ? definition.displayName() + " #" + instanceNumber : normalized);
        }
    }

    public List<Machine> getOwnedInstances() {
        synchronized (GameStateLock.LOCK) {
            if (definition != this) return List.of(this);
            reconcileOwnedInstances();
            return List.copyOf(ownedInstances);
        }
    }

    public Machine getOwnedInstance(long instanceNumber) {
        synchronized (GameStateLock.LOCK) {
            if (definition != this) return this.instanceNumber == instanceNumber ? this : null;
            reconcileOwnedInstances();
            return ownedInstances.stream()
                    .filter(instance -> instance.instanceNumber == instanceNumber)
                    .findFirst().orElse(null);
        }
    }

    private void reconcileOwnedInstances() {
        int ownedCount = Math.max(0, quantity);
        while (ownedInstances.size() < ownedCount) {
            ownedInstances.add(new Machine(this, ownedInstances.size() + 1L));
        }
        while (ownedInstances.size() > ownedCount) {
            ownedInstances.removeLast();
        }
    }

    @Override
    public void addQuantity(int amount) {
        synchronized (GameStateLock.LOCK) {
            super.addQuantity(amount);
            if (definition == this) reconcileOwnedInstances();
        }
    }

    @Override
    public void subQuantity(int amount) {
        synchronized (GameStateLock.LOCK) {
            super.subQuantity(amount);
            if (definition == this) reconcileOwnedInstances();
        }
    }

    @Override
    public void restoreQuantity(int amount) {
        synchronized (GameStateLock.LOCK) {
            super.restoreQuantity(amount);
            if (definition == this) reconcileOwnedInstances();
        }
    }

    @Override
    public void commitInput(int amount) {
        synchronized (GameStateLock.LOCK) {
            super.commitInput(amount);
            if (definition == this) reconcileOwnedInstances();
        }
    }

    @Override
    public void commitOutput(int amount) {
        synchronized (GameStateLock.LOCK) {
            super.commitOutput(amount);
            if (definition == this) reconcileOwnedInstances();
        }
    }

    public boolean isAvailable() {
        synchronized (GameStateLock.LOCK) {
            boolean stillOwned = definition == this
                    || definition.getOwnedInstance(instanceNumber) == this;
            return stillOwned && quantity > 0 && (assembly == null || formed);
        }
    }
    public boolean isMultiblock() {
        synchronized (GameStateLock.LOCK) { return assembly != null; }
    }
    public Machine supportsHeatingCoils() {
        synchronized (GameStateLock.LOCK) {
            if (assembly == null) throw new IllegalStateException("Heating coils require a multiblock machine");
            heatingCoilCapable = true;
            return this;
        }
    }
    public boolean hasHeatingCoils() {
        synchronized (GameStateLock.LOCK) { return heatingCoilCapable; }
    }
    public HeatingCoil getHeatingCoil() {
        synchronized (GameStateLock.LOCK) { return heatingCoil; }
    }
    public int getHeatingCoilTemperature() {
        synchronized (GameStateLock.LOCK) {
            if (heatingCoil == null) return 0;
            int machineTierAboveMv = Math.max(0, getEnergyHatchTier().ordinal() - Energy.VF.MV.ordinal());
            return heatingCoil.temperature() + 100 * machineTierAboveMv;
        }
    }
    public void restoreHeatingCoil(HeatingCoil coil) {
        synchronized (GameStateLock.LOCK) {
            if (!heatingCoilCapable && coil != null) {
                throw new IllegalStateException("Machine does not support heating coils");
            }
            heatingCoil = coil;
        }
    }

    public FormationResult validateAssembly() {
        synchronized (GameStateLock.LOCK) {
            if (assembly == null) return new FormationResult(true, List.of(), java.util.Set.of());
            boolean wasFormed = formed;
            FormationResult result = assembly.validateAndForm();
            if (!wasFormed && result.formed()) {
                QuestService.getInstance().recordMultiblockFormed(definition.name);
            }
            return result;
        }
    }
    public Machine defineMultiblock(StructureDefinition definition, int tier) {
        synchronized (GameStateLock.LOCK) {
            if (assembly != null) throw new IllegalStateException("Machine already has a structure definition");
            formed = false;
            variant = MachineVariant.MULTIBLOCK;
            energyHatchTier = Energy.VF.values()[Math.min(tier, Energy.VF.values().length - 1)];
            assembly = new MultiblockAssembly(this, definition, tier);
            formed = false;
            assembly.validateAndForm();
            return this;
        }
    }
    public void setFormed(boolean formed) {
        synchronized (GameStateLock.LOCK) { this.formed = formed; }
    }
    public boolean isFormed() {
        synchronized (GameStateLock.LOCK) { return formed; }
    }
    public Energy.VF getVoltageTier() {
        synchronized (GameStateLock.LOCK) { return voltageTier; }
    }
    public Energy.VF getEffectiveVoltageTier() {
        synchronized (GameStateLock.LOCK) {
            Energy.VF configured = isMultiblock() && energyHatchTier != null
                    ? energyHatchTier : voltageTier;
            return configured.ordinal() > maximumOperatingTier.ordinal()
                    ? maximumOperatingTier : configured;
        }
    }
    public Machine setMaximumOperatingTier(Energy.VF tier) {
        synchronized (GameStateLock.LOCK) {
            maximumOperatingTier = java.util.Objects.requireNonNull(tier);
            return this;
        }
    }
    public Energy.VF getMaximumOperatingTier() {
        synchronized (GameStateLock.LOCK) { return maximumOperatingTier; }
    }
    public Machine setOverclockingEnabled(boolean enabled) {
        synchronized (GameStateLock.LOCK) {
            overclockingEnabled = enabled;
            return this;
        }
    }
    public boolean isOverclockingEnabled() {
        synchronized (GameStateLock.LOCK) { return overclockingEnabled; }
    }
    public Energy.VF getEnergyHatchTier() {
        synchronized (GameStateLock.LOCK) {
            return energyHatchTier == null ? getEffectiveVoltageTier() : energyHatchTier;
        }
    }
    public Machine setEnergyHatchTier(Energy.VF tier) {
        synchronized (GameStateLock.LOCK) {
            if (assembly == null) throw new IllegalStateException("Machine is not a multiblock");
            java.util.Objects.requireNonNull(tier);
            if (tier.ordinal() > maximumOperatingTier.ordinal()) {
                throw new IllegalArgumentException("Energy hatch tier exceeds the machine operating limit");
            }
            energyHatchTier = tier;
            assembly.setEnergyHatchTier(tier.ordinal());
            return this;
        }
    }
    public long getMaxPowerPerTick(Energy.VF packetTier) {
        synchronized (GameStateLock.LOCK) {
            if (assembly == null) return Energy.getMaxDrawPerTick(packetTier);
            int hatches = assembly.getParts().getOrDefault(MachinePart.ENERGY_INPUT, 0);
            long hatchBudget;
            try {
                hatchBudget = Math.multiplyExact(
                        Math.multiplyExact((energyHatchTier == null ? voltageTier : energyHatchTier)
                                .getVoltage(), 2L), hatches);
            } catch (ArithmeticException exception) {
                hatchBudget = Long.MAX_VALUE;
            }
            return Math.min(hatchBudget, Energy.getMaxDrawPerTick(packetTier));
        }
    }
    public MachineRole getRole() {
        synchronized (GameStateLock.LOCK) { return role; }
    }
    public MachineVariant getVariant() {
        synchronized (GameStateLock.LOCK) { return variant; }
    }
    public String getFamily() {
        synchronized (GameStateLock.LOCK) { return family; }
    }
    public boolean canPerformFamilyOf(Machine required) {
        synchronized (GameStateLock.LOCK) {
            return required != null && role == MachineRole.PRODUCTION
                    && required.role == MachineRole.PRODUCTION
                    && family.equals(required.family)
                    && getEffectiveVoltageTier().ordinal() >= required.getEffectiveVoltageTier().ordinal();
        }
    }
    public Machine setFamily(String family, MachineVariant variant) {
        synchronized (GameStateLock.LOCK) {
            if (family == null || family.isBlank()) throw new IllegalArgumentException("Machine family is required");
            this.family = family;
            this.variant = java.util.Objects.requireNonNull(variant);
            return this;
        }
    }
    public Machine setRole(MachineRole role) {
        synchronized (GameStateLock.LOCK) {
            this.role = java.util.Objects.requireNonNull(role);
            return this;
        }
    }
    public Machine setVoltageTier(Energy.VF voltageTier) {
        synchronized (GameStateLock.LOCK) {
            this.voltageTier = java.util.Objects.requireNonNull(voltageTier);
            this.maxUsage = voltageTier.getVoltage();
            if (maximumOperatingTier.ordinal() < voltageTier.ordinal()) maximumOperatingTier = voltageTier;
            if (assembly != null) assembly.setTier(voltageTier.ordinal());
            return this;
        }
    }
    public int getMaxParallel() {
        synchronized (GameStateLock.LOCK) { return maxParallel; }
    }
    public Machine setDescription(String description) {
        synchronized (GameStateLock.LOCK) {
            this.description = java.util.Objects.requireNonNull(description);
            return this;
        }
    }
    public Machine setRequiredCircuit(String requiredCircuit) {
        synchronized (GameStateLock.LOCK) {
            this.requiredCircuit = java.util.Objects.requireNonNull(requiredCircuit);
            return this;
        }
    }
    public String getDescription() {
        synchronized (GameStateLock.LOCK) { return description; }
    }
    public String getRequiredCircuit() {
        synchronized (GameStateLock.LOCK) { return requiredCircuit; }
    }
    public String getOperationUnlockKey() {
        synchronized (GameStateLock.LOCK) { return operationUnlockKey; }
    }
    public Machine setOperationUnlockKey(String operationUnlockKey) {
        synchronized (GameStateLock.LOCK) {
            if (operationUnlockKey == null || operationUnlockKey.isBlank()) {
                throw new IllegalArgumentException("Operation unlock key is required");
            }
            this.operationUnlockKey = operationUnlockKey;
            return this;
        }
    }
    public MultiblockAssembly getAssembly() {
        synchronized (GameStateLock.LOCK) { return assembly; }
    }
    public Machine setMaxParallel(int maxParallel) {
        synchronized (GameStateLock.LOCK) {
            if (maxParallel < 1) throw new IllegalArgumentException("Maximum parallel must be positive");
            this.maxParallel = maxParallel;
            return this;
        }
    }
    public Machine setPartCount(MachinePart part, int count) {
        synchronized (GameStateLock.LOCK) {
            if (assembly == null) throw new IllegalStateException("Machine is not a multiblock");
            assembly.setPartCount(part, count);
            return this;
        }
    }
    public Machine setCasing(String casingName, int count) {
        synchronized (GameStateLock.LOCK) {
            if (assembly == null) throw new IllegalStateException("Machine is not a multiblock");
            assembly.setCasing(casingName, count);
            return this;
        }
    }
    public String getName() { return name; }
    public Integer getCount() {
        synchronized (GameStateLock.LOCK) { return quantity; }
    }
    public Machine setCount(int count) {
        synchronized (GameStateLock.LOCK) {
            restoreQuantity(Math.max(0, count));
            if (energyStorageCapacity > 0) Energy.refreshStorageCapacity();
            return this;
        }
    }
    public long getMaxUsage() {
        synchronized (GameStateLock.LOCK) { return maxUsage; }
    }

    public Machine setGeneratorFluid(Fluid fuel, long milliBuckets, long euPerTick, int burnTicks) {
        synchronized (GameStateLock.LOCK) {
            if (fuel == null || milliBuckets < 1 || euPerTick < 1 || burnTicks < 1) {
                throw new IllegalArgumentException("Generator fluid, consumption, output, and burn duration must be positive");
            }
            setFluidCapacity(Math.max(fluidTank.capacity(), milliBuckets));
            generatorFuel = null;
            generatorFuelFluid = fuel;
            generatorFluidConsumption = milliBuckets;
            generatorEuPerTick = euPerTick;
            generatorBurnTicks = burnTicks;
            role = MachineRole.GENERATOR;
            setCapacity(1);
            return this;
        }
    }
    public boolean isGenerator() {
        synchronized (GameStateLock.LOCK) { return generatorFuel != null || generatorFuelFluid != null; }
    }
    public Item getGeneratorFuel() { synchronized (GameStateLock.LOCK) { return generatorFuel; } }
    public Fluid getGeneratorFuelFluid() { synchronized (GameStateLock.LOCK) { return generatorFuelFluid; } }
    public long getGeneratorFluidConsumption() { synchronized (GameStateLock.LOCK) { return generatorFluidConsumption; } }
    public long getGeneratorEuPerTick() { synchronized (GameStateLock.LOCK) { return generatorEuPerTick; } }
    public long getMaximumGenerationPerTick() {
        synchronized (GameStateLock.LOCK) {
            if (!isGenerator()) return 0;
            if (assembly == null) return generatorEuPerTick;
            int dynamos = assembly.getParts().getOrDefault(MachinePart.DYNAMO_OUTPUT, 0);
            try {
                long amps = Math.multiplyExact(energyHatchTier.getVoltage(), 2L);
                return Math.min(generatorEuPerTick, Math.multiplyExact(amps, dynamos));
            } catch (ArithmeticException exception) {
                return Long.MAX_VALUE;
            }
        }
    }
    public int getGeneratorBurnTicks() { synchronized (GameStateLock.LOCK) { return generatorBurnTicks; } }
    public Machine setEnergyStorage(long storageCapacity, Energy.VF tier) {
        synchronized (GameStateLock.LOCK) {
            if (storageCapacity < 1 || tier == null) {
                throw new IllegalArgumentException("Storage capacity and voltage tier must be positive");
            }
            energyStorageCapacity = storageCapacity;
            storageVoltageTier = tier;
            role = MachineRole.ENERGY_STORAGE;
            variant = MachineVariant.INFRASTRUCTURE;
            setCapacity(1);
            return this;
        }
    }
    public boolean isEnergyStorage() {
        synchronized (GameStateLock.LOCK) { return energyStorageCapacity > 0; }
    }

    public Machine setFluidCapacity(long capacityMilliBuckets) {
        fluidTank.setCapacity(capacityMilliBuckets);
        return this;
    }
    public long getEnergyStorageCapacity() {
        synchronized (GameStateLock.LOCK) { return energyStorageCapacity; }
    }
    public Energy.VF getStorageVoltageTier() {
        synchronized (GameStateLock.LOCK) { return storageVoltageTier == null ? Energy.VF.ULV : storageVoltageTier; }
    }

    public List<Module> getModules() {
        synchronized (GameStateLock.LOCK) { return List.copyOf(modules); }
    }

    public Machine addModule(Module module) {
        synchronized (GameStateLock.LOCK) {
            if (module != null && modules.size() < maxModules) modules.add(module);
            return this;
        }
    }
    public void removeModule(Module module) {
        synchronized (GameStateLock.LOCK) { modules.remove(module); }
    }
    public void clearModules() {
        synchronized (GameStateLock.LOCK) { modules.clear(); }
    }

    /** One authoritative modifier calculation used by every recipe calculation. */
    public ModifierStats getModifierStats() {
        synchronized (GameStateLock.LOCK) {
            ModifierStats stats = new ModifierStats();
            for (Module module : modules) {
                for (Modifier modifier : module.getModifiers()) {
                    modifier.modify(stats);
                }
            }
            return stats;
        }
    }

    public double getSpeedModifier() { return getModifierStats().getSpeedMultiplier(); }
    public double getEnergyModifier() { return getModifierStats().getEnergyMultiplier(); }
    public double getEnergyConstants() { return getModifierStats().getEnergyConstant(); }
    public double getInputModifier() { return getModifierStats().getInputMultiplier(); }

    public List<Modifier> getAllModifiers() {
        synchronized (GameStateLock.LOCK) {
            List<Modifier> result = new ArrayList<>();
            for (Module module : modules) result.addAll(List.of(module.getModifiers()));
            return result;
        }
    }
}
