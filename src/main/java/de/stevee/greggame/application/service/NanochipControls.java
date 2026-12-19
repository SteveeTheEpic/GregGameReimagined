package de.stevee.greggame.application.service;

import de.stevee.greggame.domain.item.Items;
import de.stevee.greggame.domain.machine.NanochipComplex;
import de.stevee.greggame.domain.machine.NanochipComplex.Command;
import de.stevee.greggame.domain.machine.NanochipModule;
import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.progression.Progression.Tier;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

public final class NanochipControls {
    private NanochipControls() {}

    public static List<Choice> programs() {
        return Arrays.stream(Tier.values()).map(tier -> new Choice(
                tier.getVoltage() + " · " + Progression.getInstance().circuit(tier).displayName(),
                Command.CIRCUIT, tier.name(), 0)).toList();
    }

    public static List<Choice> installation(int slot) {
        return Arrays.stream(NanochipModule.values()).map(type -> new Choice(
                type.title() + " · " + Items.NANOCHIP_MODULES.get(type).getAvailableQuantity() + " in stock",
                Command.INSTALL, type.name(), slot)).toList();
    }

    public static List<Choice> channels(int slot, Command direction) {
        return IntStream.range(0, NanochipComplex.COLORS.size())
                .mapToObj(color -> new Choice(NanochipComplex.COLORS.get(color), direction, Integer.toString(color), slot))
                .toList();
    }

    public static List<Choice> filters(int slot) {
        return Arrays.stream(NanochipModule.Packet.values())
                .map(packet -> new Choice(packet.name(), Command.FILTER, packet.name(), slot)).toList();
    }

    public record Choice(String label, Command command, String argument, int value) {}
}
