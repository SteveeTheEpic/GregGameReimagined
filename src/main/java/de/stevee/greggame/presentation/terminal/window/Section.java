package de.stevee.greggame.presentation.terminal.window;

public enum Section {
    FARM("Farm"),
    QUESTBOOK("Questbook"),
    CRAFT("Crafts"),
    PROCESS("Process"),
    PRODUCTION("Production"),
    INVENTORY("Inventory"),
    ENERGY("Energy"),
    MACHINES("Machines"),
    SAVES("Save Slots"),
    AUTOCRAFT("Auto Crafting"),
    SETTINGS("Settings"),
    QUIT("Quit");

    private final String title;
    Section(String title) { this.title = title; }
    public String title() { return title; }
}
