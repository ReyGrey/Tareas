package dev.rstexturs.boss;

import dev.rstexturs.config.Messages;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.DragonFireball;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.ShulkerBullet;
import org.bukkit.entity.SmallFireball;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.WitherSkull;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Mecánicas de las habilidades. Cada bloque del yml lleva 'type:' y sus parámetros. */
final class Mechanics {
    /** Una acción sobre los objetivos de la habilidad. */
    interface Mechanic {
        void run(BossInstance boss, List<LivingEntity> targets, LivingEntity trigger);

        /** Ticks que hay que esperar antes de la siguiente mecánica (solo 'delay'). */
        default int delayTicks() {
            return 0;
        }

        /** Si no es null, esta mecánica usa su propio targeter en lugar del de la habilidad. */
        default Targeter targeter() {
            return null;
        }
    }

    static final List<String> TYPES = List.of(
        "message", "actionbar", "title", "sound", "particle", "damage", "heal", "potion", "ignite", "knockback",
        "pull", "leap", "teleport", "lightning", "explosion", "shoot", "summon", "command", "animation", "delay");

    private Mechanics() {
    }

    static Mechanic parse(Params p) {
        String type = p.required("type");
        if (type == null) {
            return null;
        }
        Mechanic m = switch (type.trim().toLowerCase(Locale.ROOT)) {
            case "message" -> message(p);
            case "actionbar" -> actionbar(p);
            case "title" -> title(p);
            case "sound" -> sound(p);
            case "particle" -> particle(p);
            case "damage" -> damage(p);
            case "heal" -> heal(p);
            case "potion" -> potion(p);
            case "ignite" -> ignite(p);
            case "knockback" -> knockback(p, false);
            case "pull" -> knockback(p, true);
            case "leap" -> leap(p);
            case "teleport" -> teleport(p);
            case "lightning" -> lightning(p);
            case "explosion" -> explosion(p);
            case "shoot" -> shoot(p);
            case "summon" -> summon(p);
            case "command" -> command(p);
            case "animation" -> animation(p);
            case "delay" -> delay(p);
            default -> {
                p.error("tipo de mecánica '" + type + "' no existe. Tipos: " + String.join(", ", TYPES));
                yield null;
            }
        };
        if (m == null || !p.has("targeter")) {
            return m;
        }
        Targeter own = Targeter.parse(p);
        Mechanic base = m;
        return new Mechanic() {
            @Override
            public void run(BossInstance boss, List<LivingEntity> targets, LivingEntity trigger) {
                base.run(boss, targets, trigger);
            }

            @Override
            public int delayTicks() {
                return base.delayTicks();
            }

            @Override
            public Targeter targeter() {
                return own;
            }
        };
    }

    // ---------------------------------------------------------------- mensajes

    private static Mechanic message(Params p) {
        String text = p.required("text");
        return text == null ? null : (boss, targets, trigger) -> {
            for (LivingEntity t : targets) {
                if (t instanceof Player player) {
                    player.sendMessage(Messages.parse(boss.placeholders(text, player)));
                }
            }
        };
    }

    private static Mechanic actionbar(Params p) {
        String text = p.required("text");
        return text == null ? null : (boss, targets, trigger) -> {
            for (LivingEntity t : targets) {
                if (t instanceof Player player) {
                    player.sendActionBar(Messages.parse(boss.placeholders(text, player)));
                }
            }
        };
    }

    private static Mechanic title(Params p) {
        String title = p.string("title", "");
        String subtitle = p.string("subtitle", "");
        Title.Times times = Title.Times.times(
            Duration.ofMillis(50L * Math.max(0, p.integer("fade-in", 10))),
            Duration.ofMillis(50L * Math.max(1, p.integer("stay", 40))),
            Duration.ofMillis(50L * Math.max(0, p.integer("fade-out", 10))));
        return (boss, targets, trigger) -> {
            for (LivingEntity t : targets) {
                if (t instanceof Player player) {
                    player.showTitle(Title.title(
                        Messages.parse(boss.placeholders(title, player)), Messages.parse(boss.placeholders(subtitle, player)), times));
                }
            }
        };
    }

