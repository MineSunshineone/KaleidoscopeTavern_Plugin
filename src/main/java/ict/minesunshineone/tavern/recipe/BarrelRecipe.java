package ict.minesunshineone.tavern.recipe;

import ict.minesunshineone.kaleidoscope.recipe.StationRecipe;
import java.util.List;
import java.util.Set;

public record BarrelRecipe(String id, String fluid, List<Set<String>> ingredients, Set<String> carriers, String result, int unitTime) {
    public BarrelRecipe {
        ingredients = ingredients.stream().map(Set::copyOf).toList();
        carriers = Set.copyOf(carriers);
        // Empty resolved tags must retain the recipe's result and block matching/claiming.
        if (id.isBlank() || fluid.isBlank() || result.isBlank() || ingredients.size() > 4
                || unitTime < 1 || unitTime > Integer.MAX_VALUE / 6) throw new IllegalArgumentException("Invalid barrel recipe: " + id);
    }
    public boolean matches(String inputFluid, List<String> input) { return fluid.equals(inputFluid) && StationRecipe.matches(ingredients, input); }
    public static int yield(List<Integer> amounts) { return Math.min(16, amounts.stream().filter(amount -> amount > 0).mapToInt(Integer::intValue).min().orElse(16)); }
}
