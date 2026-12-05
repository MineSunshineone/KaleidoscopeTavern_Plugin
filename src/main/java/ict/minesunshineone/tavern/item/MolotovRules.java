package ict.minesunshineone.tavern.item;

import java.util.*;
import java.util.function.DoubleSupplier;

/** The actual source loops stop at +/-3; the comment's extra two blocks do not extend those loops. */
public final class MolotovRules {
    public record Column(int x, int z) { }
    private MolotovRules() { }
    public static boolean canThrow(int ticks) { return ticks >= 10; }
    public static double probability(int x, int z) {
        if (x < -3 || x > 3 || z < -3 || z > 3) return 0;
        int squared = x * x + z * z;
        if (squared <= 9) return 1;
        double overshoot = Math.sqrt(squared) - 3;
        return overshoot > 2 ? 0 : (1f - (float) overshoot / 2f) * .6f;
    }
    public static List<Column> columns(DoubleSupplier random) {
        List<Column> columns = new ArrayList<>();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            double chance = probability(x, z);
            if (chance == 1 || random.getAsDouble() < chance) columns.add(new Column(x, z));
        }
        return List.copyOf(columns);
    }
}
