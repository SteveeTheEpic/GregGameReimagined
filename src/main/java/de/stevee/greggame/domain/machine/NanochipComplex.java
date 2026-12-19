package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.Fluids;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.NanochipModule.Packet;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.state.GameStateLock;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

/** A controller owns its module slots, colored vacuum buses, and rolling calibration. */
public final class NanochipComplex {
    public static final int SLOTS = 12;
    public static final List<NanochipModule> PRIMITIVE_LINE = List.of(NanochipModule.BOARD, NanochipModule.PART,
            NanochipModule.ETCH, NanochipModule.CUT, NanochipModule.TRACE, NanochipModule.SPLITTER, NanochipModule.MATRIX);
    private static final int CHANNEL_CAPACITY = 16_384;
    private static final int CALIBRATION_BATCH = 1_000;
    private static final int CALIBRATION_LIMIT = 100_000;
    private static final int MODULE_BUFFER_TICKS = 400;
    private static final int POWER_SETTLE_TICKS = 20;
    public static final List<String> COLORS = List.of("White", "Orange", "Magenta", "Light blue", "Yellow",
            "Lime", "Pink", "Gray", "Light gray", "Cyan", "Purple", "Blue", "Brown", "Green", "Red", "Black");
    private static final List<WaterGrade> WATER_GRADES = List.of(
            new WaterGrade(Fluids.PURIFIED_WATER_3, 1000, .8, 1, 1),
            new WaterGrade(Fluids.PURIFIED_WATER_4, 800, .6, 1, 1),
            new WaterGrade(Fluids.PURIFIED_WATER_5, 800, 1, .9, 1),
            new WaterGrade(Fluids.PURIFIED_WATER_6, 600, 1, .7, 1),
            new WaterGrade(Fluids.PURIFIED_WATER_7, 600, 1, 1, .9),
            new WaterGrade(Fluids.PURIFIED_WATER_8, 400, 1, 1, .7));

    private final Machine machine;
    private static long inventoryRevision;
    private final Slot[] modules = new Slot[SLOTS];
    private final Map<Line, Integer> packets = new LinkedHashMap<>();
    private final ArrayDeque<int[]> history = new ArrayDeque<>();
    private int[] currentBatch = new int[Family.values().length];
    private int recentCount;
    private Tier target = Tier.ULV;
    private int matrixShare = 25;
    private boolean running;

    NanochipComplex(Machine machine) { this.machine = machine; }

    public enum Command { INSTALL, REMOVE, INPUT, OUTPUT, FILTER, REMOVE_RULE, UPGRADE_MATRIX,
        TOGGLE_SLOT, TOGGLE_ALL, POWER, CIRCUIT }

    public static void tickAll() {
        for (Machine controller : Machines.NANOCHIP_ASSEMBLY_COMPLEX.getOwnedInstances()) controller.nanochip().tick();
    }

    public void command(Command command, String argument, int number) {
        synchronized (GameStateLock.LOCK) {
            if (MachineRegistry.instanceById(machine.id()) != machine) {
                throw new IllegalStateException("The Nanochip Assembly Complex is no longer owned.");
            }
            switch (command) {
                case TOGGLE_ALL -> running = checked(number, 0, 1) == 1;
                case POWER -> {
                    requireIdle();
                    matrixShare = checked(number, 1, 99);
                }
                case CIRCUIT -> {
                    requireIdle();
                    target = Tier.valueOf(argument);
                    for (Slot slot : modules) if (slot != null) slot.progress = 0;
                }
                case INSTALL -> install(checked(number, 0, SLOTS - 1), NanochipModule.valueOf(argument));
                case REMOVE -> remove(checked(number, 0, SLOTS - 1));
                case INPUT, OUTPUT, FILTER, REMOVE_RULE, UPGRADE_MATRIX, TOGGLE_SLOT -> configureSlot(command, argument, number);
            }
        }
    }

    private void requireIdle() {
        if (running && Arrays.stream(modules).anyMatch(slot -> slot != null && slot.progress > 0 && slot.enabled)) {
            throw new IllegalStateException("Pause the complex before changing a running program or its power split.");
        }
    }

