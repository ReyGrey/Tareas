package dev.rstexturs.boss;

import java.util.Locale;

/** Cuándo se ejecuta una habilidad. */
public enum Trigger {
    /** Al aparecer el jefe. */
    SPAWN,
    /** Cada 'interval' ticks mientras tenga un objetivo (o siempre, con 'need-target: false'). */
    TIMER,
    /** Cuando el jefe golpea a alguien cuerpo a cuerpo. El objetivo 'target' es la víctima. */
    ATTACK,
    /** Cuando el jefe recibe daño. El objetivo 'target' es quien le golpeó. */
    DAMAGED,
    /** Al entrar en una fase (campo 'phase'). */
    PHASE,
    /** Al morir. */
    DEATH,
    /** Cuando el jefe elige un objetivo nuevo. */
    TARGET;

    static Trigger parse(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim().toUpperCase(Locale.ROOT).replace('-', '_');
        return switch (s) {
            case "ONSPAWN", "ON_SPAWN" -> SPAWN;
            case "ONTIMER", "ON_TIMER", "INTERVAL" -> TIMER;
            case "ONATTACK", "ON_ATTACK" -> ATTACK;
            case "ONDAMAGED", "ON_DAMAGED", "HURT" -> DAMAGED;
            case "ONPHASE", "ON_PHASE" -> PHASE;
            case "ONDEATH", "ON_DEATH" -> DEATH;
            case "ONTARGET", "ON_TARGET" -> TARGET;
            default -> {
                try {
                    yield valueOf(s);
                } catch (IllegalArgumentException ex) {
                    yield null;
                }
            }
        };
    }
}
