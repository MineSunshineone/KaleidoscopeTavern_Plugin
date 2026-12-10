package ict.minesunshineone.tavern.effect;

import org.bukkit.entity.Player;

/** Bind once; client-controlled entities do not expose their client velocity through server getDeltaMovement. */
final class MovementNative {
    private MovementNative() { }

    static void validate() {
        EffectCompatBridge.INSTANCE.validateMovement();
    }

    static boolean moved(Player player) {
        return EffectCompatBridge.INSTANCE.playerMoved(player);
    }

    static MovementRules.Motion known(Player player) {
        return EffectCompatBridge.INSTANCE.knownMovement(player);
    }

    static float power(Player player) {
        return EffectCompatBridge.INSTANCE.jumpPower(player);
    }

    static void boat(Player player, int id, MovementRules.Motion velocity) {
        EffectCompatBridge.INSTANCE.sendEntityMotion(player, id, velocity);
    }
}