    private void install(int number, NanochipModule type) {
        if (modules[number] != null) throw new IllegalStateException("That module slot is occupied.");
        Item part = Items.NANOCHIP_MODULES.get(type);
        if (part.getAvailableQuantity() == 0) throw new IllegalStateException("Craft a " + part.displayName() + " first.");
        part.subQuantity(1);
        inventoryRevision++;
        modules[number] = new Slot(type);
    }

    private void remove(int number) {
        Slot slot = modules[number];
        if (slot == null) return;
        Item part = Items.NANOCHIP_MODULES.get(slot.type);
        if (part.getAvailableOutputCapacity() == 0) throw new IllegalStateException("No inventory space for the module.");
        var progression = Progression.getInstance();
        var upgrades = new ArrayList<Item>();
        for (int tier = Tier.UEV.ordinal() + 1; tier <= slot.matrixTier.ordinal(); tier++) {
            Item casing = progression.casing(Tier.values()[tier]);
            if (casing.getAvailableOutputCapacity() < 8) throw new IllegalStateException("No inventory space for " + casing.displayName());
            upgrades.add(casing);
        }
        upgrades.forEach(casing -> casing.addQuantity(8));
        part.addQuantity(1);
        inventoryRevision++;
        modules[number] = null;
    }

    private void configureSlot(Command command, String value, int number) {
        Slot slot = modules[checked(number, 0, SLOTS - 1)];
        if (slot == null) throw new IllegalStateException("Install a module first.");
        switch (command) {
            case INPUT -> slot.input = checked(Integer.parseInt(value), 0, COLORS.size() - 1);
            case OUTPUT -> {
                slot.output = checked(Integer.parseInt(value), 0, COLORS.size() - 1);
                if (slot.type == NanochipModule.SPLITTER) slot.routes.put(slot.filter, slot.output);
            }
            case FILTER -> {
                if (slot.type != NanochipModule.SPLITTER) throw new IllegalArgumentException("Only the splitter filters packets.");
                slot.filter = Packet.valueOf(value);
                slot.output = slot.routes.getOrDefault(slot.filter, slot.type.outputChannel());
            }
            case REMOVE_RULE -> {
                if (slot.type != NanochipModule.SPLITTER) throw new IllegalArgumentException("Only the splitter has rules.");
                slot.routes.remove(slot.filter);
            }
            case UPGRADE_MATRIX -> upgradeMatrix(slot);
            case TOGGLE_SLOT -> { slot.enabled = Boolean.parseBoolean(value); return; }
            default -> throw new IllegalArgumentException("Unknown module setting.");
        }
        slot.progress = 0;
    }

    private void upgradeMatrix(Slot slot) {
        if (slot.type != NanochipModule.MATRIX || slot.matrixTier == Tier.MAX) {
            throw new IllegalStateException("No Assembly Matrix casing upgrade is available.");
        }
        Tier tier = Tier.values()[slot.matrixTier.ordinal() + 1];
        var casing = Progression.getInstance().casing(tier);
        if (casing.getAvailableQuantity() < 8) throw new IllegalStateException("Requires 8 × " + casing.displayName());
        casing.subQuantity(8);
        inventoryRevision++;
        slot.matrixTier = tier;
    }

    void tick() {
        synchronized (GameStateLock.LOCK) {
            if (!running || !machine.isAvailable()) return;
            var hatch = machine.getEffectiveVoltageTier();
            if (hatch.ordinal() < target.getVoltage().ordinal() || !Energy.supportsVoltage(hatch)) return;
            long power = machine.getMaxPowerPerTick(hatch);
            long matrixPower = power / 100 * matrixShare + power % 100 * matrixShare / 100;
            int matrixCount = 0;
            int processingCount = 0;
            for (Slot slot : modules) {
                if (slot == null || !slot.enabled || slot.type == NanochipModule.SPLITTER) continue;
                if (slot.type == NanochipModule.MATRIX) matrixCount++;
                else processingCount++;
            }
            Calibration calibration = calibration();
            for (Slot slot : modules) {
                if (slot == null || !slot.enabled) continue;
                if (slot.type == NanochipModule.SPLITTER) {
                    movePacket(slot);
                    continue;
                }
                long allocation = slot.type == NanochipModule.MATRIX
                        ? matrixPower / matrixCount : (power - matrixPower) / processingCount;
                runSlot(slot, hatch, allocation, calibration);
            }
        }
    }

