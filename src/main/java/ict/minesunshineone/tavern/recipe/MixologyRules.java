package ict.minesunshineone.tavern.recipe;

import ict.minesunshineone.kaleidoscope.effect.EffectProfiles.Effect;
import java.util.*;

/** The original release windows and CocktailEffectHelper's seconds-based merge. */
public final class MixologyRules {
    public enum Result { NONE, MYSTERY, SIGNATURE, RECIPE }
    private MixologyRules() { }
    public static Result result(int ticks) {
        if (ticks < 19) return Result.NONE;
        if (ticks < 69) return Result.MYSTERY;
        if (ticks < 89) return Result.SIGNATURE;
        if (ticks < 99) return Result.RECIPE;
        return Result.MYSTERY;
    }
    public static List<Effect> merge(List<Effect> ingredients) {
        Map<String, List<Effect>> grouped = new LinkedHashMap<>();
        for (Effect effect : ingredients) grouped.computeIfAbsent(effect.id(), ignored -> new ArrayList<>()).add(effect);
        List<Effect> result = new ArrayList<>();
        for (var group : grouped.entrySet()) {
            int seconds = 0, amplifier = 0;
            double probability = 0;
            for (Effect effect : group.getValue()) {
                seconds = Math.addExact(seconds, effect.ticks() / 20);
                amplifier = Math.max(amplifier, effect.amplifier());
                probability = Math.max(probability, effect.probability());
            }
            int ticks = Math.max(1, Math.multiplyExact((int) (seconds * 1.2f), 20));
            result.add(new Effect(group.getKey(), ticks, amplifier, probability));
        }
        return List.copyOf(result);
    }
    public static int mixColors(List<Integer> colors) {
        if (colors.isEmpty()) return 0xffffff;
        long red = 0, green = 0, blue = 0;
        for (int color : colors) { red += color >> 16 & 255; green += color >> 8 & 255; blue += color & 255; }
        return (int) (red / colors.size()) << 16 | (int) (green / colors.size()) << 8 | (int) (blue / colors.size());
    }
}
