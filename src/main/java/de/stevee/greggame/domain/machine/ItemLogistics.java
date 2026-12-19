package de.stevee.greggame.domain.machine;

import de.stevee.greggame.domain.item.Item;
import de.stevee.greggame.domain.item.ItemBuffer;
import de.stevee.greggame.domain.item.ItemRegistry;
import de.stevee.greggame.domain.quest.QuestService;
import de.stevee.greggame.domain.state.GameStateLock;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Player-configured item transport links between machine buffers and shared inventory. */
public final class ItemLogistics {
    public static final String INVENTORY = "@inventory";
    public static final int MAX_RATE_PER_TICK = 64;
    private static final LinkedHashMap<String, Link> LINKS = new LinkedHashMap<>();
    private static final LinkedHashMap<String, String> LAST_STATUS = new LinkedHashMap<>();

    private ItemLogistics() { }

    public static void configure(String sourceId, String destinationId, Item item, int rate) {
        synchronized (GameStateLock.LOCK) {
            Objects.requireNonNull(item, "Item is required");
            if (ItemRegistry.get(item.id()) != item || sourceId == null || destinationId == null
                    || sourceId.equals(destinationId) || sourceId.equals(INVENTORY) && destinationId.equals(INVENTORY)
                    || !validEndpoint(sourceId) || !validEndpoint(destinationId)
                    || rate < 0 || rate > MAX_RATE_PER_TICK) {
                throw new IllegalArgumentException("Invalid item transport link");
            }
            String id = key(sourceId, destinationId, item.id());
            if (rate == 0) {
                LINKS.remove(id);
                LAST_STATUS.remove(id);
                return;
            }
            LINKS.put(id, new Link(sourceId, destinationId, item, rate));
            LAST_STATUS.put(id, "Waiting for first transfer");
        }
    }

    public static void tick() {
        synchronized (GameStateLock.LOCK) {
            List<Transfer> questTransfers = new java.util.ArrayList<>();
            for (Map.Entry<String, Link> entry : LINKS.entrySet()) {
                Link link = entry.getValue();
                if (!validEndpoint(link.sourceId()) || !validEndpoint(link.destinationId())) {
                    LAST_STATUS.put(entry.getKey(), "Disconnected · endpoint machine is missing");
                    continue;
                }
                Machine source = machine(link.sourceId());
                Machine destination = machine(link.destinationId());
                if (source != null && !source.isItemLogisticsEnabled()
                        || destination != null && !destination.isItemLogisticsEnabled()) {
                    LAST_STATUS.put(entry.getKey(), "Paused · enable item logistics at connected machines");
                    continue;
                }
                int moved = transfer(link);
                if (moved > 0) {
                    ProductionStatistics.recordTransfer(link.sourceId(), link.destinationId(), link.item(), moved);
                    LAST_STATUS.put(entry.getKey(), "Moving %d/t · %d moved this tick".formatted(link.rate(), moved));
                    if (source != null && destination != null) {
                        questTransfers.add(new Transfer(source.getDefinition(), destination.getDefinition(),
                                link.item(), moved));
                    }
                } else {
                    LAST_STATUS.put(entry.getKey(), diagnose(link));
                }
            }
            QuestService.getInstance().recordItemLogisticsTransfers(questTransfers);
        }
    }

    public static List<LinkSnapshot> linksFor(Machine machine) {
        synchronized (GameStateLock.LOCK) {
            return LINKS.entrySet().stream()
                    .filter(entry -> entry.getValue().sourceId().equals(machine.id())
                            || entry.getValue().destinationId().equals(machine.id()))
                    .map(entry -> new LinkSnapshot(entry.getValue().sourceId(), entry.getValue().destinationId(),
                            entry.getValue().item().id(), entry.getValue().rate(),
                            LAST_STATUS.getOrDefault(entry.getKey(), diagnose(entry.getValue()))))
                    .sorted(Comparator.comparing(LinkSnapshot::itemId, String.CASE_INSENSITIVE_ORDER)
                            .thenComparing(LinkSnapshot::sourceId).thenComparing(LinkSnapshot::destinationId))
                    .toList();
        }
    }

    public static String endpointName(String id) {
        if (INVENTORY.equals(id)) return "Shared inventory";
        Machine machine = machine(id);
        return machine == null ? "Missing machine" : machine.displayName();
    }

    public static String questTransferTarget(Machine source, Machine destination, Item item) {
        Objects.requireNonNull(source, "Source machine is required");
        Objects.requireNonNull(destination, "Destination machine is required");
        Objects.requireNonNull(item, "Transferred item is required");
        return source.getDefinition().id() + "|" + destination.getDefinition().id() + "|" + item.id();
    }