    private void runSlot(Slot slot, Energy.VF hatch, long allocation, Calibration calibration) {
        if (slot.lastAllocation != allocation) {
            if (allocation > slot.lastAllocation) slot.settle = POWER_SETTLE_TICKS;
            slot.lastAllocation = allocation;
            slot.buffer = Math.min(slot.buffer, allocation * MODULE_BUFFER_TICKS);
        }
        if (!canProcess(slot)) return;
        WaterBlend water = slot.type == NanochipModule.OPTICAL ? opticalWater(calibration) : null;
        if (slot.type == NanochipModule.OPTICAL && water == null) return;
        long draw = Math.min(allocation, allocation * MODULE_BUFFER_TICKS - slot.buffer);
        draw = Math.min(draw, Energy.getStored());
        if (draw > 0 && Energy.consumeForProcess(draw, hatch, 1, machine)) slot.buffer += draw;
        if (slot.settle > 0) {
            slot.settle--;
            return;
        }
        long work = water == null ? workPerTick(calibration) : Math.round(workPerTick(calibration) * water.energy());
        int duration = duration(slot, calibration, water);
        if (slot.buffer < work) return;
        slot.buffer -= work;
        if (++slot.progress < duration) return;
        if (water != null) {
            machine.getFluidTank().drain(water.first().fluid(), water.firstVolume());
            machine.getFluidTank().drain(water.second().fluid(), water.secondVolume());
        }
        slot.progress = 0;
        complete(slot, calibration);
        slot.batches++;
    }

    private boolean canProcess(Slot slot) {
        if (slot.type == NanochipModule.MATRIX) {
            return target.ordinal() <= slot.matrixTier.ordinal()
                    && requiredPackets().stream().allMatch(packet -> available(slot.input, packet) >= batchSize())
                    && hasMatrixStock()
                    && circuit().getAvailableOutputCapacity() >= batchSize();
        }
        Packet input = slot.type.input();
        return (input == null ? raw(slot.type).getAvailableQuantity() >= rawCount() : available(slot.input, input) >= batchSize())
                && available(slot.output, slot.type.output()) <= CHANNEL_CAPACITY - batchSize();
    }

    private void complete(Slot slot, Calibration calibration) {
        int count = batchSize();
        if (slot.type == NanochipModule.MATRIX) {
            requiredPackets().forEach(packet -> change(slot.input, packet, -count));
            consumeMatrixStock();
            int output = count;
            if (calibration.family() == Family.PRIMITIVE && calibration.level() >= 2
                    && roll(slot, 71) < (calibration.level() == 3 ? 10 : 5)) output *= 2;
            output = Math.min(circuit().getAvailableOutputCapacity(), output);
            circuit().addQuantity(output);
            inventoryRevision++;
            record(family(), output);
            QuestService.getInstance().recordNanochipOutput(machine, circuit(), output);
        } else {
            Packet input = slot.type.input();
            if (input == null) {
                raw(slot.type).subQuantity(rawCount());
                inventoryRevision++;
            } else {
                change(slot.input, input, -count);
            }
            int output = calibration.level() == 3 && family() == calibration.family()
                    && (slot.type == NanochipModule.BIO || slot.type == NanochipModule.WRAP)
                    ? count + count / 4 : count;
            change(slot.output, slot.type.output(), Math.min(output, CHANNEL_CAPACITY - available(slot.output, slot.type.output())));
        }
    }

    private static int roll(Slot slot, int salt) {
        return Math.floorMod(Long.hashCode(slot.batches * 0x9e3779b97f4a7c15L + salt), 100);
    }

    private int duration(Slot slot, Calibration calibration, WaterBlend water) {
        if (slot.type == NanochipModule.MATRIX && family() == Family.PRIMITIVE
                && calibration.family() == Family.PRIMITIVE && calibration.level() >= 1 && roll(slot, 17) < 10) return 10;
        int ticks = (slot.type == NanochipModule.MATRIX ? 65 : 30) * calibration.speedPercent() / 100;
        return water == null ? ticks : Math.max(1, (int) Math.round(ticks * water.duration()));
    }

