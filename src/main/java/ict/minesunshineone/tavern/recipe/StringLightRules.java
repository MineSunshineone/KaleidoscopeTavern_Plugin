package ict.minesunshineone.tavern.recipe;

import net.momirealms.craftengine.core.util.Direction;
import java.util.Set;

public final class StringLightRules {
    public static final String PREFIX = "kaleidoscope_tavern:string_lights_";
    public static final Set<String> COLORS = Set.of("white", "light_gray", "gray", "black", "brown", "red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "purple", "magenta", "pink");
    private StringLightRules() { }
    public static String target(String dye) {
        if (!dye.startsWith("minecraft:") || !dye.endsWith("_dye")) return null;
        String color = dye.substring(10, dye.length() - 4); return COLORS.contains(color) ? PREFIX + color : null;
    }
    public static boolean light(String id) { return id.startsWith(PREFIX) && (id.equals(PREFIX + "colorless") || COLORS.contains(id.substring(PREFIX.length()))); }
    public static String facing(float yaw) { return switch (Math.floorMod(Math.round(yaw / 90), 4)) { case 0 -> "south"; case 1 -> "west"; case 2 -> "north"; default -> "east"; }; }
    public static double[] outline(Direction facing){return switch(facing){
        case NORTH->new double[]{0,4,10,16,16,16};case SOUTH->new double[]{0,4,0,16,16,6};
        case EAST->new double[]{0,4,0,6,16,16};case WEST->new double[]{10,4,0,16,16,16};
        default->throw new IllegalArgumentException("String lights require horizontal facing");
    };}
}
