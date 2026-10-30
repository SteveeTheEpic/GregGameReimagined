package de.stevee.greggame.infrastructure.persistence;

import de.stevee.greggame.domain.crafting.autocrafting.AutoCraftingService;
import de.stevee.greggame.domain.crafting.autocrafting.CraftingPattern;
import de.stevee.greggame.domain.energy.Energy;
import de.stevee.greggame.domain.fluid.Fluid;
import de.stevee.greggame.domain.fluid.FluidRegistry;
import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.item.Tool;
import de.stevee.greggame.domain.inventory.InventoryPins;
import de.stevee.greggame.domain.crafting.modifier.EnergyModifier;
import de.stevee.greggame.domain.crafting.modifier.InputModifier;
import de.stevee.greggame.domain.crafting.modifier.Modifier;
import de.stevee.greggame.domain.crafting.modifier.SpeedModifier;
import de.stevee.greggame.domain.crafting.RecipeRegistry;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.infrastructure.content.ContentBootstrap;
import de.stevee.greggame.domain.machine.Machine;
import de.stevee.greggame.domain.machine.MachineRegistry;
import de.stevee.greggame.domain.machine.MachineGroups;
import de.stevee.greggame.domain.machine.HeatingCoil;
import de.stevee.greggame.domain.machine.module.Module;
import de.stevee.greggame.domain.machine.Machines;
import de.stevee.greggame.domain.machine.structure.MachinePart;
import de.stevee.greggame.infrastructure.network.MultiplayerService;
import de.stevee.greggame.domain.process.ProcessManager;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.state.GameStateLock;
import de.stevee.greggame.domain.quest.QuestDefinition;
import de.stevee.greggame.application.service.Service;
import de.stevee.greggame.application.service.TutorialService;
import lombok.Getter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class SaveService extends Service {
    private static final int CURRENT_VERSION = 12;
    private static final long MAX_SAVE_BYTES = 64L * 1024 * 1024;
    private static final Pattern GENERATION_NAME = Pattern.compile("^(.+)\\.generation-(\\d{20})\\.sav$");
    private static final String AUTOSAVE_INTERVAL_PROPERTY = "greggame.autosaveIntervalSeconds";
    private static final Logger LOGGER = Logger.getLogger(SaveService.class.getName());
    private static final AtomicLong SNAPSHOT_SEQUENCE = new AtomicLong();
    private static final ConcurrentHashMap<Path, ReentrantLock> SLOT_LOCKS = new ConcurrentHashMap<>();
    private static final SaveService INSTANCE = new SaveService(defaultDirectory());

    @Getter
    private final Path directory;
    private final SaveFailureInjector failureInjector;
    private String currentSlot;
    private long lastAutosaveNanos = System.nanoTime();
    private Instant lastSavedAt;

    public SaveService(Path directory) {
        this(directory, _ -> { });
    }

    public SaveService(Path directory, SaveFailureInjector failureInjector) {
        this.directory = Objects.requireNonNull(directory).toAbsolutePath().normalize();
        this.failureInjector = Objects.requireNonNull(failureInjector);
    }
    public static SaveService getInstance() { return INSTANCE; }

    public synchronized String getCurrentSlot() { return currentSlot; }
    public synchronized Instant getLastSavedAt() { return lastSavedAt; }

    public static long getAutosaveIntervalMillis() {
        String configured = System.getProperty(AUTOSAVE_INTERVAL_PROPERTY, "30");
        long seconds;
        try {
            seconds = Long.parseLong(configured);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid autosave interval: " + configured, exception);
        }

        if (seconds < 1) throw new IllegalArgumentException("Autosave interval must be at least one second");
        return Math.multiplyExact(seconds, 1_000L);
    }

    public synchronized List<SaveSlot> listSlots() throws IOException {
        synchronized (GameStateLock.LOCK) {
            ContentBootstrap.initialize();
            if (!Files.isDirectory(directory)) return List.of();
            List<SaveSlot> slots = new ArrayList<>();
            Set<String> slotIds = discoverSlotIds();
            for (String id : slotIds) {
                GenerationScan scan = scanGenerations(id);
                if (!scan.valid().isEmpty()) {
                    CommittedSave latest = scan.valid().getFirst();
                    String issue = scan.latestGeneration() <= latest.generation() ? null
                            : "A newer save generation is damaged; recovery is available";
                    slots.add(metadata(id, latest.properties(), issue));
                    continue;
                }
                try {
                    Properties properties = readProperties(savePath(id));
                    decode(properties, id);
                    slots.add(metadata(id, properties, scan.errors().isEmpty() ? null : scan.errors().getFirst()));
                } catch (IOException | RuntimeException primaryFailure) {
                    Path backup = backupPath(id);
                    if (Files.exists(backup)) {
                        try {
                            Properties backupProperties = readProperties(backup);
                            decode(backupProperties, id);
                            String issue = Files.exists(savePath(id))
                                    ? "Primary save is damaged; backup recovery is available"
                                    : "Primary save is missing; backup recovery is available";
                            slots.add(metadata(id, backupProperties, issue));
                            continue;
                        } catch (IOException | RuntimeException backupFailure) {
                            primaryFailure.addSuppressed(backupFailure);
                        }
                    }
                    String issue = primaryFailure.getMessage();
                    if (!scan.errors().isEmpty()) issue = String.join("; ", scan.errors()) + "; " + issue;
                    slots.add(new SaveSlot(id, id, null, -1, issue));
                }
            }
            slots.sort(Comparator.comparing(SaveSlot::savedAt, Comparator.nullsLast(Comparator.reverseOrder())));
            return List.copyOf(slots);
        }
    }

    public synchronized void create(String slotId) throws IOException {
        requirePersistenceAuthority();
        GameSnapshot snapshot;
        synchronized (GameStateLock.LOCK) {
            ContentBootstrap.initialize();
            validateSlotId(slotId);
            requireNoActiveProcesses();
            snapshot = snapshot(slotId);
        }
        saveSnapshot(slotId, snapshot, true);
        markSaved(slotId, snapshot.savedAt());
    }

    public synchronized void save(String slotId) throws IOException {
        requirePersistenceAuthority();
        GameSnapshot snapshot;
        synchronized (GameStateLock.LOCK) {
            ContentBootstrap.initialize();
            validateSlotId(slotId);
            requireNoActiveProcesses();
            snapshot = snapshot(slotId);
        }
        saveSnapshot(slotId, snapshot);
        markSaved(slotId, snapshot.savedAt());
    }

    public synchronized LoadResult load(String slotId) throws IOException {
        requirePersistenceAuthority();
        synchronized (GameStateLock.LOCK) {
            ContentBootstrap.initialize();
            validateSlotId(slotId);
        }

        LoadedSnapshot loaded;
        if (Files.isDirectory(directory)) {
            loaded = withSlotLock(slotId, () -> {
                LoadedSnapshot recovered = loadBestSnapshot(slotId);
                cleanupTemporaryFiles(slotId);
                cleanupUncommittedGenerationFiles(slotId);
                return recovered;
            });
        } else {
            loaded = loadBestSnapshot(slotId);
        }

        synchronized (GameStateLock.LOCK) {
            requireNoActiveProcesses();
            GameSnapshot snapshot = loaded.snapshot();
            GameSnapshot previous = snapshot(currentSlot == null ? slotId : currentSlot);
            try {
                restore(snapshot);
                if (loaded.migrationNeeded()) {
                    snapshot = snapshot(slotId);
                    saveSnapshot(slotId, snapshot);
                }
            } catch (IOException | RuntimeException exception) {
                try {
                    restore(previous);
                } catch (RuntimeException rollbackFailure) {
                    exception.addSuppressed(rollbackFailure);
                }
                throw new IOException("Could not restore save '%s'; the active game state was restored"
                        .formatted(slotId), exception);
            }
            ProcessManager.getInstance().clearHistory();
            markSaved(slotId, snapshot.savedAt());
            return new LoadResult(slotId, loaded.recovered());
        }
    }

    public synchronized StartupResult loadLatestOrInitialize() throws IOException {
        synchronized (GameStateLock.LOCK) {
            ContentBootstrap.initialize();
            List<SaveSlot> slots = listSlots();
            List<String> failures = new ArrayList<>();
            for (SaveSlot slot : slots) {
                if (slot.savedAt() == null) {
                    failures.add("%s: %s".formatted(slot.id(), Objects.toString(slot.issue(), "invalid save")));
                }
            }
            for (SaveSlot slot : slots) {
                if (slot.savedAt() == null) continue;
                try {
                    LoadResult loaded = load(slot.id());
                    String warning = failures.isEmpty() ? null
                            : "Some saves could not be loaded; restored %s instead. %s"
                            .formatted(loaded.slotId(), String.join("; ", failures));
                    return new StartupResult(loaded.slotId(), false, loaded.recoveredFromBackup(), warning);
                } catch (IOException exception) {
                    failures.add("%s: %s".formatted(slot.id(), exception.getMessage()));
                }
            }
            boolean hadSaveFiles = !slots.isEmpty();
            if (hadSaveFiles) {
                String warning = "No valid save could be recovered. Existing files were preserved; "
                        + "create a new save slot explicitly to start a new game. "
                        + String.join("; ", failures);
                return new StartupResult(null, false, false, warning);
            }
            String newSlot = chooseNewGameSlot();
            if (Items.Omnitool.getQuantity() == 0) Items.Omnitool.addQuantity(1);
            GameSnapshot initialState = snapshot(newSlot);
            saveSnapshot(newSlot, initialState);
            markSaved(newSlot, initialState.savedAt());
            return new StartupResult(newSlot, true, false, null);
        }
    }

    public synchronized void delete(String slotId) throws IOException {
        requirePersistenceAuthority();
        synchronized (GameStateLock.LOCK) {
            validateSlotId(slotId);
            deleteSlotFiles(slotId);
            if (Objects.equals(currentSlot, slotId)) {
                currentSlot = null;
                lastSavedAt = null;
            }
        }
    }

    public synchronized boolean autosaveIfSafe() throws IOException {
        GameSnapshot snapshot;
        String slotId;
        synchronized (GameStateLock.LOCK) {
            ContentBootstrap.initialize();
            if (MultiplayerService.getInstance().isClient()
                    || currentSlot == null || !ProcessManager.getInstance().getActive().isEmpty()) return false;
            long now = System.nanoTime();
            if (now - lastAutosaveNanos < TimeUnit.MILLISECONDS.toNanos(getAutosaveIntervalMillis())) return false;
            slotId = currentSlot;
            snapshot = snapshot(slotId);
        }
        saveSnapshot(slotId, snapshot);
        lastAutosaveNanos = System.nanoTime();
        lastSavedAt = snapshot.savedAt();
        return true;
    }

    public synchronized boolean saveOnShutdown() throws IOException {
        if (MultiplayerService.getInstance().isClient()) return false;
        GameSnapshot snapshot;
        String slotId;
        synchronized (GameStateLock.LOCK) {
        if (currentSlot == null) return false;
        if (!ProcessManager.getInstance().getActive().isEmpty()) return false;
        slotId = currentSlot;
        snapshot = snapshot(slotId);
        }
        saveSnapshot(slotId, snapshot);
        markSaved(slotId, snapshot.savedAt());
        return true;
    }

    public byte[] exportNetworkSnapshot() throws IOException {
        synchronized (GameStateLock.LOCK) {
            ContentBootstrap.initialize();
            Properties properties = encode(snapshot("network-world"));
            properties.keySet().removeIf(key -> key.toString().startsWith("inventory.pins.")
                    || key.toString().startsWith("tutorial."));
            properties.setProperty("inventory.pins.count", "0");
            return toXmlBytes(properties, "Authoritative shared-world network snapshot");
        }
    }

    public void applyNetworkSnapshot(byte[] payload) throws IOException {
        Objects.requireNonNull(payload, "Network snapshot is required");
        if (payload.length == 0 || payload.length > MAX_SAVE_BYTES) {
            throw new IOException("Network snapshot size is outside the supported limit");
        }
        synchronized (GameStateLock.LOCK) {
            ContentBootstrap.initialize();
            List<String> localPins = InventoryPins.snapshot();
            int localTutorialStep = TutorialService.getInstance().getCurrentStep();
            boolean localTutorialComplete = TutorialService.getInstance().isCompleted();
            Properties properties = new Properties();
            try (InputStream input = new java.io.ByteArrayInputStream(payload)) {
                properties.loadFromXML(input);
            } catch (IllegalArgumentException exception) {
                throw new IOException("Invalid network snapshot XML", exception);
            }
            GameSnapshot shared = decode(properties, "network-world");
            GameSnapshot localUiState = new GameSnapshot(shared.name(), shared.savedAt(), shared.sequence(),
                    shared.energyBaseCapacity(), shared.energyCapacity(), shared.energyStored(),
                    shared.energyProduction(), shared.quantities(), shared.toolTiers(), shared.structures(),
                    shared.heatingCoils(), shared.modules(), shared.machineSettings(), shared.fluidTanks(),
                    shared.patterns(), shared.requests(), shared.generatorTicks(), localPins,
                    localTutorialStep, localTutorialComplete, shared.quests(), shared.machineGroups());
            restore(localUiState);
        }
    }

    private GameSnapshot snapshot(String name) throws IOException {
        failAt(SaveStage.SNAPSHOT);
        AutoCraftingService autoCrafting = AutoCraftingService.getInstance();
        Map<String, Integer> quantities = new LinkedHashMap<>();
        Map<String, Integer> toolTiers = new LinkedHashMap<>();
        for (Item item : Items.Items_List) {
            quantities.put(item.name, item.getQuantity());
            if (item instanceof Tool tool) toolTiers.put(item.name, tool.getTier());
        }
        Map<String, StructureSnapshot> structures = new LinkedHashMap<>();
        Map<String, Integer> heatingCoils = new LinkedHashMap<>();
        Map<String, List<ModuleSnapshot>> modules = new LinkedHashMap<>();
        Map<String, Map<String, Long>> fluidTanks = new LinkedHashMap<>();
        Map<String, MachineSettingsSnapshot> machineSettings = new LinkedHashMap<>();
        for (Machine machine : MachineRegistry.allInstances()) {
            if (machine.getHeatingCoil() != null) {
                heatingCoils.put(machine.id(), machine.getHeatingCoil().tier());
            }
            Map<String, Long> fluids = machine.getFluidTank().snapshot();
            if (!fluids.isEmpty()) fluidTanks.put(machine.id(), fluids);
            if (!machine.getModules().equals(machine.getDefinition().getModules())) {
                List<ModuleSnapshot> installed = createInstalled(machine);
                modules.put(machine.id(), installed);
            }
            Machine definition = machine.getDefinition();
            MachineSettingsSnapshot settings = new MachineSettingsSnapshot(
                    machine.getVoltageTier().ordinal(), machine.getMaximumOperatingTier().ordinal(),
                    machine.getEnergyHatchTier().ordinal(), machine.isOverclockingEnabled(),
                    machine.getMaxParallel(), machine.getCustomName());
            if (settings.voltageTier() != definition.getVoltageTier().ordinal()
                    || settings.maximumOperatingTier() != definition.getMaximumOperatingTier().ordinal()
                    || settings.energyHatchTier() != definition.getEnergyHatchTier().ordinal()
                    || settings.overclockingEnabled() != definition.isOverclockingEnabled()
                    || settings.maxParallel() != definition.getMaxParallel()
                    || !settings.customName().isEmpty()) {
                machineSettings.put(machine.id(), settings);
            }
            if (machine.isMultiblock()) {
                var assembly = machine.getAssembly();
                Map<String, Integer> parts = new LinkedHashMap<>();
                assembly.getParts().forEach((part, count) -> parts.put(part.name(), count));
                StructureSnapshot structure = new StructureSnapshot(
                        assembly.getTier(), assembly.getCasingName(), assembly.getCasingCount(), parts);
                if (!isDefaultStructure(machine, structure)) structures.put(machine.id(), structure);
            }
        }
        return new GameSnapshot(name, Instant.now(), SNAPSHOT_SEQUENCE.incrementAndGet(),
                Energy.getBaseCapacity(), Energy.getCapacity(), Energy.getStored(),
                Energy.getProduction(), quantities, toolTiers, structures, heatingCoils, modules, machineSettings,
                fluidTanks,
                autoCrafting.snapshotPatterns(), autoCrafting.snapshotRequests(),
                Energy.snapshotGeneratorTicks(), InventoryPins.snapshot(),
                TutorialService.getInstance().getCurrentStep(), TutorialService.getInstance().isCompleted(),
                QuestService.getInstance().snapshot(), MachineGroups.snapshot());
    }

    private static List<ModuleSnapshot> createInstalled(Machine machine) {
        List<ModuleSnapshot> installed = new ArrayList<>();
        for (Module module : machine.getModules()) {
            List<ModifierSnapshot> modifiers = new ArrayList<>();
            for (Modifier modifier : module.getModifiers()) {
                switch (modifier) {
                    case SpeedModifier(double multiplier) -> modifiers.add(new ModifierSnapshot("speed", multiplier, 0));
                    case EnergyModifier(double multiplier, long constant) -> modifiers.add(new ModifierSnapshot("energy", multiplier, constant));
                    case InputModifier(double multiplier) -> modifiers.add(new ModifierSnapshot("input", multiplier, 0));
                    default -> throw new IllegalStateException("Cannot save unsupported modifier: " + modifier.getClass().getName());
                }
            }
            installed.add(new ModuleSnapshot(module.getName(), modifiers));
        }
        return installed;
    }

    private void saveSnapshot(String slotId, GameSnapshot snapshot) throws IOException {
        saveSnapshot(slotId, snapshot, false);
    }

    private void saveSnapshot(String slotId, GameSnapshot snapshot, boolean requireNewSlot) throws IOException {
        Files.createDirectories(directory);
        failAt(SaveStage.BEFORE_COMMIT_LOCK);
        withSlotLock(slotId, () -> {
            if (requireNewSlot && slotExists(slotId)) throw new FileAlreadyExistsException(slotId);
            saveSnapshotLocked(slotId, snapshot);
            return null;
        });
    }

    private void saveSnapshotLocked(String slotId, GameSnapshot snapshot) throws IOException {
        cleanupTemporaryFiles(slotId);
        GenerationScan existing = scanGenerations(slotId);
        if (!existing.valid().isEmpty()) {
            GameSnapshot latest = decode(existing.valid().getFirst().properties(), slotId);
            if (snapshot.savedAt().isBefore(latest.savedAt())
                    || snapshot.savedAt().equals(latest.savedAt())
                    && snapshot.sequence() <= latest.sequence()) {
                throw new IOException("A newer snapshot is already committed for save slot '" + slotId + "'");
            }
        }
        failAt(SaveStage.SERIALIZATION);
        Properties properties = encode(snapshot);
        decode(properties, slotId);
        byte[] payload = toXmlBytes(properties, "GregGameReimagined save");
        if (payload.length > MAX_SAVE_BYTES) throw new IOException("Save exceeds the supported size limit");

        long generation = nextGeneration(slotId);
        String generationName = generationName(slotId, generation);
        Path generationPath = directory.resolve(generationName);
        Path payloadTemporary = directory.resolve(generationName + "." + UUID.randomUUID() + ".tmp");
        Path commitPath = directory.resolve(commitName(slotId, generation));
        Path commitTemporary = directory.resolve(commitPath.getFileName() + "." + UUID.randomUUID() + ".tmp");
        try {
            writeDurably(payloadTemporary, payload, SaveStage.PARTIAL_TEMPORARY_WRITE,
                    SaveStage.PAYLOAD_FORCE, SaveStage.PAYLOAD_CLOSE);
            failAt(SaveStage.READ_BACK_VALIDATION);
            verifyPayload(payloadTemporary, slotId, payload.length, sha256(payload));
            failAt(SaveStage.GENERATION_MOVE);
            moveNewFile(payloadTemporary, generationPath);
            forceDirectory();

            byte[] committedPayload = readLimited(generationPath);
            String checksum = sha256(committedPayload);
            verifyPayload(generationPath, slotId, committedPayload.length, checksum);

            Properties commit = new Properties();
            commit.setProperty("slot", slotId);
            commit.setProperty("generation", Long.toString(generation));
            commit.setProperty("payload", generationName);
            commit.setProperty("payloadSize", Long.toString(committedPayload.length));
            commit.setProperty("sha256", checksum);
            commit.setProperty("formatVersion", Integer.toString(CURRENT_VERSION));
            commit.setProperty("savedAt", snapshot.savedAt().toString());
            commit.setProperty("snapshotSequence", Long.toString(snapshot.sequence()));
            writeDurably(commitTemporary, toXmlBytes(commit, "GregGameReimagined save commit"),
                    SaveStage.COMMIT_RECORD_WRITE, SaveStage.COMMIT_RECORD_FORCE,
                    SaveStage.COMMIT_RECORD_CLOSE);
            failAt(SaveStage.COMMIT_RECORD_MOVE);
            moveNewFile(commitTemporary, commitPath);
            forceDirectory();

            try {
                cleanupUncommittedGenerationFiles(slotId);
                pruneGenerations(slotId);
            } catch (IOException exception) {
                LOGGER.log(Level.WARNING,
                        "Save committed for slot " + slotId
                                + ", but old-generation cleanup failed; valid saves were retained",
                        exception);
            }
        } finally {
            Files.deleteIfExists(payloadTemporary);
            Files.deleteIfExists(commitTemporary);
        }
    }

    private String chooseNewGameSlot() throws IOException {
        if (!slotExists("Autosave")) {
            return "Autosave";
        }
        String candidate = "NewGame-" + System.currentTimeMillis();
        int suffix = 1;
        String base = candidate;
        while (slotExists(candidate)) {
            String ending = "-" + suffix++;
            candidate = base.substring(0, Math.min(base.length(), 32 - ending.length())) + ending;
        }
        return candidate;
    }

    private void markSaved(String slotId, Instant savedAt) {
        currentSlot = slotId;
        lastSavedAt = savedAt;
        lastAutosaveNanos = System.nanoTime();
    }

    private static void requirePersistenceAuthority() {
        if (MultiplayerService.getInstance().isClient()) {
            throw new IllegalStateException("Only the host can change shared-world saves");
        }
    }

    private Properties encode(GameSnapshot snapshot) {
        Properties properties = new Properties();
        properties.setProperty("meta.version", Integer.toString(CURRENT_VERSION));
        properties.setProperty("meta.name", snapshot.name());
        properties.setProperty("meta.savedAt", snapshot.savedAt().toString());
        properties.setProperty("meta.snapshotSequence", Long.toString(snapshot.sequence()));
        properties.setProperty("energy.capacity", Long.toString(snapshot.energyCapacity()));
        properties.setProperty("energy.baseCapacity", Long.toString(snapshot.energyBaseCapacity()));
        properties.setProperty("energy.stored", Long.toString(snapshot.energyStored()));
        properties.setProperty("energy.production", Long.toString(snapshot.energyProduction()));
        Map<String, Integer> activeGenerators = snapshot.generatorTicks().entrySet().stream()
                .filter(entry -> entry.getValue() > 0)
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (first, _) -> first, LinkedHashMap::new));
        properties.setProperty("energy.generatorCount", Integer.toString(activeGenerators.size()));
        int generatorIndex = 0;
        for (Map.Entry<String, Integer> generator : activeGenerators.entrySet()) {
            String prefix = "energy.generator." + generatorIndex++ + ".";
            properties.setProperty(prefix + "id", generator.getKey());
            properties.setProperty(prefix + "ticks", Integer.toString(generator.getValue()));
        }
        Map<String, Map<String, Long>> occupiedTanks = snapshot.fluidTanks().entrySet().stream()
                .filter(entry -> !entry.getValue().isEmpty())
                .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (first, _) -> first, LinkedHashMap::new));
        properties.setProperty("fluids.machineCount", Integer.toString(occupiedTanks.size()));
        int tankIndex = 0;
        for (Map.Entry<String, Map<String, Long>> tank : occupiedTanks.entrySet()) {
            String prefix = "fluids.machine." + tankIndex++ + ".";
            properties.setProperty(prefix + "machine", encodeId(tank.getKey()));
            properties.setProperty(prefix + "count", Integer.toString(tank.getValue().size()));
            int fluidIndex = 0;
            for (Map.Entry<String, Long> fluid : tank.getValue().entrySet()) {
                String fluidPrefix = prefix + "fluid." + fluidIndex++ + ".";
                properties.setProperty(fluidPrefix + "id", encodeId(fluid.getKey()));
                properties.setProperty(fluidPrefix + "amount", Long.toString(fluid.getValue()));
            }
        }
        properties.setProperty("inventory.pins.count", Integer.toString(snapshot.pinnedItemIds().size()));
        for (int i = 0; i < snapshot.pinnedItemIds().size(); i++) {
            properties.setProperty("inventory.pins." + i, encodeId(snapshot.pinnedItemIds().get(i)));
        }
        snapshot.quantities().forEach((name, quantity) -> {
            Item item = Items.find(name);
            if (quantity != defaultItemQuantity(item)) {
                properties.setProperty("item." + encodeId(name), Integer.toString(quantity));
            }
        });
        snapshot.structures().forEach((name, structure) -> {
            Machine machine = MachineRegistry.instanceById(name);
            if (machine == null) machine = MachineRegistry.get(name);
            if (machine == null) return;
            String prefix = "structure." + encodeId(name) + ".";
            properties.setProperty(prefix + "tier", Integer.toString(structure.tier()));
            properties.setProperty(prefix + "casing", Objects.toString(structure.casingName(), ""));
            properties.setProperty(prefix + "casingCount", Integer.toString(structure.casingCount()));
            structure.parts().forEach((part, count) -> {
                if (count > 0) properties.setProperty(prefix + "part." + part, Integer.toString(count));
            });
        });
        snapshot.heatingCoils().forEach((machineName, tier) -> properties.setProperty(
                "machine.coil." + encodeId(machineName) + ".tier", Integer.toString(tier)));
        if (!snapshot.machineSettings().isEmpty()) {
            properties.setProperty("machine.instance.count", Integer.toString(snapshot.machineSettings().size()));
            int machineInstanceIndex = 0;
            for (Map.Entry<String, MachineSettingsSnapshot> entry : snapshot.machineSettings().entrySet()) {
                String prefix = "machine.instance." + machineInstanceIndex++ + ".";
                properties.setProperty(prefix + "id", encodeId(entry.getKey()));
                MachineSettingsSnapshot settings = entry.getValue();
                properties.setProperty(prefix + "voltageTier", Integer.toString(settings.voltageTier()));
                properties.setProperty(prefix + "maximumOperatingTier",
                        Integer.toString(settings.maximumOperatingTier()));
                properties.setProperty(prefix + "energyHatchTier", Integer.toString(settings.energyHatchTier()));
                properties.setProperty(prefix + "overclockingEnabled",
                        Boolean.toString(settings.overclockingEnabled()));
                properties.setProperty(prefix + "maxParallel", Integer.toString(settings.maxParallel()));
                if (!settings.customName().isEmpty()) {
                    properties.setProperty(prefix + "customName", settings.customName());
                }
            }
        }
        properties.setProperty("machine.groups.count", Integer.toString(snapshot.machineGroups().size()));
        int groupIndex = 0;
        for (Map.Entry<String, List<String>> group : snapshot.machineGroups().entrySet()) {
            String prefix = "machine.group." + groupIndex++ + ".";
            properties.setProperty(prefix + "name", encodeId(group.getKey()));
            properties.setProperty(prefix + "machine.count", Integer.toString(group.getValue().size()));
            for (int machineIndex = 0; machineIndex < group.getValue().size(); machineIndex++) {
                properties.setProperty(prefix + "machine." + machineIndex,
                        encodeId(group.getValue().get(machineIndex)));
            }
        }
        snapshot.modules().forEach((machineName, installed) -> {
            String machinePrefix = "modules." + encodeId(machineName) + ".";
            properties.setProperty(machinePrefix + "count", Integer.toString(installed.size()));
            for (int i = 0; i < installed.size(); i++) {
                ModuleSnapshot module = installed.get(i);
                String modulePrefix = machinePrefix + i + ".";
                properties.setProperty(modulePrefix + "name", module.name());
                properties.setProperty(modulePrefix + "modifierCount", Integer.toString(module.modifiers().size()));
                for (int j = 0; j < module.modifiers().size(); j++) {
                    ModifierSnapshot modifier = module.modifiers().get(j);
                    String modifierPrefix = modulePrefix + "modifier." + j + ".";
                    properties.setProperty(modifierPrefix + "type", modifier.type());
                    properties.setProperty(modifierPrefix + "multiplier", Double.toString(modifier.multiplier()));
                    properties.setProperty(modifierPrefix + "constant", Long.toString(modifier.constant()));
                }
            }
        });
        if (snapshot.tutorialStep() != 0) {
            properties.setProperty("tutorial.sequenceStep", Integer.toString(snapshot.tutorialStep()));
        }
        if (snapshot.tutorialComplete()) properties.setProperty("tutorial.sequenceComplete", "true");
        encodeQuestState(properties, snapshot.quests());
        encodePatterns(properties, snapshot.patterns());
        encodeRequests(properties, snapshot.requests());
        return properties;
    }

    private static void encodePatterns(Properties properties,
                                       List<AutoCraftingService.PatternSnapshot> patterns) {
        properties.setProperty("patterns.count", Integer.toString(patterns.size()));
        for (int i = 0; i < patterns.size(); i++) {
            AutoCraftingService.PatternSnapshot pattern = patterns.get(i);
            String prefix = "pattern." + i + ".";
            properties.setProperty(prefix + "id", pattern.id());
            properties.setProperty(prefix + "name", pattern.name());
            properties.setProperty(prefix + "target", pattern.targetItemId());
            properties.setProperty(prefix + "quantity", Long.toString(pattern.targetQuantity()));
            properties.setProperty(prefix + "itemQuantity", Integer.toString(pattern.itemQuantity()));
            properties.setProperty(prefix + "formatVersion", Integer.toString(pattern.formatVersion()));
            properties.setProperty(prefix + "recipeCount", Integer.toString(pattern.recipeIds().size()));
            for (int j = 0; j < pattern.recipeIds().size(); j++) {
                properties.setProperty(prefix + "recipe." + j, pattern.recipeIds().get(j));
            }
        }
    }

    private static void encodeQuestState(Properties properties, QuestService.ProgressSnapshot snapshot) {
        properties.setProperty("quests.completed.count", Integer.toString(snapshot.completed().size()));
        int completedIndex = 0;
        for (String questId : snapshot.completed()) {
            properties.setProperty("quests.completed." + completedIndex++, encodeId(questId));
        }
        int progressCount = snapshot.progress().values().stream()
                .mapToInt(values -> (int) values.values().stream().filter(value -> value > 0).count()).sum();
        properties.setProperty("quests.progress.count", Integer.toString(progressCount));
        int progressIndex = 0;
        for (Map.Entry<String, Map<Integer, Long>> quest : snapshot.progress().entrySet()) {
            for (Map.Entry<Integer, Long> objective : quest.getValue().entrySet()) {
                if (objective.getValue() <= 0) continue;
                String prefix = "quests.progress." + progressIndex++ + ".";
                properties.setProperty(prefix + "quest", encodeId(quest.getKey()));
                properties.setProperty(prefix + "objective", Integer.toString(objective.getKey()));
                properties.setProperty(prefix + "value", Long.toString(objective.getValue()));
            }
        }
        Set<String> initialUnlocks = QuestService.ProgressSnapshot.empty().unlocked();
        List<String> modifiedUnlocks = snapshot.unlocked().stream()
                .filter(unlock -> !initialUnlocks.contains(unlock)).toList();
        properties.setProperty("quests.unlocks.count", Integer.toString(modifiedUnlocks.size()));
        int unlockIndex = 0;
        for (String unlock : modifiedUnlocks) {
            properties.setProperty("quests.unlocks." + unlockIndex++, encodeId(unlock));
        }
    }

    private static void encodeRequests(Properties properties,
                                       List<AutoCraftingService.RequestSnapshot> requests) {
        properties.setProperty("requests.count", Integer.toString(requests.size()));
        for (int i = 0; i < requests.size(); i++) {
            AutoCraftingService.RequestSnapshot request = requests.get(i);
            String prefix = "request." + i + ".";
            properties.setProperty(prefix + "id", request.id());
            properties.setProperty(prefix + "patternId", request.patternId());
            properties.setProperty(prefix + "target", request.targetItemId());
            properties.setProperty(prefix + "quantity", Long.toString(request.requestedQuantity()));
            properties.setProperty(prefix + "completed", Long.toString(request.completedQuantity()));
            properties.setProperty(prefix + "status", request.status());
            properties.setProperty(prefix + "message", request.message());
            properties.setProperty(prefix + "started", Boolean.toString(request.started()));
            properties.setProperty(prefix + "baseCount", Integer.toString(request.baseMaterials().size()));
            int baseIndex = 0;
            for (Map.Entry<String, Long> material : request.baseMaterials().entrySet()) {
                properties.setProperty(prefix + "base." + baseIndex + ".name", material.getKey());
                properties.setProperty(prefix + "base." + baseIndex + ".quantity",
                        Long.toString(material.getValue()));
                baseIndex++;
            }
            properties.setProperty(prefix + "stepCount", Integer.toString(request.steps().size()));
            for (int j = 0; j < request.steps().size(); j++) {
                AutoCraftingService.RequestStepSnapshot step = request.steps().get(j);
                String stepPrefix = prefix + "step." + j + ".";
                properties.setProperty(stepPrefix + "recipe", step.recipeId());
                properties.setProperty(stepPrefix + "crafts", Long.toString(step.craftCount()));
                properties.setProperty(stepPrefix + "output", step.outputItemId());
                properties.setProperty(stepPrefix + "outputPerCraft", Integer.toString(step.outputPerCraft()));
                properties.setProperty(stepPrefix + "machine", step.machineName());
                properties.setProperty(stepPrefix + "pending", Long.toString(request.pending().get(j)));
            }
        }
    }

    private static boolean isDefaultStructure(Machine machine, StructureSnapshot structure) {
        return structure.tier() == machine.getVoltageTier().ordinal()
                && structure.casingName() == null && structure.casingCount() == 0
                && structure.parts().values().stream().allMatch(count -> count == 0);
    }

    private static int defaultItemQuantity(Item item) {
        if (item instanceof CraftingPattern) return 1;
        if (item == Items.Omnitool) return 1;
        if (item == Machines.NONE) return 2;
        if (item == Machines.CRAFTING_TABLE) return 1;
        return 0;
    }

    private GameSnapshot decode(Properties properties, String expectedSlot) throws IOException {
        int version = parseInt(properties, "meta.version");
        if (version < 1) throw new IOException("Invalid save version " + version);
        boolean sparse = version >= 10;
        String name = required(properties, "meta.name");
        if (!name.equals(expectedSlot)) throw new IOException("Save slot identity does not match its file name");
        Instant savedAt;
        try {
            savedAt = Instant.parse(required(properties, "meta.savedAt"));
        } catch (RuntimeException exception) {
            throw new IOException("Invalid savedAt timestamp", exception);
        }
        long capacity = parseLong(properties, "energy.capacity");
        long baseCapacity = version >= 5 ? parseLong(properties, "energy.baseCapacity") : capacity;
        long stored = parseLong(properties, "energy.stored");
        long production = parseLong(properties, "energy.production");
        if (baseCapacity < 1 || baseCapacity > capacity
                || stored < 0 || stored > capacity || production < 0) {
            throw new IOException("Invalid energy values in save");
        }

        List<AutoCraftingService.PatternSnapshot> patterns = version >= 4
                ? decodePatterns(properties) : List.of();
        List<AutoCraftingService.RequestSnapshot> requests = version >= 4
                ? decodeRequests(properties, patterns) : List.of();
        Set<String> savedPatternItems = patterns.stream()
                .map(pattern -> "Crafting Pattern " + pattern.id())
                .collect(java.util.stream.Collectors.toSet());
        Map<String, Integer> quantities = new LinkedHashMap<>();
        Map<String, Integer> generatorTicks = version >= 5
                ? decodeGeneratorTicks(properties) : Map.of();
        List<String> pinnedItemIds = version >= 5
                ? decodePinnedItems(properties) : List.of();
        for (String key : properties.stringPropertyNames()) {
            if (!key.startsWith("item.")) continue;
            String id = decodeId(key.substring("item.".length()));
            Item item = Items.find(id);
            boolean savedPattern = savedPatternItems.contains(id);
            int quantity = parseInt(properties, key);
            if (quantity < 0 || item != null && quantity > item.getCapacity()
                    || savedPattern && quantity != 1) {
                throw new IOException("Invalid quantity for item: " + id);
            }
            if (item != null || savedPattern) quantities.put(id, quantity);
        }
        for (Item item : Items.Items_List) {
            if (item instanceof CraftingPattern && !savedPatternItems.contains(item.name)) continue;
            if (quantities.containsKey(item.name)) continue;
            quantities.put(item.name, defaultItemQuantity(item));
        }
        if (version < 6) migrateLegacyWoodenTools(quantities);

        Map<String, Integer> toolTiers = new LinkedHashMap<>();
        for (Item item : Items.Items_List) {
            if (!(item instanceof Tool tool)) continue;
            String key = "tool." + encodeId(item.name) + ".tier";
            int tier = version == 1 || version == 2 && item != Items.Omnitool || sparse
                    || properties.getProperty(key) == null
                    ? tool.getTier() : parseInt(properties, key);
            if (tier < 0 || tier >= Progression.Tier.values().length) {
                throw new IOException("Invalid tool tier for " + item.name);
            }
            if (version >= 9 && tier != tool.getTier()) {
                throw new IOException("Tool tier does not match its item identifier: " + item.name);
            }
            toolTiers.put(item.name, tier);
        }
        if (version == 2) migrateLegacyOmnitool(quantities, toolTiers);

        Map<String, StructureSnapshot> structures = decodeStructures(properties);
        Map<String, Integer> heatingCoils = decodeHeatingCoils(properties);
        Map<String, MachineSettingsSnapshot> machineSettings = decodeMachineSettings(properties, quantities);
        String completed = properties.getProperty("tutorial.completed", "");
        Set<String> tutorialIds = new LinkedHashSet<>();
        if (!completed.isBlank()) {
            for (String encodedId : completed.split(",")) {
                String id = decodeId(encodedId);
                tutorialIds.add(id);
            }
        }
        boolean tutorialComplete = version >= 4
                ? optionalBoolean(properties)
                : legacyTutorialComplete(tutorialIds);
        int tutorialStep = version >= 4 ? optionalInt(properties, "tutorial.sequenceStep") : 0;
        if (tutorialStep < 0 || tutorialStep > TutorialService.getInstance().getSteps().size()) {
            throw new IOException("Invalid tutorial sequence position");
        }
        Map<String, List<ModuleSnapshot>> modules = decodeModules(properties);
        Map<String, Map<String, Long>> fluidTanks = version >= 8
                ? decodeFluidTanks(properties) : Map.of();
        Map<String, List<String>> machineGroups = version >= 12
                ? decodeMachineGroups(properties, quantities) : Map.of();
        QuestService.ProgressSnapshot questSnapshot = version >= 7
                ? decodeQuestState(properties) : migrateLegacyQuestState(quantities);
        long snapshotSequence = version >= 9 ? parseLong(properties, "meta.snapshotSequence") : 0;
        if (snapshotSequence < 0 || version >= 9 && snapshotSequence == 0) {
            throw new IOException("Invalid snapshot sequence");
        }
        return new GameSnapshot(name, savedAt, snapshotSequence, baseCapacity, capacity, stored, production,
                quantities, toolTiers, structures, heatingCoils, modules, machineSettings, fluidTanks, patterns, requests,
                generatorTicks, pinnedItemIds, tutorialStep, tutorialComplete,
                questSnapshot, machineGroups);
    }

    private static Map<String, List<String>> decodeMachineGroups(
            Properties properties, Map<String, Integer> quantities) throws IOException {
        int groupCount = optionalInt(properties, "machine.groups.count");
        if (groupCount < 0 || groupCount > 10_000) throw new IOException("Invalid machine group count");
        Map<String, List<String>> groups = new LinkedHashMap<>();
        Set<String> normalizedNames = new java.util.HashSet<>();
        Set<String> groupedMachines = new java.util.HashSet<>();
        for (int groupIndex = 0; groupIndex < groupCount; groupIndex++) {
            String prefix = "machine.group." + groupIndex + ".";
            String name = decodeId(required(properties, prefix + "name")).trim();
            if (name.isEmpty() || name.length() > 48 || name.chars().anyMatch(Character::isISOControl)
                    || !normalizedNames.add(name.toLowerCase(java.util.Locale.ROOT))) {
                throw new IOException("Invalid or duplicate machine group name");
            }
            int machineCount = optionalInt(properties, prefix + "machine.count");
            if (machineCount < 0 || machineCount > 100_000) {
                throw new IOException("Invalid machine group member count");
            }
            List<String> machineIds = new ArrayList<>();
            for (int machineIndex = 0; machineIndex < machineCount; machineIndex++) {
                String machineId = decodeId(required(properties, prefix + "machine." + machineIndex));
                Machine definition = MachineRegistry.definitionForInstanceId(machineId);
                if (definition == null || definition.id().equals(machineId)
                        || !isSavedMachineInstance(machineId, definition, quantities)
                        || !groupedMachines.add(machineId)) {
                    throw new IOException("Invalid or duplicate machine group member: " + machineId);
                }
                machineIds.add(machineId);
            }
            groups.put(name, List.copyOf(machineIds));
        }
        return Map.copyOf(groups);
    }

    private static boolean isSavedMachineInstance(String machineId, Machine definition,
                                                   Map<String, Integer> quantities) {
        String prefix = definition.id() + ".instance.";
        if (!machineId.startsWith(prefix)) return false;
        try {
            long instanceNumber = Long.parseLong(machineId.substring(prefix.length()));
            return instanceNumber > 0
                    && instanceNumber <= quantities.getOrDefault(definition.name, definition.getCount());
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private static Map<String, MachineSettingsSnapshot> decodeMachineSettings(
            Properties properties, Map<String, Integer> quantities) throws IOException {
        int count = optionalInt(properties, "machine.instance.count");
        if (count < 0 || count > 100_000) throw new IOException("Invalid machine instance count");
        Map<String, MachineSettingsSnapshot> settingsById = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            String prefix = "machine.instance." + i + ".";
            String id = decodeId(required(properties, prefix + "id"));
            Machine definition = MachineRegistry.definitionForInstanceId(id);
            int separator = id.lastIndexOf(".instance.");
            long instanceNumber;
            try {
                instanceNumber = separator < 0 ? 0
                        : Long.parseLong(id.substring(separator + ".instance.".length()));
            } catch (NumberFormatException exception) {
                throw new IOException("Invalid machine instance identifier: " + id, exception);
            }
            if (definition == null || instanceNumber < 1
                    || instanceNumber > quantities.getOrDefault(definition.name, 0)) {
                throw new IOException("Saved configuration belongs to an unavailable machine instance: " + id);
            }
            int voltageTier = parseInt(properties, prefix + "voltageTier");
            int maximumOperatingTier = parseInt(properties, prefix + "maximumOperatingTier");
            int energyHatchTier = parseInt(properties, prefix + "energyHatchTier");
            int maxParallel = parseInt(properties, prefix + "maxParallel");
            String customName = properties.getProperty(prefix + "customName", "");
            boolean overclocking = parseBoolean(properties, prefix + "overclockingEnabled");
            if (voltageTier < 0 || voltageTier >= Energy.VF.values().length
                    || maximumOperatingTier < 0 || maximumOperatingTier >= Energy.VF.values().length
                    || energyHatchTier < 0 || energyHatchTier >= Energy.VF.values().length
                    || maxParallel < 1 || maxParallel > 1_000_000
                    || customName.length() > 48 || !customName.equals(customName.trim())
                    || customName.chars().anyMatch(Character::isISOControl)
                    || settingsById.containsKey(id)) {
                throw new IOException("Invalid settings for machine instance " + id);
            }
            settingsById.put(id, new MachineSettingsSnapshot(
                    voltageTier, maximumOperatingTier, energyHatchTier, overclocking, maxParallel, customName));
        }
        return Map.copyOf(settingsById);
    }

    private static QuestService.ProgressSnapshot decodeQuestState(Properties properties) throws IOException {
        int completedCount = parseInt(properties, "quests.completed.count");
        if (completedCount < 0 || completedCount > 100_000) throw new IOException("Invalid completed quest count");
        Set<String> completed = new LinkedHashSet<>();
        for (int i = 0; i < completedCount; i++) {
            String id = decodeId(required(properties, "quests.completed." + i));
            if (QuestService.getInstance().getDefinition(id) != null && !completed.add(id)) {
                throw new IOException("Duplicate completed quest: " + id);
            }
        }
        int progressCount = parseInt(properties, "quests.progress.count");
        if (progressCount < 0 || progressCount > 1_000_000) throw new IOException("Invalid quest progress count");
        Map<String, Map<Integer, Long>> progress = new LinkedHashMap<>();
        for (int i = 0; i < progressCount; i++) {
            String prefix = "quests.progress." + i + ".";
            String questId = decodeId(required(properties, prefix + "quest"));
            int objective = parseInt(properties, prefix + "objective");
            long value = parseLong(properties, prefix + "value");
            if (value < 0) throw new IOException("Invalid quest progress value");
            QuestDefinition definition = QuestService.getInstance().getDefinition(questId);
            if (definition == null) continue;
            if (objective < 0 || objective >= definition.goals().size()
                    || value > definition.goals().get(objective).required()) {
                throw new IOException("Invalid quest objective progress: " + questId + "/" + objective);
            }
            Map<Integer, Long> questProgress = progress.computeIfAbsent(questId, ignored -> new LinkedHashMap<>());
            if (questProgress.putIfAbsent(objective, value) != null) {
                throw new IOException("Duplicate quest objective progress: " + questId + "/" + objective);
            }
        }
        int unlockCount = parseInt(properties, "quests.unlocks.count");
        if (unlockCount < 0 || unlockCount > 100_000) throw new IOException("Invalid quest unlock count");
        Set<String> unlocks = new LinkedHashSet<>();
        for (int i = 0; i < unlockCount; i++) {
            String unlock = decodeId(required(properties, "quests.unlocks." + i));
            if (QuestService.getInstance().isKnownUnlock(unlock) && !unlocks.add(unlock)) {
                throw new IOException("Duplicate quest unlock: " + unlock);
            }
        }
        return new QuestService.ProgressSnapshot(completed, progress, unlocks);
    }

    private static QuestService.ProgressSnapshot migrateLegacyQuestState(Map<String, Integer> quantities) {
        Set<String> unlocks = new LinkedHashSet<>(Set.of("questbook"));
        int highestOwnedTier = -1;
        for (Machine machine : Machines.machines) {
            if (machine == Machines.NONE || machine == Machines.CRAFTING_TABLE
                    || machine == Machines.FURNACE || machine == Machines.TEST_MACHINE
                    || quantities.getOrDefault(machine.name, 0) < 1) continue;
            highestOwnedTier = Math.max(highestOwnedTier, machine.getVoltageTier().ordinal());
        }
        List<Progression.Tier> tiers = Progression.getInstance().getTiers();
        for (Progression.Tier tier : tiers) {
            if (tier.getVoltage().ordinal() > highestOwnedTier) break;
            unlocks.add(Progression.tierKey(tier, "parts"));
            unlocks.add(Progression.tierKey(tier, "machines"));
            unlocks.add(Progression.tierKey(tier, "power"));
            Machine station = Progression.getInstance().stationFor(tier);
            Machine generator = Machines.GENERATORS.get(tier);
            Machine storage = Machines.ENERGY_STORAGE.get(tier);
            if (quantities.getOrDefault(station.name, 0) > 0
                    && quantities.getOrDefault(generator.name, 0) > 0
                    && quantities.getOrDefault(storage.name, 0) > 0) {
                unlocks.add(Progression.tierKey(tier, "factory"));
                int next = tier.ordinal() + 1;
                if (next < tiers.size()) unlocks.add(Progression.tierKey(tiers.get(next), "parts"));
            }
        }
        if (Machines.GENERATORS.values().stream()
                .anyMatch(generator -> quantities.getOrDefault(generator.name, 0) > 0)) {
            unlocks.add("energy.grid");
        }
        if (quantities.getOrDefault(Items.TitaniumPatternMatrix.name, 0) > 0) {
            unlocks.add("automation.patterns");
        }
        unlocks.removeIf(key -> !QuestService.getInstance().isKnownUnlock(key));
        return new QuestService.ProgressSnapshot(Set.of(), Map.of(), unlocks);
    }

    private static void migrateLegacyWoodenTools(Map<String, Integer> quantities) throws IOException {
        int legacyQuantity = quantities.getOrDefault(Items.Omnitool.name, 0);
        int craftedQuantity = Math.max(0, legacyQuantity - 1);
        if (craftedQuantity == 0) return;
        Tool woodenTierTool = Items.omnitool(Progression.Tier.LV);
        try {
            quantities.put(Items.Omnitool.name, legacyQuantity - craftedQuantity);
            quantities.merge(woodenTierTool.name, craftedQuantity, Math::addExact);
        } catch (ArithmeticException exception) {
            throw new IOException("Legacy Omni Tool quantities exceed supported limits", exception);
        }
    }

    private static Map<String, Integer> decodeGeneratorTicks(Properties properties) throws IOException {
        int count = parseInt(properties, "energy.generatorCount");
        if (count < 0 || count > 100_000) throw new IOException("Invalid generator state count");
        Map<String, Integer> result = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            String prefix = "energy.generator." + i + ".";
            String machineId = required(properties, prefix + "id");
            Machine machine = MachineRegistry.definitionForInstanceId(machineId);
            int ticks = parseInt(properties, prefix + "ticks");
            if (ticks < 1) throw new IOException("Invalid generator state for " + machineId);
            if (machine == null) continue;
            if (ticks > machine.getGeneratorBurnTicks() || result.putIfAbsent(machineId, ticks) != null) {
                throw new IOException("Invalid generator state for " + machineId);
            }
        }
        return Map.copyOf(result);
    }

    private static List<String> decodePinnedItems(Properties properties) throws IOException {
        int count = parseInt(properties, "inventory.pins.count");
        if (count < 0 || count > 100_000) throw new IOException("Invalid pinned item count");
        LinkedHashSet<String> result = new LinkedHashSet<>();
        for (int i = 0; i < count; i++) {
            String id = decodeId(required(properties, "inventory.pins." + i));
            if (Items.find(id) == null) continue;
            if (!result.add(id)) throw new IOException("Duplicate pinned item identifier: " + id);
        }
        return List.copyOf(result);
    }

    private static List<AutoCraftingService.PatternSnapshot> decodePatterns(Properties properties) throws IOException {
        int count = parseInt(properties, "patterns.count");
        if (count < 0 || count > 10_000) throw new IOException("Invalid pattern count");
        List<AutoCraftingService.PatternSnapshot> patterns = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < count; i++) {
            String prefix = "pattern." + i + ".";
            String id = required(properties, prefix + "id");
            try {
                UUID.fromString(id);
            } catch (IllegalArgumentException exception) {
                throw new IOException("Invalid pattern identifier", exception);
            }
            if (!ids.add(id)) throw new IOException("Duplicate pattern identifier: " + id);
            String name = required(properties, prefix + "name");
            String target = properties.getProperty(prefix + "target", "");
            long quantity = parseLong(properties, prefix + "quantity");
            int itemQuantity = parseInt(properties, prefix + "itemQuantity");
            int formatVersion = parseInt(properties, prefix + "formatVersion");
            int recipeCount = parseInt(properties, prefix + "recipeCount");
            if (quantity < 0 || itemQuantity != 1 || formatVersion < 1
                    || recipeCount < 0 || recipeCount > 10_000) {
                throw new IOException("Invalid pattern configuration: " + id);
            }
            if (target.isBlank() != (recipeCount == 0)
                    || target.isBlank() && quantity != 0 || !target.isBlank() && quantity < 1) {
                throw new IOException("Incomplete pattern configuration: " + id);
            }
            List<String> recipeIds = new ArrayList<>();
            for (int j = 0; j < recipeCount; j++) {
                String recipeId = required(properties, prefix + "recipe." + j);
                if (recipeId.isBlank() || recipeIds.contains(recipeId)) {
                    throw new IOException("Invalid recipe identifier in pattern: " + id);
                }
                recipeIds.add(recipeId);
            }
            if (name.isBlank() || name.length() > 64 || !name.equals(name.trim())) {
                throw new IOException("Invalid pattern name: " + id);
            }
            patterns.add(new AutoCraftingService.PatternSnapshot(id, name, target, quantity,
                    recipeIds, itemQuantity, formatVersion));
        }
        return List.copyOf(patterns);
    }

    private static List<AutoCraftingService.RequestSnapshot> decodeRequests(
            Properties properties, List<AutoCraftingService.PatternSnapshot> patterns) throws IOException {
        int count = parseInt(properties, "requests.count");
        if (count < 0 || count > 10_000) throw new IOException("Invalid production request count");
        Set<String> patternIds = patterns.stream().map(AutoCraftingService.PatternSnapshot::id)
                .collect(java.util.stream.Collectors.toSet());
        List<AutoCraftingService.RequestSnapshot> requests = new ArrayList<>();
        Set<String> requestIds = new HashSet<>();
        for (int i = 0; i < count; i++) {
            String prefix = "request." + i + ".";
            String id = required(properties, prefix + "id");
            if (!requestIds.add(id)) throw new IOException("Duplicate production request identifier: " + id);
            String patternId = required(properties, prefix + "patternId");
            if (!patternIds.contains(patternId)) throw new IOException("Request refers to a missing pattern");
            String target = required(properties, prefix + "target");
            boolean contentAvailable = Items.find(target) != null;
            long quantity = parseLong(properties, prefix + "quantity");
            long completed = parseLong(properties, prefix + "completed");
            int stepCount = parseInt(properties, prefix + "stepCount");
            if (quantity < 1 || completed < 0 || completed > quantity || stepCount < 1 || stepCount > 10_000) {
                throw new IOException("Invalid production request data: " + id);
            }
            String status = required(properties, prefix + "status");
            try {
                AutoCraftingService.RequestStatus.valueOf(status);
            } catch (IllegalArgumentException exception) {
                throw new IOException("Invalid production request status: " + status, exception);
            }
            String message = properties.getProperty(prefix + "message", "");
            boolean started = parseBoolean(properties, prefix + "started");
            int baseCount = parseInt(properties, prefix + "baseCount");
            if (baseCount < 0 || baseCount > 10_000) throw new IOException("Invalid request base-material count");
            Map<String, Long> baseMaterials = new LinkedHashMap<>();
            for (int j = 0; j < baseCount; j++) {
                String basePrefix = prefix + "base." + j + ".";
                String itemName = required(properties, basePrefix + "name");
                long baseQuantity = parseLong(properties, basePrefix + "quantity");
                if (baseQuantity < 1 || baseMaterials.containsKey(itemName)) {
                    throw new IOException("Invalid base material in request: " + itemName);
                }
                if (Items.find(itemName) == null) contentAvailable = false;
                else baseMaterials.put(itemName, baseQuantity);
            }
            List<AutoCraftingService.RequestStepSnapshot> steps = new ArrayList<>();
            List<Long> pending = new ArrayList<>();
            for (int j = 0; j < stepCount; j++) {
                String stepPrefix = prefix + "step." + j + ".";
                long crafts = parseLong(properties, stepPrefix + "crafts");
                long remaining = parseLong(properties, stepPrefix + "pending");
                int outputPerCraft = parseInt(properties, stepPrefix + "outputPerCraft");
                if (crafts < 1 || remaining < 0 || remaining > crafts || outputPerCraft < 1) {
                    throw new IOException("Invalid production request step: " + id);
                }
                String recipeId = required(properties, stepPrefix + "recipe");
                String outputId = required(properties, stepPrefix + "output");
                String machineName = required(properties, stepPrefix + "machine");
                if (!RecipeRegistry.byId().containsKey(recipeId) || Items.find(outputId) == null
                        || Machines.machines.stream().noneMatch(machine -> machine.name.equals(machineName))) {
                    contentAvailable = false;
                }
                steps.add(new AutoCraftingService.RequestStepSnapshot(recipeId, crafts, outputId,
                        outputPerCraft, machineName));
                pending.add(remaining);
            }
            if (contentAvailable) {
                requests.add(new AutoCraftingService.RequestSnapshot(id, patternId, target, quantity,
                        completed, steps, pending, baseMaterials, started, status, message));
            }
        }
        return List.copyOf(requests);
    }

    private static boolean parseBoolean(Properties properties, String key) throws IOException {
        String value = required(properties, key);
        if (!value.equals("true") && !value.equals("false")) {
            throw new IOException("Invalid boolean value for " + key);
        }
        return Boolean.parseBoolean(value);
    }

    private static boolean legacyTutorialComplete(Set<String> ids) {
        return ids.containsAll(Set.of("navigation", "inventory", "recipes", "first_craft", "processes",
                "tier_progression", "multiblocks", "saving"));
    }

    private Map<String, StructureSnapshot> decodeStructures(Properties properties) throws IOException {
        Set<String> machineNames = new LinkedHashSet<>();
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith("structure.")) {
                String[] parts = key.split("\\.", 3);
                if (parts.length != 3) throw new IOException("Malformed structure key: " + key);
                machineNames.add(decodeId(parts[1]));
            }
        }
        Map<String, StructureSnapshot> structures = new LinkedHashMap<>();
        for (Machine machine : Machines.machines) {
            if (machine.isMultiblock()) {
                structures.put(machine.name, new StructureSnapshot(
                        machine.getVoltageTier().ordinal(), null, 0, Map.of()));
            }
        }
        for (String name : machineNames) {
            Machine machine = MachineRegistry.definitionForInstanceId(name);
            if (machine == null) continue;
            if (!machine.isMultiblock()) throw new IOException("Saved structure belongs to a non-multiblock machine: " + name);
            String prefix = "structure." + encodeId(name) + ".";
            int tier = parseInt(properties, prefix + "tier");
            String casing = properties.getProperty(prefix + "casing", "");
            int casingCount = parseInt(properties, prefix + "casingCount");
            if (tier < 0 || tier >= Energy.VF.values().length || casingCount < 0) {
                throw new IOException("Invalid structure values for " + name);
            }
            Map<String, Integer> partCounts = new LinkedHashMap<>();
            for (String key : properties.stringPropertyNames()) {
                if (!key.startsWith(prefix + "part.")) continue;
                String part = key.substring((prefix + "part.").length());
                int count = parseInt(properties, key);
                if (count < 0) throw new IOException("Invalid part count for " + part);
                try {
                    MachinePart.valueOf(part);
                    if (count > 0) partCounts.put(part, count);
                } catch (IllegalArgumentException ignored) {
                    // Parts removed from the current registry do not invalidate the remaining structure.
                }
            }
            String validCasing = casing.isBlank() || Items.find(casing) == null ? null : casing;
            structures.put(name, new StructureSnapshot(tier, validCasing,
                    validCasing == null ? 0 : casingCount, partCounts));
        }
        return structures;
    }

    private static Map<String, Integer> decodeHeatingCoils(Properties properties) throws IOException {
        Map<String, Integer> coils = new LinkedHashMap<>();
        for (String key : properties.stringPropertyNames()) {
            if (!key.startsWith("machine.coil.")) continue;
            String[] parts = key.split("\\.", 4);
            if (parts.length != 4 || !parts[3].equals("tier")) {
                throw new IOException("Malformed heating coil key: " + key);
            }
            String machineName = decodeId(parts[2]);
            Machine machine = MachineRegistry.definitionForInstanceId(machineName);
            int tier = parseInt(properties, key);
            if (tier < 0 || tier >= HeatingCoil.values().length) {
                throw new IOException("Invalid heating coil tier for " + machineName);
            }
            if (machine != null && machine.hasHeatingCoils()
                    && coils.putIfAbsent(machineName, tier) != null) {
                throw new IOException("Duplicate heating coil state for " + machineName);
            }
        }
        return Map.copyOf(coils);
    }

    private static void migrateLegacyOmnitool(Map<String, Integer> quantities,
                                               Map<String, Integer> toolTiers) throws IOException {
        int oldTier = toolTiers.get(Items.Omnitool.name);
        if (oldTier == Progression.Tier.ULV.ordinal()) return;
        Tool upgradedTool = Items.omnitool(Progression.Tier.values()[oldTier]);
        int oldQuantity = quantities.get(Items.Omnitool.name);
        int migratedQuantity;
        try {
            migratedQuantity = Math.addExact(quantities.get(upgradedTool.name), oldQuantity);
        } catch (ArithmeticException exception) {
            throw new IOException("Tool quantity overflow while migrating save", exception);
        }
        if (migratedQuantity > upgradedTool.getCapacity()) {
            throw new IOException("Tool quantity exceeds capacity while migrating save");
        }
        quantities.put(upgradedTool.name, migratedQuantity);
        quantities.put(Items.Omnitool.name, 0);
        toolTiers.put(Items.Omnitool.name, Progression.Tier.ULV.ordinal());
    }

    private Map<String, List<ModuleSnapshot>> decodeModules(Properties properties) throws IOException {
        Set<String> machineNames = new LinkedHashSet<>();
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith("modules.")) {
                String[] parts = key.split("\\.", 3);
                if (parts.length != 3) throw new IOException("Malformed module key: " + key);
                machineNames.add(decodeId(parts[1]));
            }
        }
        Map<String, List<ModuleSnapshot>> restored = new LinkedHashMap<>();
        for (String name : machineNames) {
            Machine machine = MachineRegistry.definitionForInstanceId(name);
            if (machine == null) continue;
            String prefix = "modules." + encodeId(name) + ".";
            int count = parseInt(properties, prefix + "count");
            if (count < 0 || count > 10_000) {
                throw new IOException("Invalid module count for " + name);
            }
            List<ModuleSnapshot> modules = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String modulePrefix = prefix + i + ".";
                String moduleName = required(properties, modulePrefix + "name");
                int modifierCount = parseInt(properties, modulePrefix + "modifierCount");
                if (modifierCount < 0 || modifierCount > 16) throw new IOException("Invalid modifier count for " + moduleName);
                List<ModifierSnapshot> modifiers = new ArrayList<>();
                for (int j = 0; j < modifierCount; j++) {
                    String modifierPrefix = modulePrefix + "modifier." + j + ".";
                    String type = required(properties, modifierPrefix + "type");
                    double multiplier;
                    try {
                        multiplier = Double.parseDouble(required(properties, modifierPrefix + "multiplier"));
                    } catch (NumberFormatException exception) {
                        throw new IOException("Invalid modifier multiplier", exception);
                    }
                    long constant = parseLong(properties, modifierPrefix + "constant");
                    if (!Double.isFinite(multiplier) || multiplier < 0) throw new IOException("Invalid modifier multiplier");
                    if (Set.of("speed", "energy", "input").contains(type)) {
                        modifiers.add(new ModifierSnapshot(type, multiplier, constant));
                    }
                }
                modules.add(new ModuleSnapshot(moduleName, modifiers));
            }
            restored.put(name, List.copyOf(modules));
        }
        return restored;
    }

    private static Map<String, Map<String, Long>> decodeFluidTanks(Properties properties) throws IOException {
        int machineCount = optionalInt(properties, "fluids.machineCount");
        if (machineCount < 0 || machineCount > 100_000) {
            throw new IOException("Invalid fluid tank count");
        }
        Map<String, Map<String, Long>> tanks = new LinkedHashMap<>();
        for (int i = 0; i < machineCount; i++) {
            String prefix = "fluids.machine." + i + ".";
            String machineName = decodeId(required(properties, prefix + "machine"));
            Machine machine = MachineRegistry.definitionForInstanceId(machineName);
            int fluidCount = parseInt(properties, prefix + "count");
            if (fluidCount < 0 || fluidCount > 100_000) {
                throw new IOException("Invalid fluid count for " + machineName);
            }
            Map<String, Long> fluids = new LinkedHashMap<>();
            long total = 0;
            for (int j = 0; j < fluidCount; j++) {
                String fluidPrefix = prefix + "fluid." + j + ".";
                String fluidId = decodeId(required(properties, fluidPrefix + "id"));
                Fluid fluid = FluidRegistry.get(fluidId);
                long amount = parseLong(properties, fluidPrefix + "amount");
                if (amount < 1) {
                    throw new IOException("Invalid or duplicate saved fluid: " + fluidId);
                }
                if (fluid == null) continue;
                if (fluids.putIfAbsent(fluidId, amount) != null) {
                    throw new IOException("Invalid or duplicate saved fluid: " + fluidId);
                }
                try {
                    total = Math.addExact(total, amount);
                } catch (ArithmeticException exception) {
                    throw new IOException("Saved fluid quantity overflow for " + machineName, exception);
                }
            }
            if (machine == null) continue;
            if (total > machine.getFluidTank().capacity()) {
                throw new IOException("Saved fluids exceed tank capacity for " + machineName);
            }
            if (tanks.putIfAbsent(machineName, Map.copyOf(fluids)) != null) {
                throw new IOException("Duplicate fluid tank state for " + machineName);
            }
        }
        return Map.copyOf(tanks);
    }

    private void restore(GameSnapshot snapshot) {
        QuestService.getInstance().beginRestore();
        try {
        AutoCraftingService.getInstance().restore(snapshot.patterns(), snapshot.requests());
        for (Machine machine : Machines.machines) machine.setCount(0);
        for (Item item : List.copyOf(Items.Items_List)) {
            item.restoreQuantity(snapshot.quantities().getOrDefault(item.name, defaultItemQuantity(item)));
        }
        MachineGroups.restore(snapshot.machineGroups());
        Energy.setCapacity(snapshot.energyBaseCapacity());
        Energy.setStored(snapshot.energyStored());
        Energy.restoreGeneratorTicks(snapshot.generatorTicks());
        InventoryPins.restore(snapshot.pinnedItemIds());
        for (Machine machine : MachineRegistry.allInstances()) {
            Machine definition = machine.getDefinition();
            MachineSettingsSnapshot settings = snapshot.machineSettings().get(machine.id());
            machine.setCustomName(settings == null ? "" : settings.customName());
            if (settings != null) {
                machine.setVoltageTier(Energy.VF.values()[settings.voltageTier()]);
                machine.setMaximumOperatingTier(Energy.VF.values()[settings.maximumOperatingTier()]);
                if (machine.isMultiblock()) {
                    machine.setEnergyHatchTier(Energy.VF.values()[settings.energyHatchTier()]);
                }
                machine.setOverclockingEnabled(settings.overclockingEnabled());
                machine.setMaxParallel(settings.maxParallel());
            }
            if (machine.hasHeatingCoils()) {
                Integer coilTier = snapshot.heatingCoils().getOrDefault(machine.id(),
                        snapshot.heatingCoils().get(definition.name));
                machine.restoreHeatingCoil(coilTier == null ? null : HeatingCoil.fromTier(coilTier));
                int requiredCoils = coilTier == null ? 0 : HeatingCoil.BLOCKS_PER_SET;
                machine.setPartCount(MachinePart.HEATING_COIL, requiredCoils);
            }
            machine.getFluidTank().restore(snapshot.fluidTanks().getOrDefault(machine.id(),
                    snapshot.fluidTanks().getOrDefault(definition.name, Map.of())));
            List<ModuleSnapshot> moduleSnapshots = snapshot.modules().getOrDefault(machine.id(),
                    snapshot.modules().get(definition.name));
            if (moduleSnapshots != null) {
                machine.clearModules();
                for (ModuleSnapshot module : moduleSnapshots) {
                    Modifier[] modifiers = module.modifiers().stream()
                            .map(SaveService::createModifier).toArray(Modifier[]::new);
                    machine.addModule(new Module(module.name(), modifiers));
                }
            }
            if (machine.isMultiblock()) {
                StructureSnapshot structure = snapshot.structures().getOrDefault(machine.id(),
                        snapshot.structures().get(definition.name));
                if (structure == null) continue;
                machine.getAssembly().setCasing(null, 0);
                for (MachinePart part : MachinePart.values()) machine.setPartCount(part, 0);
                machine.getAssembly().setTier(structure.tier());
                if (structure.casingCount() > 0) machine.setCasing(structure.casingName(), structure.casingCount());
                structure.parts().forEach((part, count) -> machine.setPartCount(MachinePart.valueOf(part), count));
                machine.validateAssembly();
            }
        }
        TutorialService.getInstance().restoreSequence(snapshot.tutorialStep(), snapshot.tutorialComplete());
        QuestService.getInstance().restore(snapshot.quests());
        } finally {
            QuestService.getInstance().endRestore();
        }
    }

    private static Modifier createModifier(ModifierSnapshot snapshot) {
        return switch (snapshot.type()) {
            case "speed" -> new SpeedModifier(snapshot.multiplier());
            case "energy" -> new EnergyModifier(snapshot.multiplier(), snapshot.constant());
            case "input" -> new InputModifier(snapshot.multiplier());
            default -> throw new IllegalArgumentException("Unsupported modifier type: " + snapshot.type());
        };
    }

    private static Properties readProperties(Path path) throws IOException {
        Properties properties = new Properties();
        if (!Files.isRegularFile(path)) throw new IOException("Save file is missing: " + path.getFileName());
        if (Files.size(path) > MAX_SAVE_BYTES) throw new IOException("Save file exceeds the supported size limit");
        try (InputStream input = Files.newInputStream(path)) {
            properties.loadFromXML(input);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Malformed save data in " + path.getFileName(), exception);
        }
        return properties;
    }

    private LoadedSnapshot loadBestSnapshot(String slotId) throws IOException {
        GenerationScan scan = scanGenerations(slotId);
        if (!scan.valid().isEmpty()) {
            CommittedSave selected = scan.valid().getFirst();
            Properties properties = selected.properties();
            return new LoadedSnapshot(decode(properties, slotId),
                    scan.latestGeneration() > selected.generation(),
                    parseInt(properties, "meta.version") < CURRENT_VERSION);
        }

        IOException failure = null;
        for (Path candidate : List.of(savePath(slotId), backupPath(slotId))) {
            if (!Files.exists(candidate)) continue;
            try {
                Properties properties = readProperties(candidate);
                return new LoadedSnapshot(decode(properties, slotId),
                        candidate.equals(backupPath(slotId)),
                        candidate.equals(backupPath(slotId)) || candidate.equals(savePath(slotId))
                                || parseInt(properties, "meta.version") < CURRENT_VERSION);
            } catch (IOException | RuntimeException exception) {
                IOException wrapped = exception instanceof IOException ioException
                        ? ioException : new IOException("Invalid save data in " + candidate.getFileName(), exception);
                if (failure == null) failure = wrapped;
                else failure.addSuppressed(wrapped);
            }
        }
        String detail = scan.errors().isEmpty() ? "no valid committed generation or legacy save"
                : String.join("; ", scan.errors());
        if (failure != null) detail += "; " + failure.getMessage();
        throw new IOException("Cannot load save '%s': %s".formatted(slotId, detail), failure);
    }

    private static SaveSlot metadata(String id, Properties properties, String issue) throws IOException {
        int version = parseInt(properties, "meta.version");
        String name = required(properties, "meta.name");
        Instant savedAt;
        try {
            savedAt = Instant.parse(required(properties, "meta.savedAt"));
        } catch (RuntimeException exception) {
            throw new IOException("Invalid save timestamp", exception);
        }
        return new SaveSlot(id, name, savedAt, version, issue);
    }

    private Path savePath(String slotId) { return directory.resolve(slotId + ".sav"); }
    private Path backupPath(String slotId) { return directory.resolve(slotId + ".bak"); }

    private Set<String> discoverSlotIds() throws IOException {
        Set<String> ids = new LinkedHashSet<>();
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory)) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (name.endsWith(".sav") && !GENERATION_NAME.matcher(name).matches()) {
                    ids.add(name.substring(0, name.length() - ".sav".length()));
                } else if (name.endsWith(".bak")) {
                    ids.add(name.substring(0, name.length() - ".bak".length()));
                } else {
                    Matcher matcher = GENERATION_NAME.matcher(name);
                    if (matcher.matches()) ids.add(matcher.group(1));
                    else if (name.endsWith(".commit")) {
                        String stem = name.substring(0, name.length() - ".commit".length());
                        int marker = stem.lastIndexOf(".generation-");
                        if (marker > 0 && stem.substring(marker + ".generation-".length()).matches("\\d{20}")) {
                            ids.add(stem.substring(0, marker));
                        }
                    }
                }
            }
        }
        return ids;
    }

    private boolean slotExists(String slotId) throws IOException {
        if (Files.exists(savePath(slotId)) || Files.exists(backupPath(slotId))) return true;
        if (!Files.isDirectory(directory)) return false;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, slotId + ".generation-*")) {
            return files.iterator().hasNext();
        }
    }

    private void deleteSlotFiles(String slotId) throws IOException {
        if (!Files.isDirectory(directory)) return;
        withSlotLock(slotId, () -> {
            Files.deleteIfExists(savePath(slotId));
            Files.deleteIfExists(backupPath(slotId));
            Files.deleteIfExists(directory.resolve(slotId + ".corrupt"));
            Files.deleteIfExists(directory.resolve(slotId + ".tmp"));
            Files.deleteIfExists(directory.resolve(slotId + ".bak.tmp"));
            String prefix = slotId + ".generation-";
            try (DirectoryStream<Path> files = Files.newDirectoryStream(directory)) {
                for (Path file : files) {
                    String name = file.getFileName().toString();
                    if (name.startsWith(prefix) && (name.endsWith(".sav") || name.contains(".commit")
                            || name.endsWith(".tmp"))) {
                        Files.deleteIfExists(file);
                    }
                }
            }
            return null;
        });
    }

    private <T> T withSlotLock(String slotId, IoSupplier<T> operation) throws IOException {
        Path lockPath = directory.resolve(slotId + ".lock");
        ReentrantLock localLock = SLOT_LOCKS.computeIfAbsent(lockPath, ignored -> new ReentrantLock());
        localLock.lock();
        try (FileChannel lockChannel = FileChannel.open(lockPath, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             FileLock ignored = lockChannel.lock()) {
            return operation.get();
        } finally {
            localLock.unlock();
        }
    }

    private void cleanupTemporaryFiles(String slotId) throws IOException {
        failAt(SaveStage.CLEANUP_TEMPORARIES);
        String prefix = slotId + ".generation-";
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory)) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (name.startsWith(prefix) && name.endsWith(".tmp")) Files.deleteIfExists(file);
            }
        }
    }

    private void cleanupUncommittedGenerationFiles(String slotId) throws IOException {
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory)) {
            for (Path file : files) {
                Matcher matcher = GENERATION_NAME.matcher(file.getFileName().toString());
                if (!matcher.matches() || !matcher.group(1).equals(slotId)) continue;
                long generation = generationFromName(file.getFileName().toString(), ".sav");
                if (generation > 0 && !Files.exists(directory.resolve(commitName(slotId, generation)))) {
                    Files.deleteIfExists(file);
                }
            }
        }
    }

    private void pruneGenerations(String slotId) throws IOException {
        GenerationScan scan = scanGenerations(slotId);
        if (scan.valid().size() <= 3) return;
        for (int i = 3; i < scan.valid().size(); i++) {
            long generation = scan.valid().get(i).generation();
            Files.deleteIfExists(directory.resolve(commitName(slotId, generation)));
            Files.deleteIfExists(directory.resolve(generationName(slotId, generation)));
        }
    }

    private long nextGeneration(String slotId) throws IOException {
        long highest = 0;
        String prefix = slotId + ".generation-";
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory)) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (!name.startsWith(prefix)) continue;
                int end = name.indexOf('.', prefix.length());
                if (end < 0) continue;
                String number = name.substring(prefix.length(), end);
                if (number.matches("\\d{20}")) {
                    try {
                        highest = Math.max(highest, Long.parseLong(number));
                    } catch (NumberFormatException exception) {
                        throw new IOException("Save generation number exceeds supported limits", exception);
                    }
                }
            }
        }
        if (highest == Long.MAX_VALUE) throw new IOException("Save generation counter is exhausted");
        return highest + 1;
    }

    private GenerationScan scanGenerations(String slotId) throws IOException {
        if (!Files.isDirectory(directory)) return new GenerationScan(List.of(), List.of(), 0);
        List<CommittedSave> valid = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        long latestGeneration = 0;
        String prefix = slotId + ".generation-";
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, prefix + "*.commit")) {
            for (Path commit : files) {
                long generation = generationFromName(commit.getFileName().toString(), ".commit");
                if (generation <= 0) continue;
                latestGeneration = Math.max(latestGeneration, generation);
                try {
                    CommittedSave candidate = readCommittedSave(commit, slotId);
                    valid.add(candidate);
                } catch (IOException | RuntimeException exception) {
                    errors.add("Generation %d: %s".formatted(generation, exception.getMessage()));
                }
            }
        }
        valid.sort(Comparator.comparingLong(CommittedSave::generation).reversed());
        return new GenerationScan(List.copyOf(valid), List.copyOf(errors), latestGeneration);
    }

    private CommittedSave readCommittedSave(Path commitPath, String expectedSlot) throws IOException {
        Properties commit = readProperties(commitPath);
        String slot = required(commit, "slot");
        long generation;
        try {
            generation = Long.parseLong(required(commit, "generation"));
        } catch (NumberFormatException exception) {
            throw new IOException("Invalid generation number in commit record", exception);
        }
        if (!slot.equals(expectedSlot) || generation <= 0
                || !commitPath.getFileName().toString().equals(commitName(slot, generation))) {
            throw new IOException("Save commit identity does not match its filename");
        }
        String expectedPayload = generationName(slot, generation);
        if (!required(commit, "payload").equals(expectedPayload)) {
            throw new IOException("Save commit references an unexpected payload");
        }
        long size = parseLong(commit, "payloadSize");
        if (size < 0 || size > MAX_SAVE_BYTES) throw new IOException("Invalid committed payload size");
        String expectedHash = required(commit, "sha256");
        if (!expectedHash.matches("[0-9a-f]{64}")) throw new IOException("Invalid save checksum metadata");
        Path payload = directory.resolve(expectedPayload);
        byte[] bytes = readLimited(payload);
        if (bytes.length != size || !MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.US_ASCII), sha256(bytes).getBytes(StandardCharsets.US_ASCII))) {
            throw new IOException("Save payload checksum or size does not match its commit record");
        }
        Properties properties = readProperties(payload);
        GameSnapshot snapshot = decode(properties, expectedSlot);
        if (parseInt(commit, "formatVersion") != parseInt(properties, "meta.version")
                || !Instant.parse(required(commit, "savedAt")).equals(snapshot.savedAt())
                || parseLong(commit, "snapshotSequence") != snapshot.sequence()) {
            throw new IOException("Save metadata does not match its commit record");
        }
        return new CommittedSave(generation, properties);
    }

    private void verifyPayload(Path payload, String slotId, long expectedSize, String expectedHash) throws IOException {
        byte[] bytes = readLimited(payload);
        if (bytes.length != expectedSize || !MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.US_ASCII), sha256(bytes).getBytes(StandardCharsets.US_ASCII))) {
            throw new IOException("New save generation failed its integrity check");
        }
        decode(readProperties(payload), slotId);
    }

    private static byte[] toXmlBytes(Properties properties, String comment) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        properties.storeToXML(output, comment, StandardCharsets.UTF_8);
        return output.toByteArray();
    }

    private static byte[] readLimited(Path path) throws IOException {
        if (!Files.isRegularFile(path)) throw new IOException("Save file is missing: " + path.getFileName());
        long size = Files.size(path);
        if (size > MAX_SAVE_BYTES) throw new IOException("Save file exceeds the supported size limit");
        return Files.readAllBytes(path);
    }

    private void writeDurably(Path path, byte[] contents, SaveStage partialWriteStage,
                              SaveStage forceStage, SaveStage closeStage) throws IOException {
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            ByteBuffer buffer = ByteBuffer.wrap(contents);
            int split = buffer.limit() / 2;
            while (buffer.position() < split) channel.write(buffer);
            failAt(partialWriteStage);
            while (buffer.hasRemaining()) channel.write(buffer);
            failAt(forceStage);
            channel.force(true);
        }
        failAt(closeStage);
    }

    private void failAt(SaveStage stage) throws IOException {
        failureInjector.failAt(stage);
    }

    private void forceDirectory() throws IOException {
        try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
            channel.force(true);
        } catch (AccessDeniedException | UnsupportedOperationException ignored) {
            // Some platforms do not permit opening directories as channels.
        }
    }

    private static void moveNewFile(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target);
        }
    }

    private static String sha256(byte[] bytes) throws IOException {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException exception) {
            throw new IOException("SHA-256 is not available", exception);
        }
    }

    private static String generationName(String slotId, long generation) {
        return slotId + ".generation-%020d.sav".formatted(generation);
    }

    private static String commitName(String slotId, long generation) {
        return slotId + ".generation-%020d.commit".formatted(generation);
    }

    private static long generationFromName(String fileName, String suffix) {
        int start = fileName.lastIndexOf(".generation-");
        if (start < 1 || !fileName.endsWith(suffix)) return -1;
        String number = fileName.substring(start + ".generation-".length(), fileName.length() - suffix.length());
        try {
            return number.matches("\\d{20}") ? Long.parseLong(number) : -1;
        } catch (NumberFormatException exception) {
            return -1;
        }
    }

    private void requireNoActiveProcesses() throws IOException {
        if (!ProcessManager.getInstance().getActive().isEmpty()) {
            throw new IOException("Save requires all active processes to finish; no game state was changed");
        }
    }

    private static int parseInt(Properties properties, String key) throws IOException {
        try {
            return Integer.parseInt(required(properties, key));
        } catch (NumberFormatException exception) {
            throw new IOException("Invalid integer value for " + key, exception);
        }
    }

    private static int optionalInt(Properties properties, String key) throws IOException {
        return properties.getProperty(key) == null ? 0 : parseInt(properties, key);
    }

    private static boolean optionalBoolean(Properties properties) throws IOException {
        return properties.getProperty("tutorial.sequenceComplete") != null && parseBoolean(properties, "tutorial.sequenceComplete");
    }

    private static long parseLong(Properties properties, String key) throws IOException {
        try {
            return Long.parseLong(required(properties, key));
        } catch (NumberFormatException exception) {
            throw new IOException("Invalid numeric value for " + key, exception);
        }
    }

    private static String required(Properties properties, String key) throws IOException {
        String value = properties.getProperty(key);
        if (value == null) throw new IOException("Save is missing required field: " + key);
        return value;
    }

    private static String encodeId(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String decodeId(String value) throws IOException {
        try {
            return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new IOException("Invalid encoded identifier in save", exception);
        }
    }

    private static void validateSlotId(String slotId) {
        if (slotId == null || !slotId.matches("[A-Za-z0-9][A-Za-z0-9 _-]{0,31}")) {
            throw new IllegalArgumentException("Save names must be 1-32 letters, numbers, spaces, '_' or '-'");
        }

    }

    private static Path defaultDirectory() {
        String configured = System.getProperty("greggame.saveDir");
        if (configured != null && !configured.isBlank()) return Path.of(configured);
        String appData = System.getenv("APPDATA");
        Path base = appData == null || appData.isBlank()
                ? Path.of(System.getProperty("user.home"), ".greggamereimagined")
                : Path.of(appData, "GregGameReimagined");
        return base.resolve("saves");
    }

    public record LoadResult(String slotId, boolean recoveredFromBackup) { }
    public record StartupResult(String slotId, boolean freshGame, boolean recoveredFromBackup, String warning) { }
    public enum SaveStage {
        SNAPSHOT,
        SERIALIZATION,
        PARTIAL_TEMPORARY_WRITE,
        PAYLOAD_FORCE,
        PAYLOAD_CLOSE,
        READ_BACK_VALIDATION,
        GENERATION_MOVE,
        COMMIT_RECORD_WRITE,
        COMMIT_RECORD_FORCE,
        COMMIT_RECORD_CLOSE,
        COMMIT_RECORD_MOVE,
        BEFORE_COMMIT_LOCK,
        CLEANUP_TEMPORARIES
    }
    @FunctionalInterface
    public interface SaveFailureInjector {
        void failAt(SaveStage stage) throws IOException;
    }
    @FunctionalInterface
    private interface IoSupplier<T> {
        T get() throws IOException;
    }
    private record LoadedSnapshot(GameSnapshot snapshot, boolean recovered, boolean migrationNeeded) { }
    private record CommittedSave(long generation, Properties properties) { }
    private record GenerationScan(List<CommittedSave> valid, List<String> errors, long latestGeneration) { }
    private record StructureSnapshot(int tier, String casingName, int casingCount, Map<String, Integer> parts) { }
    private record MachineSettingsSnapshot(int voltageTier, int maximumOperatingTier, int energyHatchTier,
                                           boolean overclockingEnabled, int maxParallel, String customName) { }
    private record ModifierSnapshot(String type, double multiplier, long constant) { }
    private record ModuleSnapshot(String name, List<ModifierSnapshot> modifiers) { }
    private record GameSnapshot(String name, Instant savedAt, long sequence, long energyBaseCapacity,
                                long energyCapacity, long energyStored,
                                long energyProduction, Map<String, Integer> quantities,
                                Map<String, Integer> toolTiers,
                                Map<String, StructureSnapshot> structures, Map<String, Integer> heatingCoils,
                                Map<String, List<ModuleSnapshot>> modules,
                                Map<String, MachineSettingsSnapshot> machineSettings,
                                Map<String, Map<String, Long>> fluidTanks,
                                List<AutoCraftingService.PatternSnapshot> patterns,
                                List<AutoCraftingService.RequestSnapshot> requests,
                                Map<String, Integer> generatorTicks, List<String> pinnedItemIds,
                                int tutorialStep, boolean tutorialComplete,
                                QuestService.ProgressSnapshot quests,
                                Map<String, List<String>> machineGroups) { }
}