    private void movePacket(Slot slot) {
        slot.routes.forEach((packet, channel) -> {
            if (slot.input == channel) return;
            int amount = Math.min(batchSize(), Math.min(available(slot.input, packet),
                    CHANNEL_CAPACITY - available(channel, packet)));
            if (amount == 0) return;
            change(slot.input, packet, -amount);
            change(channel, packet, amount);
        });
    }

    private int batchSize() { return Math.max(16, 64 - 3 * target.ordinal()); }
    private int rawCount() { return 2 + target.ordinal(); }
    private Item circuit() { return Progression.getInstance().circuit(target); }

    private boolean hasMatrixStock() {
        return hasMatrixIngots()
                || Items.FOUNDRY_STOCK.getAvailableQuantity() >= target.bulkFoundryStockPerBatch();
    }

    private void consumeMatrixStock() {
        if (target.bulkFoundryStockPerBatch() == 0) return;
        if (hasMatrixIngots()) {
            Items.IRON_INGOT.subQuantity(target.bulkIronPerBatch());
            Items.COPPER_INGOT.subQuantity(target.bulkCopperPerBatch());
        } else {
            Items.FOUNDRY_STOCK.subQuantity(target.bulkFoundryStockPerBatch());
        }
    }

    private boolean hasMatrixIngots() {
        return Items.IRON_INGOT.getAvailableQuantity() >= target.bulkIronPerBatch()
                && Items.COPPER_INGOT.getAvailableQuantity() >= target.bulkCopperPerBatch();
    }

    private Item raw(NanochipModule type) {
        return switch (type) {
            case BOARD -> target.ordinal() < Tier.IV.ordinal() ? Items.PrintedCircuitBoard : Progression.getInstance().casing(target);
            case PART -> target.ordinal() < Tier.UV.ordinal() ? Items.SolderingAlloy : Items.AdvancedComponent;
            case TRACE -> Items.COPPER_WIRE;
            case STRAND -> Items.NAQUADAH_ALLOY_WIRE;
            default -> throw new IllegalStateException("This module has no material feed.");
        };
    }

    private List<Packet> requiredPackets() {
        return switch (family()) {
            case PRIMITIVE -> List.of(Packet.DIE, Packet.PART, Packet.TRACE);
            case CRYSTAL -> List.of(Packet.ENCASED, Packet.PART, Packet.TRACE);
            case WETWARE -> List.of(Packet.ENCASED, Packet.PART, Packet.STRAND);
            case BIO -> List.of(Packet.BIO, Packet.PART, Packet.STRAND);
            case OPTICAL -> List.of(Packet.OPTICAL, Packet.PART, Packet.STRAND);
            default -> List.of(Packet.OPTICAL, Packet.BIO, Packet.PART, Packet.STRAND);
        };
    }

    private int available(int channel, Packet packet) {
        return packets.getOrDefault(new Line(target, channel, packet), 0);
    }

    private void change(int channel, Packet packet, int amount) {
        Line line = new Line(target, channel, packet);
        int next = packets.getOrDefault(line, 0) + amount;
        if (next == 0) packets.remove(line);
        else packets.put(line, next);
    }

    private Family family() {
        return switch (target) {
            case ULV, LV, MV, HV, EV -> Family.PRIMITIVE;
            case IV, LUV -> Family.CRYSTAL;
            case ZPM -> Family.WETWARE;
            case UV -> Family.OPTICAL;
            case UHV -> Family.BIO;
            case UEV -> Family.EXOTIC;
            case UIV, UMV -> Family.COSMIC;
            case UXV, OpV -> Family.TEMPORAL;
            case MAX -> Family.SPECIAL;
        };
    }

    private void record(Family family, int units) {
        while (units > 0) {
            int moved = Math.min(units, CALIBRATION_BATCH - recentCount);
            currentBatch[family.ordinal()] += moved;
            recentCount += moved;
            units -= moved;
            if (recentCount == CALIBRATION_BATCH) {
                history.addLast(currentBatch);
                if (history.size() > CALIBRATION_LIMIT / CALIBRATION_BATCH) history.removeFirst();
                currentBatch = new int[Family.values().length];
                recentCount = 0;
            }
        }
    }

