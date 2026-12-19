package de.stevee.greggame.domain.machine;

import static de.stevee.greggame.shared.util.StreamLists.toReadOnlyList;

import de.stevee.greggame.domain.state.GameStateLock;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MachineGroups {
    private static final LinkedHashMap<String, String> GROUP_BY_MACHINE = new LinkedHashMap<>();
    private static final LinkedHashMap<String, String> GROUP_NAMES = new LinkedHashMap<>();

    private MachineGroups() { }

    public enum Kind { CUSTOM, REPEAT, OTHER }

    public record Group(Kind kind, String title) {
        public static final Group REPEAT = new Group(Kind.REPEAT, "Ungrouped repeat machines");
        public static final Group OTHER = new Group(Kind.OTHER, "Other ungrouped machines");
        public static Group named(String name) { return new Group(Kind.CUSTOM, name); }
    }

    public static Map<Group, List<Machine>> browse(List<Machine> machines) {
        Map<Group, List<Machine>> groups = new LinkedHashMap<>();
        synchronized (GameStateLock.LOCK) {
            for (String name : names()) groups.put(Group.named(name), new ArrayList<>());
            groups.put(Group.REPEAT, new ArrayList<>());
            groups.put(Group.OTHER, new ArrayList<>());
            for (Machine machine : machines) {
                String name = GROUP_BY_MACHINE.get(machine.id());
                Group group = name != null ? Group.named(name)
                        : machine.getRepeatRecipeId().isEmpty() ? Group.OTHER : Group.REPEAT;
                groups.get(group).add(machine);
            }
        }
        return groups;
    }

    public static Map<String, List<String>> snapshot() {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        synchronized (GameStateLock.LOCK) {
            GROUP_NAMES.forEach((key, groupName) -> groups.put(groupName, new ArrayList<>()));
            GROUP_BY_MACHINE.forEach((machineId, groupName) -> {
                if (MachineRegistry.instanceById(machineId) != null) groups.get(groupName).add(machineId);
            });
        }
        groups.replaceAll((name, members) -> List.copyOf(members));
        return Map.copyOf(groups);
    }

    public static List<String> names() {
        synchronized (GameStateLock.LOCK) {
            return GROUP_NAMES.values().stream().sorted(String.CASE_INSENSITIVE_ORDER).collect(toReadOnlyList());
        }
    }

    public static List<Machine> machines(String groupName) {
        if (groupName == null) return List.of();
        return browse(MachineRegistry.allInstances()).getOrDefault(Group.named(groupName), List.of());
    }

    public static String groupFor(String machineId) {
        synchronized (GameStateLock.LOCK) {
            return GROUP_BY_MACHINE.get(machineId);
        }
    }

    public static void create(String groupName) {
        synchronized (GameStateLock.LOCK) {
            String normalized = normalize(groupName);
            if (normalized.isEmpty()) throw new IllegalArgumentException("Machine group name cannot be empty");
            if (findName(normalized) != null) {
                throw new IllegalArgumentException("A machine group with that name already exists");
            }
            GROUP_NAMES.put(normalized.toLowerCase(Locale.ROOT), normalized);
        }
    }

    public static void assign(String machineId, String groupName) {
        synchronized (GameStateLock.LOCK) {
            if (MachineRegistry.instanceById(machineId) == null) {
                throw new IllegalArgumentException("Only owned machine instances can be grouped");
            }
            String normalized = normalize(groupName);
            if (normalized.isEmpty()) GROUP_BY_MACHINE.remove(machineId);
            else {
                String key = normalized.toLowerCase(Locale.ROOT);
                GROUP_NAMES.putIfAbsent(key, normalized);
                GROUP_BY_MACHINE.put(machineId, GROUP_NAMES.get(key));
            }
        }
    }

    public static void rename(String oldName, String newName) {
        synchronized (GameStateLock.LOCK) {
            String existing = findName(oldName);
            if (existing == null) throw new IllegalArgumentException("Machine group does not exist: " + oldName);
            String normalized = normalize(newName);
            if (normalized.isEmpty()) throw new IllegalArgumentException("Machine group name cannot be empty");
            String conflict = findName(normalized);
            if (conflict != null && !conflict.equals(existing)) {
                throw new IllegalArgumentException("A machine group with that name already exists");
            }
            GROUP_NAMES.remove(existing.toLowerCase(Locale.ROOT));
            GROUP_NAMES.put(normalized.toLowerCase(Locale.ROOT), normalized);
            GROUP_BY_MACHINE.replaceAll((machineId, name) -> name.equals(existing) ? normalized : name);
        }
    }

    public static void delete(String name) {
        synchronized (GameStateLock.LOCK) {
            String existing = findName(name);
            if (existing == null) return;
            GROUP_BY_MACHINE.entrySet().removeIf(entry -> entry.getValue().equals(existing));
            GROUP_NAMES.remove(existing.toLowerCase(Locale.ROOT));
        }
    }

    public static void restore(Map<String, List<String>> groups) {
        synchronized (GameStateLock.LOCK) {
            GROUP_BY_MACHINE.clear();
            GROUP_NAMES.clear();
            if (groups == null) return;
            groups.forEach((name, machineIds) -> {
                String normalized;
                try {
                    normalized = normalize(name);
                } catch (IllegalArgumentException exception) {
                    return;
                }
                if (normalized.isEmpty() || findName(normalized) != null || machineIds == null) return;
                GROUP_NAMES.put(normalized.toLowerCase(Locale.ROOT), normalized);
                for (String machineId : machineIds) {
                    if (MachineRegistry.instanceById(machineId) != null) {
                        GROUP_BY_MACHINE.put(machineId, normalized);
                    }
                }
            });
        }
    }

    private static String findName(String name) {
        return name == null ? null : GROUP_NAMES.get(name.trim().toLowerCase(Locale.ROOT));
    }

    private static String normalize(String name) {
        String normalized = name == null ? "" : name.trim();
        if (normalized.length() > 48 || normalized.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Machine group names must be at most 48 characters");
        }
        return normalized;
    }
}
