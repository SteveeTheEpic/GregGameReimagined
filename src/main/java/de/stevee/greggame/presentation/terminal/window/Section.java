package de.stevee.greggame.presentation.terminal.window;

public enum Section {
    FARM("Farm"),
    QUESTBOOK("Questbook"),
    CRAFT("Crafts"),
    PROCESS("Process"),
    INVENTORY("Inventory"),
    ENERGY("Energy"),
    MACHINES("Machines"),
    SAVES("Save Slots"),
    AUTOCRAFT("Auto Crafting"),
    QUIT("Quit");

    private final String title;
    Section(String title) { this.title = title; }
    public String title() { return title; }
}