    private Calibration calibration() {
        int[] totals = new int[Family.values().length];
        for (int[] batch : history) for (int i = 0; i < totals.length; i++) totals[i] += batch[i];
        for (int level = 3; level > 0; level--) {
            for (Family family : Family.values()) {
                if (totals[family.ordinal()] >= family.thresholds[level - 1]) {
                    return new Calibration(family, level, totals[family.ordinal()]);
                }
            }
        }
        return new Calibration(null, 0, 0);
    }

    public List<String> overview() {
        synchronized (GameStateLock.LOCK) {
            Calibration calibration = calibration();
            return List.of(
                    machine.isFormed() ? running ? "Complex online" : "Complex paused" : "Form the complex first",
                    target.getVoltage() + " · " + circuit().displayName() + " ×" + batchSize(),
                    "Matrix / processors power " + matrixShare + "% / " + (100 - matrixShare) + "%",
                    "Calibration " + calibration.label() + " · " + (history.size() * CALIBRATION_BATCH + recentCount) + " recorded",
                    "Matrix needs " + requiredPackets(),
                    "Current program packets " + packets.entrySet().stream()
                            .filter(entry -> entry.getKey().tier == target).mapToInt(Map.Entry::getValue).sum());
        }
    }

    public List<ModuleView> slots() {
        synchronized (GameStateLock.LOCK) {
            var result = new ArrayList<ModuleView>(SLOTS);
            for (int number = 0; number < SLOTS; number++) {
                Slot slot = modules[number];
                if (slot == null) result.add(new ModuleView(number, null, 0, 0, "", false, "Empty", "", null));
                else result.add(new ModuleView(number, slot.type, slot.input, slot.output, slot.filter.name(), slot.enabled,
                        moduleStatus(slot), routing(slot), slot.type == NanochipModule.MATRIX ? slot.matrixTier : null));
            }
            return List.copyOf(result);
        }
    }

    private String routing(Slot slot) {
        return switch (slot.type) {
            case SPLITTER -> slot.routes.isEmpty() ? "No rules" : String.join(" · ", slot.routes.entrySet().stream()
                    .map(rule -> rule.getKey() + " → " + COLORS.get(rule.getValue())).toList());
            case MATRIX -> slot.matrixTier.getVoltage() + " casing ceiling · " + requiredPackets()
                    + (target.bulkFoundryStockPerBatch() == 0 ? "" : " · %,d iron and %,d copper ingots or %,d Foundry Stock per batch"
                    .formatted(target.bulkIronPerBatch(), target.bulkCopperPerBatch(), target.bulkFoundryStockPerBatch()));
            default -> (slot.type.input() == null ? raw(slot.type).displayName() + " ×" + rawCount()
                    : slot.type.input() + " ×" + batchSize()) + " → " + slot.type.output()
                    + (slot.type == NanochipModule.OPTICAL ? " · two purified water grades" : "");
        };
    }

    private String moduleStatus(Slot slot) {
        if (!slot.enabled || !running || !machine.isAvailable()) return "Paused";
        if (machine.getEffectiveVoltageTier().ordinal() < target.getVoltage().ordinal()) return "Hatch tier too low";
        if (!Energy.supportsVoltage(machine.getEffectiveVoltageTier())) return "Grid voltage too low";
        if (slot.type == NanochipModule.SPLITTER) return slot.routes.size() + " routing rules";
        if (slot.type == NanochipModule.MATRIX && slot.matrixTier.ordinal() < target.ordinal()) return "Matrix casings too low";
        if (slot.type == NanochipModule.MATRIX && !hasMatrixStock()) return "Waiting for bulk ingots or Iron-Copper Foundry Stock";
        if (slot.type == NanochipModule.OPTICAL && opticalWater(calibration()) == null) return "Requires two purified water grades";
        if (!canProcess(slot)) return "Waiting for inputs or output space";
        if (slot.settle > 0) return "Stabilizing power";
        if (slot.buffer < workPerTick(calibration())) return "Waiting for power";
        return "Cycle " + slot.progress + " ticks · %,d EU buffered".formatted(slot.buffer);
    }