    public static int copyRoutes(Machine donor, Machine target) {
        synchronized (GameStateLock.LOCK) {
            if (donor == target || donor.getRepeatRecipeId().isEmpty()
                    || !donor.getRepeatRecipeId().equals(target.getRepeatRecipeId())
                    || machine(donor.id()) != donor || machine(target.id()) != target) {
                throw new IllegalArgumentException("Select two owned machines running the same repeating recipe");
            }
            int copied = 0;
            for (LinkSnapshot link : linksFor(donor)) {
                String source = link.sourceId().equals(donor.id()) ? target.id() : link.sourceId();
                String destination = link.destinationId().equals(donor.id()) ? target.id() : link.destinationId();
                if (source.equals(destination) || !validEndpoint(source) || !validEndpoint(destination)
                        || LINKS.containsKey(key(source, destination, link.itemId()))) continue;
                configure(source, destination, ItemRegistry.get(link.itemId()), link.rate());
                copied++;
            }
            return copied;
        }
    }

    public static List<LinkSnapshot> overview() {
        synchronized (GameStateLock.LOCK) {
            return LINKS.entrySet().stream().map(entry -> {
                Link link = entry.getValue();
                return new LinkSnapshot(link.sourceId(), link.destinationId(), link.item().id(), link.rate(),
                        LAST_STATUS.getOrDefault(entry.getKey(), "Waiting for first transfer"));
            }).toList();
        }
    }

    public static List<LinkSnapshot> snapshot() {
        synchronized (GameStateLock.LOCK) {
            return LINKS.values().stream()
                    .filter(link -> validEndpoint(link.sourceId()) && validEndpoint(link.destinationId()))
                    .map(link -> new LinkSnapshot(link.sourceId(), link.destinationId(),
                    link.item().id(), link.rate(), ""))
                    .sorted(Comparator.comparing(LinkSnapshot::sourceId).thenComparing(LinkSnapshot::destinationId)
                            .thenComparing(LinkSnapshot::itemId)).toList();
        }
    }

    public static void restore(List<LinkSnapshot> snapshot) {
        synchronized (GameStateLock.LOCK) {
            LINKS.clear();
            LAST_STATUS.clear();
            for (LinkSnapshot saved : snapshot) {
                Item item = ItemRegistry.get(saved.itemId());
                if (item == null) throw new IllegalArgumentException("Unknown transported item: " + saved.itemId());
                configure(saved.sourceId(), saved.destinationId(), item, saved.rate());
            }
        }
    }

    public static void clear() {
        synchronized (GameStateLock.LOCK) { LINKS.clear(); LAST_STATUS.clear(); }
    }

    private static int transfer(Link link) {
        Item item = link.item();
        int amount = link.rate();
        boolean sourceInventory = INVENTORY.equals(link.sourceId());
        boolean destinationInventory = INVENTORY.equals(link.destinationId());
        Machine source = machine(link.sourceId());
        Machine destination = machine(link.destinationId());
        if (sourceInventory && destination != null) return destination.getItemInputBuffer().transferFromInventory(item, amount);
        if (source != null && destinationInventory) return source.getItemOutputBuffer().transferToInventory(item, amount);
        if (source != null && destination != null) {
            return source.getItemOutputBuffer().transferTo(destination.getItemInputBuffer(), item, amount);
        }
        return 0;
    }

    private static String diagnose(Link link) {
        Item item = link.item();
        if (!validEndpoint(link.sourceId()) || !validEndpoint(link.destinationId())) {
            return "Disconnected · endpoint machine is missing";
        }
        Machine source = machine(link.sourceId());
        Machine destination = machine(link.destinationId());
        int available = INVENTORY.equals(link.sourceId()) ? item.getAvailableQuantity()
                : source.getItemOutputBuffer().available(item);
        if (available == 0) return "Waiting · no " + item.displayName() + " at source";
        int room = INVENTORY.equals(link.destinationId()) ? item.getAvailableOutputCapacity()
                : destination.getItemInputBuffer().availableCapacity();
        if (room == 0) return "Stalled · destination buffer is full";
        return "Ready · up to %d %s/t".formatted(link.rate(), item.displayName());
    }

    private static boolean validEndpoint(String id) {
        Machine endpoint = machine(id);
        return INVENTORY.equals(id) || endpoint != null && endpoint.getRole() == MachineRole.PRODUCTION;
    }
    private static Machine machine(String id) { return INVENTORY.equals(id) ? null : MachineRegistry.instanceById(id); }
    private static String key(String source, String destination, String itemId) {
        return source + "\u0000" + destination + "\u0000" + itemId;
    }

    private record Link(String sourceId, String destinationId, Item item, int rate) { }
    public record Transfer(Machine source, Machine destination, Item item, long quantity) { }
    public record LinkSnapshot(String sourceId, String destinationId, String itemId, int rate, String status) { }
}
