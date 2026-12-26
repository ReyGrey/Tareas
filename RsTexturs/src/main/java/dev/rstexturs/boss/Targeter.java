package dev.rstexturs.boss;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;

/**
 * A quién afecta una habilidad.
 * <ul>
 *   <li>self: el propio jefe.</li>
 *   <li>target: el objetivo del jefe (o quien activó la habilidad en ATTACK/DAMAGED).</li>
 *   <li>nearby: jugadores en 'radius' bloques.</li>
 *   <li>random: 'amount' jugadores al azar en 'radius' bloques.</li>
 *   <li>all: todos los jugadores que ven la barra del jefe.</li>
 * </ul>
 */
final class Targeter {
    enum Type { SELF, TARGET, NEARBY, RANDOM, ALL }

    private final Type type;
    private final double radius;
    private final int amount;

    private Targeter(Type type, double radius, int amount) {
        this.type = type;
        this.radius = radius;
        this.amount = amount;
    }

    static Targeter parse(Params p) {
        String raw = p.string("targeter", "target").trim().toUpperCase(Locale.ROOT);
        Type type;
        try {
            type = Type.valueOf(raw.startsWith("@") ? raw.substring(1) : raw);
        } catch (IllegalArgumentException ex) {
            p.error("targeter '" + raw.toLowerCase(Locale.ROOT) + "' no existe (usa self, target, nearby, random o all)");
            type = Type.TARGET;
        }
        double radius = Math.max(0.5, Math.min(128, p.number("radius", 10)));
        int amount = Math.max(1, p.integer("amount", 1));
        return new Targeter(type, radius, amount);
    }

    static Targeter self() {
        return new Targeter(Type.SELF, 0, 1);
    }

    List<LivingEntity> resolve(BossInstance boss, LivingEntity trigger) {
        LivingEntity entity = boss.getEntity();
        return switch (this.type) {
            case SELF -> List.of(entity);
            case TARGET -> {
                LivingEntity target = trigger;
                if (target == null && entity instanceof Mob mob) {
                    target = mob.getTarget();
                }
                yield target != null && target.isValid() && !target.isDead() ? List.of(target) : List.of();
            }
            case NEARBY -> new ArrayList<>(nearbyPlayers(boss, this.radius));
            case RANDOM -> {
                List<LivingEntity> players = new ArrayList<>(nearbyPlayers(boss, this.radius));
                Collections.shuffle(players);
                yield players.subList(0, Math.min(this.amount, players.size()));
            }
            case ALL -> new ArrayList<>(nearbyPlayers(boss, boss.getDefinition().bossBarRange()));
        };
    }

    static List<Player> nearbyPlayers(BossInstance boss, double radius) {
        LivingEntity entity = boss.getEntity();
        List<Player> out = new ArrayList<>();
        double r2 = radius * radius;
        for (Player player : entity.getWorld().getPlayers()) {
            if (player.getGameMode() != GameMode.SPECTATOR && player.getGameMode() != GameMode.CREATIVE
                && !player.isDead() && player.getLocation().distanceSquared(entity.getLocation()) <= r2) {
                out.add(player);
            }
        }
        return out;
    }
}