    public boolean running() { synchronized (GameStateLock.LOCK) { return running; } }
    public int matrixShare() { synchronized (GameStateLock.LOCK) { return matrixShare; } }
    public static long inventoryRevision() { synchronized (GameStateLock.LOCK) { return inventoryRevision; } }

    public Telemetry telemetry() {
        synchronized (GameStateLock.LOCK) {
            if (!running || !machine.isAvailable()) return new Telemetry(0, 0);
            Calibration current = calibration();
            int active = 0;
            int highest = 0;
            for (Slot slot : modules) {
                if (slot == null || !slot.enabled || slot.progress == 0 || !canProcess(slot)) continue;
                WaterBlend water = slot.type == NanochipModule.OPTICAL ? opticalWater(current) : null;
                if (slot.type == NanochipModule.OPTICAL && water == null) continue;
                active++;
                highest = Math.max(highest, Math.min(99, 100 * slot.progress / duration(slot, current, water)));
            }
            return new Telemetry(active, highest);
        }
    }

    public record Telemetry(int active, int progress) {}

    private long workPerTick(Calibration calibration) {
        long demand = Math.max(Energy.VF.UEV.getVoltage() / 512, target.getVoltage().getVoltage() / 32);
        return demand * calibration.energyPercent() / 100;
    }

    private WaterBlend opticalWater(Calibration calibration) {
        if (machine.getAssembly().getParts().getOrDefault(MachinePart.FLUID_INPUT, 0) == 0) return null;
        var tank = machine.getFluidTank();
        int strength = calibration.family() == Family.OPTICAL && calibration.level() == 3 ? 2 : 1;
        for (int i = 0; i < WATER_GRADES.size(); i++) {
            WaterGrade first = WATER_GRADES.get(i);
            if (tank.available(first.fluid()) == 0) continue;
            for (int j = i + 1; j < WATER_GRADES.size(); j++) {
                WaterGrade second = WATER_GRADES.get(j);
                double multiplier = Math.pow(first.volumeMultiplier() * second.volumeMultiplier(), strength);
                long firstVolume = Math.round(first.amount() * multiplier);
                long secondVolume = Math.round(second.amount() * multiplier);
                if (tank.available(first.fluid()) >= firstVolume && tank.available(second.fluid()) >= secondVolume) {
                    return new WaterBlend(first, second, firstVolume, secondVolume,
                            Math.pow(first.duration() * second.duration(), strength),
                            Math.pow(first.energy() * second.energy(), strength));
                }
            }
        }
        return null;
    }

    private record WaterGrade(Fluid fluid, int amount, double volumeMultiplier, double duration, double energy) {}
    private record WaterBlend(WaterGrade first, WaterGrade second, long firstVolume, long secondVolume,
                              double duration, double energy) {}

    public List<String> vacuumLines() {
        synchronized (GameStateLock.LOCK) {
            return packets.entrySet().stream().map(entry -> {
                Line line = entry.getKey();
                return "%s · %s · %s ×%,d".formatted(
                        COLORS.get(line.channel()), line.tier().getVoltage(), line.packet(), entry.getValue());
            }).toList();
        }
    }

    public String encode() {
        synchronized (GameStateLock.LOCK) {
            if (!running && matrixShare == 25 && target == Tier.ULV && history.isEmpty() && recentCount == 0
                    && packets.isEmpty() && Arrays.stream(modules).allMatch(slot -> slot == null)) return "";
            StringJoiner slots = new StringJoiner(";");
            for (int index = 0; index < SLOTS; index++) {
                Slot slot = modules[index];
                if (slot != null) slots.add(String.join(",", Integer.toString(index), slot.type.name(),
                        Integer.toString(slot.input), Integer.toString(slot.output), slot.filter.name(),
                        slot.enabled ? "1" : "0", Integer.toString(slot.progress), Integer.toString(slot.settle),
                        Long.toString(slot.buffer), Long.toString(slot.lastAllocation), Long.toString(slot.batches), slot.matrixTier.name(),
                        String.join(":", slot.routes.entrySet().stream()
                                .map(rule -> rule.getKey().name() + "=" + rule.getValue()).toList())));
            }
            StringJoiner lines = new StringJoiner(";");
            packets.forEach((line, amount) -> lines.add(line.tier.name() + "," + line.channel + ","
                    + line.packet.name() + "," + amount));
            StringJoiner counts = new StringJoiner(";");
            for (int[] block : history) counts.add(joinCounts(block));
            counts.add(joinCounts(currentBatch));
            return String.join("|", target.name(), Integer.toString(matrixShare), running ? "1" : "0",
                    slots.toString(), lines.toString(), counts.toString());
        }
    }

