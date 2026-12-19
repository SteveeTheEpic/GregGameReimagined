package de.stevee.greggame.application.service;

import de.stevee.greggame.domain.progression.Progression;
import de.stevee.greggame.domain.energy.Energy.VF;

public final class VoltageProgress {
    private VoltageProgress() { }

    public static String summary() {
        return summary(Progression.networkVoltage());
    }

    public static String summary(VF current) {
        var next = Progression.nextNetworkVoltage(current);
        String tier = "Voltage tier: %s (%d EU)".formatted(current, current.getVoltage());
        return next == null ? tier + " | Maximum tier" : tier + " | Next: " + next;
    }
}
