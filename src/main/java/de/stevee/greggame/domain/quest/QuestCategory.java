package de.stevee.greggame.domain.quest;

public enum QuestCategory {
    ESSENTIALS("Essentials"),
    STEAM("Steam Age"),
    PROGRESSION("Progression"),
    POWER("Power"),
    MATERIALS("Materials & Processing"),
    ELECTRONICS("Electronics"),
    EXTRACTION("Resource Production"),
    CONTRACTS("Industrial Contracts"),
    MULTIBLOCKS("Multiblocks"),
    AUTOMATION("Automation"),
    STARGATE("Stargate Project");

    private final String title;

    QuestCategory(String title) { this.title = title; }

    public String title() { return title; }

    public static QuestCategory of(QuestDefinition quest) {
        String id = quest.id();
        if (id.endsWith("-fuel")) return POWER;
        if (id.startsWith("side.") && quest.chapterId().startsWith("tier-")) {
            if (id.endsWith("-extraction")) return EXTRACTION;
            if (id.endsWith("-supply")) return CONTRACTS;
        }
        if (id.equals("side.nanochip-complex") || id.equals("side.nano-forge")) return MULTIBLOCKS;
        return switch (quest.chapterId()) {
            case "first-steps", "logistics" -> ESSENTIALS;
            case "steam-age" -> STEAM;
            case "power-generation", "endgame-power" -> POWER;
            case "materials", "chemistry", "metallurgy", "platinum-group", "naquadah" -> MATERIALS;
            case "electronics" -> ELECTRONICS;
            case "multiblocks" -> MULTIBLOCKS;
            case "automation" -> AUTOMATION;
            case "stargate" -> STARGATE;
            case "prospecting" -> EXTRACTION;
            default -> PROGRESSION;
        };
    }
}