    private static String joinCounts(int[] counts) {
        StringJoiner joiner = new StringJoiner(",");
        for (int count : counts) joiner.add(Integer.toString(count));
        return joiner.toString();
    }

    public static void validate(String value) {
        decode(null, value);
    }

    public void restore(String data) {
        synchronized (GameStateLock.LOCK) {
            var restored = decode(machine, data);
            System.arraycopy(restored.modules, 0, modules, 0, SLOTS);
            packets.clear();
            packets.putAll(restored.packets);
            history.clear();
            history.addAll(restored.history);
            currentBatch = restored.currentBatch;
            recentCount = restored.recentCount;
            target = restored.target;
            matrixShare = restored.matrixShare;
            running = restored.running;
        }
    }

    private static NanochipComplex decode(Machine machine, String value) {
        var decoded = new NanochipComplex(machine);
        if (value.isEmpty()) return decoded;
        if (value.length() > 170_000) throw new IllegalArgumentException("Nanochip data exceeds its limit.");
        String[] fields = value.split("\\|", -1);
        if (fields.length != 6) throw new IllegalArgumentException("Invalid nanochip data.");
        decoded.target = Tier.valueOf(fields[0]);
        decoded.matrixShare = checked(Integer.parseInt(fields[1]), 1, 99);
        decoded.running = readFlag(fields[2]);
        if (!fields[3].isEmpty()) {
            for (String row : fields[3].split(";")) {
                String[] parts = row.split(",", -1);
                if (parts.length != 13) throw new IllegalArgumentException("Invalid nanochip module.");
                int index = checked(Integer.parseInt(parts[0]), 0, SLOTS - 1);
                if (decoded.modules[index] != null) throw new IllegalArgumentException("Duplicate nanochip slot.");
                Slot slot = new Slot(NanochipModule.valueOf(parts[1]));
                slot.input = checked(Integer.parseInt(parts[2]), 0, COLORS.size() - 1);
                slot.output = checked(Integer.parseInt(parts[3]), 0, COLORS.size() - 1);
                slot.filter = Packet.valueOf(parts[4]);
                slot.enabled = readFlag(parts[5]);
                slot.progress = checked(Integer.parseInt(parts[6]), 0, 64);
                slot.settle = checked(Integer.parseInt(parts[7]), 0, POWER_SETTLE_TICKS);
                slot.buffer = Long.parseLong(parts[8]);
                slot.lastAllocation = Long.parseLong(parts[9]);
                slot.batches = Long.parseLong(parts[10]);
                slot.matrixTier = Tier.valueOf(parts[11]);
                if (slot.matrixTier.ordinal() < Tier.UEV.ordinal()
                        || slot.type != NanochipModule.MATRIX && slot.matrixTier != Tier.UEV) {
                    throw new IllegalArgumentException("Invalid Assembly Matrix casing tier.");
                }
                if (slot.lastAllocation < 0 || slot.lastAllocation > 2 * Energy.VF.MAX.getVoltage()
                        || slot.buffer < 0 || slot.buffer > slot.lastAllocation * MODULE_BUFFER_TICKS || slot.batches < 0) {
                    throw new IllegalArgumentException("Invalid nanochip power or cycle data.");
                }
                slot.routes.clear();
                if (!parts[12].isEmpty()) {
                    if (slot.type != NanochipModule.SPLITTER) throw new IllegalArgumentException("Unexpected vacuum rules.");
                    for (String rule : parts[12].split(":")) {
                        String[] route = rule.split("=", -1);
                        if (route.length != 2 || slot.routes.putIfAbsent(Packet.valueOf(route[0]),
                                checked(Integer.parseInt(route[1]), 0, COLORS.size() - 1)) != null) {
                            throw new IllegalArgumentException("Invalid vacuum rule.");
                        }
                    }
                }
                decoded.modules[index] = slot;
            }
        }
        if (!fields[4].isEmpty()) {
            for (String row : fields[4].split(";")) {
                String[] parts = row.split(",", -1);
                if (parts.length != 4) throw new IllegalArgumentException("Invalid nanochip packet.");
                var line = new Line(Tier.valueOf(parts[0]), checked(Integer.parseInt(parts[1]), 0, COLORS.size() - 1),
                        Packet.valueOf(parts[2]));
                if (decoded.packets.putIfAbsent(line, checked(Integer.parseInt(parts[3]), 1, CHANNEL_CAPACITY)) != null) {
                    throw new IllegalArgumentException("Duplicate vacuum packet.");
                }
            }
        }
        String[] batches = fields[5].split(";", -1);
        if (batches.length > CALIBRATION_LIMIT / CALIBRATION_BATCH + 1) {
            throw new IllegalArgumentException("Too many calibration batches.");
        }
        for (int index = 0; index < batches.length; index++) {
            String[] counts = batches[index].split(",", -1);
            if (counts.length != Family.values().length) throw new IllegalArgumentException("Invalid calibration batch.");
            int[] block = new int[counts.length];
            for (int i = 0; i < block.length; i++) block[i] = checked(Integer.parseInt(counts[i]), 0, CALIBRATION_BATCH);
            int sum = Arrays.stream(block).sum();
            if (index == batches.length - 1) {
                decoded.currentBatch = block;
                decoded.recentCount = checked(sum, 0, CALIBRATION_BATCH - 1);
            } else {
                checked(sum, CALIBRATION_BATCH, CALIBRATION_BATCH);
                decoded.history.addLast(block);
            }
        }
        return decoded;
    }