    // ---------------------------------------------------------------- efectos

    private static Mechanic sound(Params p) {
        String sound = p.required("sound");
        float volume = (float) p.number("volume", 1);
        float pitch = (float) p.number("pitch", 1);
        return sound == null ? null : (boss, targets, trigger) -> {
            String key = sound.toLowerCase(Locale.ROOT);
            for (LivingEntity t : targets) {
                t.getWorld().playSound(t.getLocation(), key, volume, pitch);
            }
        };
    }

    private static Mechanic particle(Params p) {
        String name = p.required("particle");
        if (name == null) {
            return null;
        }
        Particle particle = RegistryAccess.registryAccess().getRegistry(RegistryKey.PARTICLE_TYPE)
            .get(NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT)));
        if (particle == null) {
            p.error("partícula '" + name + "' no existe");
            return null;
        }
        Object data = particleData(p, particle);
        if (data == INVALID) {
            return null;
        }
        int count = Math.max(1, p.integer("count", 20));
        double spread = p.number("spread", 0.5);
        double speed = p.number("speed", 0.02);
        double offsetY = p.number("y-offset", 1.0);
        return (boss, targets, trigger) -> {
            for (LivingEntity t : targets) {
                Location loc = t.getLocation().add(0, offsetY, 0);
                t.getWorld().spawnParticle(particle, loc, count, spread, spread, spread, speed, data);
            }
        };
    }

    private static final Object INVALID = new Object();

    private static Object particleData(Params p, Particle particle) {
        Class<?> type = particle.getDataType();
        if (type == Void.class) {
            return null;
        }
        if (type == Particle.DustOptions.class) {
            return new Particle.DustOptions(color(p, "color", Color.RED), (float) p.number("size", 1.0));
        }
        if (type == Color.class) {
            return color(p, "color", Color.WHITE);
        }
        if (type == org.bukkit.block.data.BlockData.class || type == ItemStack.class) {
            Material material = Material.matchMaterial(p.string("material", "STONE"));
            if (material == null) {
                p.error("material '" + p.string("material", "") + "' no existe");
                return INVALID;
            }
            return type == ItemStack.class ? new ItemStack(material) : material.createBlockData();
        }
        p.error("la partícula '" + particle.key().value() + "' necesita datos que no se soportan; usa otra");
        return INVALID;
    }

    private static Color color(Params p, String key, Color def) {
        String raw = p.string(key, null);
        if (raw == null) {
            return def;
        }
        try {
            return Color.fromRGB(Integer.parseInt(raw.replace("#", ""), 16));
        } catch (IllegalArgumentException ex) {
            p.error("'" + key + "' debe ser un color como #FF0000");
            return def;
        }
    }

    private static Mechanic lightning(Params p) {
        double damage = Math.max(0, p.number("damage", 0));
        return (boss, targets, trigger) -> {
            for (LivingEntity t : targets) {
                t.getWorld().strikeLightningEffect(t.getLocation());
                if (damage > 0 && t != boss.getEntity()) {
                    boss.damage(t, damage);
                }
            }
        };
    }

    private static Mechanic explosion(Params p) {
        float power = (float) Math.max(0.1, Math.min(10, p.number("power", 2)));
        boolean fire = p.bool("fire", false);
        boolean breakBlocks = p.bool("break-blocks", false);
        return (boss, targets, trigger) -> {
            for (LivingEntity t : targets) {
                t.getWorld().createExplosion(t.getLocation(), power, fire, breakBlocks, boss.getEntity());
            }
        };
    }

    // ---------------------------------------------------------------- combate

    private static Mechanic damage(Params p) {
        double amount = p.number("amount", 0);
        if (amount <= 0) {
            p.error("'amount' debe ser mayor que 0");
            return null;
        }
        return (boss, targets, trigger) -> {
            for (LivingEntity t : targets) {
                if (t != boss.getEntity()) {
                    boss.damage(t, amount);
                }
            }
        };
    }

    private static Mechanic heal(Params p) {
        double amount = p.number("amount", 0);
        double percent = p.number("percent", 0);
        if (amount <= 0 && percent <= 0) {
            p.error("usa 'amount' (vida) o 'percent' (porcentaje de la vida máxima)");
            return null;
        }
        return (boss, targets, trigger) -> {
            for (LivingEntity t : targets) {
                double max = BossAttributes.maxHealth(t);
                double heal = amount + max * percent / 100.0;
                t.setHealth(Math.min(max, t.getHealth() + heal));
            }
            boss.updateHealthDisplay();
        };
    }

    private static Mechanic potion(Params p) {
        String name = p.required("effect");
        if (name == null) {
            return null;
        }
        PotionEffectType type = RegistryAccess.registryAccess().getRegistry(RegistryKey.MOB_EFFECT)
            .get(NamespacedKey.minecraft(name.toLowerCase(Locale.ROOT)));
        if (type == null) {
            p.error("efecto '" + name + "' no existe");
            return null;
        }
        int duration = Math.max(1, p.integer("duration", 100));
        int level = Math.max(1, p.integer("level", 1));
        return (boss, targets, trigger) -> {
            for (LivingEntity t : targets) {
                t.addPotionEffect(new PotionEffect(type, duration, level - 1));
            }
        };
    }

    private static Mechanic ignite(Params p) {
        int ticks = Math.max(1, p.integer("ticks", 60));
        return (boss, targets, trigger) -> {
            for (LivingEntity t : targets) {
                if (t != boss.getEntity()) {
                    t.setFireTicks(Math.max(t.getFireTicks(), ticks));
                }
            }
        };
    }

    private static Mechanic knockback(Params p, boolean pull) {
        double strength = p.number("strength", 1.2);
        double up = p.number("up", pull ? 0.2 : 0.4);
        return (boss, targets, trigger) -> {
            Location origin = boss.getEntity().getLocation();
            for (LivingEntity t : targets) {
                if (t == boss.getEntity()) {
                    continue;
                }
                Vector dir = t.getLocation().toVector().subtract(origin.toVector()).setY(0);
                if (dir.lengthSquared() < 1.0E-4) {
                    dir = new Vector(ThreadLocalRandom.current().nextDouble(-1, 1), 0, ThreadLocalRandom.current().nextDouble(-1, 1));
                }
                dir.normalize().multiply(pull ? -strength : strength).setY(up);
                t.setVelocity(dir);
            }
        };
    }

    private static Mechanic leap(Params p) {
        double strength = p.number("strength", 1.0);
        double up = p.number("up", 0.6);
        return (boss, targets, trigger) -> {
            LivingEntity self = boss.getEntity();
            LivingEntity target = targets.stream().filter(t -> t != self).findFirst().orElse(null);
            if (target == null) {
                return;
            }
            Vector dir = target.getLocation().toVector().subtract(self.getLocation().toVector()).setY(0);
            if (dir.lengthSquared() < 1.0E-4) {
                return;
            }
            double distance = dir.length();
            self.setVelocity(dir.normalize().multiply(Math.min(3.0, strength * Math.max(0.6, distance / 6.0))).setY(up));
        };
    }

    private static Mechanic teleport(Params p) {
        double behind = p.number("behind", 1.5);
        return (boss, targets, trigger) -> {
            LivingEntity self = boss.getEntity();
            LivingEntity target = targets.stream().filter(t -> t != self).findFirst().orElse(null);
            if (target == null) {
                return;
            }
            Location loc = target.getLocation();
            Vector back = loc.getDirection().setY(0);
            if (back.lengthSquared() > 1.0E-4) {
                loc.subtract(back.normalize().multiply(behind));
            }
            loc.setDirection(target.getLocation().toVector().subtract(loc.toVector()));
            self.teleport(loc);
        };
    }

    private static Mechanic shoot(Params p) {
        String kind = p.string("projectile", "small_fireball").toLowerCase(Locale.ROOT);
        Class<? extends Projectile> type = switch (kind) {
            case "fireball", "large_fireball" -> LargeFireball.class;
            case "small_fireball" -> SmallFireball.class;
            case "dragon_fireball" -> DragonFireball.class;
            case "wither_skull" -> WitherSkull.class;
            case "arrow" -> Arrow.class;
            case "snowball" -> Snowball.class;
            case "shulker_bullet" -> ShulkerBullet.class;
            default -> null;
        };
        if (type == null) {
            p.error("proyectil '" + kind + "' no existe (fireball, small_fireball, dragon_fireball, wither_skull, arrow, snowball, shulker_bullet)");
            return null;
        }
        double speed = Math.max(0.1, Math.min(5, p.number("speed", 1.2)));
        double damage = p.number("damage", -1);
        return (boss, targets, trigger) -> {
            LivingEntity self = boss.getEntity();
            Location eye = self.getEyeLocation();
            for (LivingEntity t : targets) {
                if (t == self) {
                    continue;
                }
                Vector dir = t.getLocation().add(0, t.getHeight() * 0.5, 0).toVector().subtract(eye.toVector());
                if (dir.lengthSquared() < 1.0E-4) {
                    continue;
                }
                Projectile projectile = self.launchProjectile(type, dir.normalize().multiply(speed));
                if (projectile instanceof Fireball fireball) {
                    fireball.setYield(fireball instanceof SmallFireball ? 0 : 1.0F);
                    fireball.setIsIncendiary(false);
                }
                if (projectile instanceof ShulkerBullet bullet) {
                    bullet.setTarget(t);
                }
                boss.markProjectile(projectile, damage);
            }
        };
    }

    private static Mechanic summon(Params p) {
        String bossId = p.string("boss", null);
        String entity = p.string("entity", null);
        if (bossId == null && entity == null) {
            p.error("usa 'boss: <id>' o 'entity: <tipo>'");
            return null;
        }
        org.bukkit.entity.EntityType type = null;
        if (bossId == null) {
            type = BossAttributes.entityType(entity);
            if (type == null || !type.isSpawnable() || !LivingEntity.class.isAssignableFrom(type.getEntityClass())) {
                p.error("entidad '" + entity + "' no existe o no se puede invocar");
                return null;
            }
        }
        org.bukkit.entity.EntityType finalType = type;
        int amount = Math.max(1, Math.min(20, p.integer("amount", 1)));
        double radius = Math.max(0, p.number("spread", 2));
        return (boss, targets, trigger) -> {
            for (int i = 0; i < amount; i++) {
                Location loc = boss.getEntity().getLocation().add(
                    ThreadLocalRandom.current().nextDouble(-radius, radius), 0.2, ThreadLocalRandom.current().nextDouble(-radius, radius));
                if (bossId != null) {
                    boss.getManager().spawnMinionBoss(bossId, loc, boss);
                } else {
                    boss.getManager().spawnMinion(finalType, loc, boss);
                }
            }
        };
    }

    private static Mechanic command(Params p) {
        String cmd = p.required("command");
        boolean asPlayer = p.string("as", "console").equalsIgnoreCase("player");
        return cmd == null ? null : (boss, targets, trigger) -> {
            String base = cmd.startsWith("/") ? cmd.substring(1) : cmd;
            List<LivingEntity> players = targets.stream().filter(t -> t instanceof Player).toList();
            if (players.isEmpty() && !asPlayer && !base.contains("%player%")) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), boss.placeholders(base, null));
                return;
            }
            for (LivingEntity t : players) {
                Player player = (Player) t;
                String line = boss.placeholders(base, player);
                Bukkit.dispatchCommand(asPlayer ? player : Bukkit.getConsoleSender(), line);
            }
        };
    }

    // ---------------------------------------------------------------- control

    private static Mechanic animation(Params p) {
        String name = p.required("name");
        return name == null ? null : (boss, targets, trigger) -> boss.playAction(name);
    }

    private static Mechanic delay(Params p) {
        int ticks = Math.max(1, p.integer("ticks", 20));
        return new Mechanic() {
            @Override
            public void run(BossInstance boss, List<LivingEntity> targets, LivingEntity trigger) {
            }

            @Override
            public int delayTicks() {
                return ticks;
            }
        };
    }
}
