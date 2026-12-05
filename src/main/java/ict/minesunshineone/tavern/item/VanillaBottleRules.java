package ict.minesunshineone.tavern.item;

/** Mirrors VanillaBottlePlaceEvent: the source treats empty/base-water potions as water bottles. */
public final class VanillaBottleRules {
    private VanillaBottleRules() { }
    public static String block(String item, boolean water) {
        return switch (item) {
            case "minecraft:potion" -> water ? "water_bottle" : "potion_bottle";
            case "minecraft:honey_bottle" -> "honey_bottle";
            case "minecraft:dragon_breath" -> "dragon_breath_bottle";
            case "minecraft:experience_bottle" -> "xp_bottle";
            default -> null;
        };
    }
}
