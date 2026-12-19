package de.stevee.greggame.presentation.terminal.render;

import de.stevee.greggame.domain.energy.Energy.VF;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.logging.Logger;

public final class DesktopAppearance {
    private static final Logger LOGGER = Logger.getLogger(DesktopAppearance.class.getName());
    private final Properties preferences = new Properties();
    private final Path file;
    private VF highest = VF.ULV;
    private VF grid = VF.ULV;
    private boolean developer;
    private volatile Look look = new Look(VF.ULV, VF.ULV);

    public DesktopAppearance() { this(null); }

    public DesktopAppearance(Path file) {
        this.file = file;
        if (file == null || !Files.exists(file)) return;
        try (var input = Files.newInputStream(file)) {
            preferences.load(input);
            VF remembered = tier("highest");
            if (remembered != null) highest = remembered;
        } catch (IOException | IllegalArgumentException exception) {
            preferences.clear();
            LOGGER.warning("Could not read appearance settings: " + exception.getMessage());
        }
        updateLook();
    }

    public Look look() { return look; }
    public VF grid() { return grid; }

    public boolean unlocked(VF tier) {
        return tier == null || developer || tier.ordinal() <= highest.ordinal();
    }

    public VF selected(Style style) {
        VF tier = tier(key(style));
        return unlocked(tier) ? tier : null;
    }

    public boolean refresh(VF voltage, boolean developerWorld) {
        if (grid == voltage && developer == developerWorld) return false;
        grid = voltage;
        developer = developerWorld;
        if (!unlocked(voltage)) {
            highest = voltage;
            preferences.setProperty("highest", highest.name());
            save();
        }
        updateLook();
        return true;
    }

    public boolean select(Style style, VF tier) {
        if (!unlocked(tier)) return false;
        if (selected(style) == tier) return true;
        if (tier == null) preferences.remove(key(style));
        else preferences.setProperty(key(style), tier.name());
        updateLook();
        save();
        return true;
    }

    private String key(Style style) {
        String key = style == Style.THEME ? "theme" : "artwork";
        return developer ? "developer." + key : key;
    }

    private VF tier(String key) {
        String value = preferences.getProperty(key);
        if (value == null) return null;
        try {
            return VF.valueOf(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private void updateLook() {
        VF theme = selected(Style.THEME);
        VF artwork = selected(Style.ARTWORK);
        look = new Look(theme == null ? grid : theme, artwork == null ? grid : artwork);
    }

    private void save() {
        if (file == null) return;
        Path temporary = null;
        try {
            Path directory = file.toAbsolutePath().getParent();
            Files.createDirectories(directory);
            temporary = Files.createTempFile(directory, "desktop-appearance-", ".tmp");
            try (var output = Files.newOutputStream(temporary)) {
                preferences.store(output, null);
            }
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            LOGGER.warning("Could not save appearance settings: " + exception.getMessage());
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException exception) {
                    LOGGER.warning("Could not remove temporary appearance settings: " + exception.getMessage());
                }
            }
        }
    }

    public enum Style { THEME, ARTWORK }
    public record Look(VF theme, VF artwork) {}
}
