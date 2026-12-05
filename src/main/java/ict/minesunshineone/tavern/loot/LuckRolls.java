package ict.minesunshineone.tavern.loot;

import java.util.*;
import java.util.function.*;

/** Source order: one chance draw per level, then raw reroll; only the first stack of each new item type survives. */
final class LuckRolls {
    private LuckRolls() { }
    static <T,K> List<T> bonus(Set<K> original,Set<Object> visiting,int amplifier,float chance,DoubleSupplier random,
                              Consumer<Consumer<T>> roll,Function<T,K> itemType) {
        if (amplifier<0 || !Float.isFinite(chance) || chance<0 || chance>1) throw new IllegalArgumentException("Invalid luck loot rule");
        Set<K> seen=new HashSet<>(original); List<T> extra=new ArrayList<>();
        Consumer<T> collect=stack->{ K type=itemType.apply(stack); if (type!=null && seen.add(type)) extra.add(stack); };
        Set<Object> previous=Set.copyOf(visiting);
        try {
            for (int i=0;i<Math.min((long)amplifier+1,5);i++) if (random.getAsDouble()<chance) roll.accept(collect);
        } catch(RuntimeException|Error error) {
            visiting.clear(); visiting.addAll(previous); // Native raw generation leaves visited markers behind when a pool throws.
            throw error;
        }
        return extra;
    }
}
