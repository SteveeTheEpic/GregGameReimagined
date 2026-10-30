package de.stevee.greggame.domain.machine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class MachineGroups {
    private static final LinkedHashMap<String, String> GROUP_BY_MACHINE = new LinkedHashMap<>();
    private static final LinkedHashMap<String, String> GROUP_NAMES = new LinkedHashMap<>();

    private MachineGroups() { }

    public static synchronized Map<String, List<String>> snapshot() {
        Map<String, List<String>> groups = new LinkedHashMap<>();
        GROUP_NAMES.forEach((key, groupName) -> groups.put(groupName, new ArrayList<>()));
        GROUP_BY_MACHINE.forEach((machineId, groupName) ->
                groups.computeIfAbsent(groupName, ignored -> new ArrayList<>()).add(machineId));
        Map<String, List<String>> immutable = new LinkedHashMap<>();
        groups.forEach((name, machineIds) -> immutable.put(name, List.copyOf(machineIds)));
        return Map.copyOf(immutable);
    }

    public static synchronized List<String> names() {
        return GROUP_NAMES.values().stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    public static synchronized List<Machine> machines(String groupName) {
        if (groupName == null) return List.of();
        return GROUP_BY_MACHINE.entrySet().stream()
                .filter(entry -> entry.getValue().equals(groupName))
                .map(entry -> MachineRegistry.instanceById(entry.getKey()))
                .filter(Objects::nonNull)
                .toList();
    }

    public static synchronized String groupFor(String machineId) {
        return GROUP_BY_MACHINE.get(machineId);
    }

    public static synchronized void create(String groupName) {
        String normalized = normalize(groupName);
        if (normalized.isEmpty()) throw new IllegalArgumentException("Machine group name cannot be empty");
        if (findName(normalized) != null) {
            throw new IllegalArgumentException("A machine group with that name already exists");
        }
        GROUP_NAMES.put(normalized.toLowerCase(Locale.ROOT), normalized);
    }

    public static synchronized void assign(String machineId, String groupName) {
        Machine machine = MachineRegistry.instanceById(machineId);
        if (machine == null) throw new IllegalArgumentException("Only owned machine instances can be grouped");
        String normalized = normalize(groupName);
        if (normalized.isEmpty()) GROUP_BY_MACHINE.remove(machineId);
        else {
            GROUP_NAMES.putIfAbsent(normalized.toLowerCase(Locale.ROOT), normalized);
            normalized = GROUP_NAMES.get(normalized.toLowerCase(Locale.ROOT));
            GROUP_BY_MACHINE.put(machineId, normalized);
        }
    }

    public static synchronized void rename(String oldName, String newName) {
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
        GROUP_BY_MACHINE.replaceAll((_, name) -> name.equals(existing) ? normalized : name);
    }

    public static synchronized void delete(String name) {
        String existing = findName(name);
        if (existing == null) return;
        GROUP_BY_MACHINE.entrySet().removeIf(entry -> entry.getValue().equals(existing));
        GROUP_NAMES.remove(existing.toLowerCase(Locale.ROOT));
    }

    public static synchronized void restore(Map<String, List<String>> groups) {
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

    private static String findName(String name) {
        if (name == null) return null;
        String key = name.trim().toLowerCase(Locale.ROOT);
        return GROUP_NAMES.values().stream()
                .filter(value -> value.toLowerCase(Locale.ROOT).equals(key))
                .findFirst().orElse(null);
    }

    private static String normalize(String name) {
        String normalized = name == null ? "" : name.trim();
        if (normalized.length() > 48 || normalized.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Machine group names must be at most 48 characters");
        }
        return normalized;
    }
}