    private static boolean readFlag(String value) {
        return checked(Integer.parseInt(value), 0, 1) == 1;
    }

    public record ModuleView(int number, NanochipModule type, int input, int output, String filter,
                             boolean enabled, String status, String routing, Tier matrixTier) {}
    private record Line(Tier tier, int channel, Packet packet) {}
    private enum Family {
        PRIMITIVE(40_000, 80_000, 100_000), CRYSTAL(30_000, 60_000, 90_000),
        WETWARE(30_000, 60_000, 90_000), BIO(25_000, 50_000, 75_000), OPTICAL(25_000, 50_000, 75_000),
        EXOTIC(20_000, 40_000, 60_000), COSMIC(20_000, 40_000, 60_000), TEMPORAL(20_000, 40_000, 60_000),
        SPECIAL(1_000, 5_000, 20_000);
        final int[] thresholds;
        Family(int... thresholds) { this.thresholds = thresholds; }
    }

    private record Calibration(Family family, int level, int count) {
        boolean standardBonus() { return family == Family.CRYSTAL || family == Family.WETWARE
                || family == Family.BIO || family == Family.OPTICAL; }
        int energyPercent() { return standardBonus() ? 80 : 100; }
        int speedPercent() {
            if (family == Family.SPECIAL) return level == 1 ? 80 : level == 2 ? 60 : 50;
            return standardBonus() && level >= 2 ? 80 : 100;
        }
        String label() { return family == null ? "Standard" : family + " " + level + " (%,d)".formatted(count); }
    }

    private static int checked(int value, int min, int max) {
        if (value < min || value > max) throw new IllegalArgumentException("Nanochip setting out of range.");
        return value;
    }

    private static final class Slot {
        final NanochipModule type;
        int input;
        int output;
        Packet filter = Packet.DIE;
        final Map<Packet, Integer> routes = new java.util.EnumMap<>(Packet.class);
        boolean enabled = true;
        int progress;
        int settle;
        long buffer;
        long lastAllocation;
        long batches;
        Tier matrixTier = Tier.UEV;

        Slot(NanochipModule type) {
            this.type = type;
            input = type.inputChannel();
            output = type.outputChannel();
            if (type == NanochipModule.SPLITTER) routes.put(filter, output);
        }
    }
}
