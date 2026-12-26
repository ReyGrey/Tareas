package dev.rstexturs.boss;

import dev.rstexturs.config.Messages;
import dev.rstexturs.npc.NpcInstance;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.persistence.PersistentDataType;

/** Un jefe vivo: la entidad real (invisible, con la IA y la vida) y el modelo que la sigue. */
public final class BossInstance {
    private final BossManager manager;
    private final BossDefinition def;
    private final Mob entity;
    private final NpcInstance model;
    private final BossBar bar;
    private final Set<UUID> barViewers = new HashSet<>();
    private final Map<UUID, Double> damageBy = new LinkedHashMap<>();
    private final Map<Skill, Long> cooldowns = new HashMap<>();
    private final List<UUID> minions = new ArrayList<>();
    private final Location home;
    private final BossInstance owner;
    private final String spawnerId;
    private final long spawnTick;

    private int phaseIndex = -1;
    private long tick;
    private long actionUntil = -1;
    private String currentLoop;
    private Location lastLocation;
    private int movingTicks;
    private UUID lastTarget;
    private List<String> lastHologram = List.of();
    private boolean dying;
    private int dyingTicksLeft;
    private boolean removed;
    private boolean skillDamage;

    BossInstance(BossManager manager, BossDefinition def, Mob entity, NpcInstance model, BossInstance owner, String spawnerId, long tick) {
        this.manager = manager;
        this.def = def;
        this.entity = entity;
        this.model = model;
        this.owner = owner;
        this.spawnerId = spawnerId;
        this.home = entity.getLocation();
        this.lastLocation = this.home.clone();
        this.spawnTick = tick;
        this.tick = tick;
        this.bar = def.bossBarEnabled()
            ? BossBar.bossBar(Messages.parse(this.placeholders(def.bossBarText(), null)), 1.0F, def.bossBarColor(), def.bossBarOverlay())
            : null;
        if (model != null) {
            model.getHologramConfig().setLines(this.renderHologram());
            this.lastHologram = model.getHologramConfig().getLines();
            if (model.hasAnimation(def.animIdle())) {
                model.setIdleAnimationName(def.animIdle());
                this.currentLoop = def.animIdle();
            }
        }
    }

    // ---------------------------------------------------------------- acceso

    public BossDefinition getDefinition() {
        return this.def;
    }

    public Mob getEntity() {
        return this.entity;
    }

    BossManager getManager() {
        return this.manager;
    }

    public BossInstance getOwner() {
        return this.owner;
    }

    public String getSpawnerId() {
        return this.spawnerId;
    }

    List<UUID> getMinions() {
        return this.minions;
    }

    public boolean isActive() {
        return !this.dying && !this.removed && this.entity.isValid() && !this.entity.isDead();
    }

    /** true si murió en combate (para programar la reaparición del spawner). */
    boolean wasKilled() {
        return this.dying;
    }

    void forgetPlayer(Player player) {
        if (this.model != null) {
            this.model.hideFrom(player);
        }
        if (this.bar != null && this.barViewers.remove(player.getUniqueId())) {
            player.hideBossBar(this.bar);
        }
    }

    boolean isRemoved() {
        return this.removed;
    }

    public String getPhaseName() {
        return this.phaseIndex < 0 ? "inicio" : this.def.phases().get(this.phaseIndex).name();
    }

    public double healthPercent() {
        double max = BossAttributes.maxHealth(this.entity);
        return max <= 0 ? 0 : Math.max(0, this.entity.getHealth()) * 100.0 / max;
    }

    long cooldownUntil(Skill skill) {
        return this.cooldowns.getOrDefault(skill, 0L);
    }

    void setCooldown(Skill skill, long until) {
        this.cooldowns.put(skill, until);
    }

    /** Daño de una mecánica: cuenta como daño hecho por el jefe. */
    void damage(LivingEntity target, double amount) {
        this.skillDamage = true;
        try {
            target.damage(amount, this.entity);
        } finally {
            this.skillDamage = false;
        }
    }

    /** true mientras una mecánica hace daño: ese golpe no cuenta como ataque cuerpo a cuerpo. */
    boolean isApplyingSkillDamage() {
        return this.skillDamage;
    }

    void markProjectile(Projectile projectile, double damage) {
        projectile.getPersistentDataContainer().set(this.manager.keyProjectile(), PersistentDataType.STRING, this.entity.getUniqueId().toString());
        if (damage >= 0) {
            projectile.getPersistentDataContainer().set(this.manager.keyProjectileDamage(), PersistentDataType.DOUBLE, damage);
        }
    }

    public String placeholders(String text, Player player) {
        if (text == null) {
            return "";
        }
        Location loc = this.entity.getLocation();
        double max = BossAttributes.maxHealth(this.entity);
        String out = text
            .replace("%health%", String.valueOf((int) Math.ceil(Math.max(0, this.entity.getHealth()))))
            .replace("%max_health%", String.valueOf((int) Math.ceil(max)))
            .replace("%health_percent%", String.valueOf((int) Math.ceil(this.healthPercent())))
            .replace("%phase%", this.getPhaseName())
            .replace("%world%", loc.getWorld() == null ? "" : loc.getWorld().getName())
            .replace("%x%", String.valueOf(loc.getBlockX()))
            .replace("%y%", String.valueOf(loc.getBlockY()))
            .replace("%z%", String.valueOf(loc.getBlockZ()));
        if (player != null) {
            out = out.replace("%player%", player.getName());
        }
        // El nombre va al final para que sus propios marcadores (si los tiene) ya estén resueltos.
        return out.replace("%boss%", this.def.displayName());
    }

    // ---------------------------------------------------------------- ciclo de vida

    void onSpawned() {
        this.entity.customName(Messages.parse(this.placeholders(this.def.displayName(), null)));
        this.entity.setCustomNameVisible(this.model == null);
        for (String line : this.def.spawnMessage()) {
            for (Player p : Targeter.nearbyPlayers(this, this.def.messageRange())) {
                p.sendMessage(Messages.parse(this.placeholders(line, p)));
            }
        }
        if (this.def.animSpawn() != null) {
            this.playAction(this.def.animSpawn());
        }
        this.fire(Trigger.SPAWN, null);
    }

    void tick(long now) {
        this.tick = now;
        if (this.dying) {
            if (this.model != null) {
                this.model.tickAnimation(this.manager.sampleTicks());
            }
            if (--this.dyingTicksLeft <= 0) {
                this.manager.remove(this);
            }
            return;
        }
        if (!this.entity.isValid() || this.entity.isDead()) {
            // Desapareció sin morir (chunk descargado, /kill de otro plugin, etc.).
            this.manager.remove(this);
            return;
        }

        Location loc = this.entity.getLocation();
        if (this.def.leash() > 0 && loc.getWorld() == this.home.getWorld()
            && loc.distanceSquared(this.home) > this.def.leash() * this.def.leash()) {
            this.entity.setTarget(null);
            this.entity.teleport(this.home);
            loc = this.home.clone();
        }

        this.updateModel(loc);
        this.updateTarget();
        this.updatePhase();
        this.runTimers(now);
        if (now % 10 == 0) {
            this.updateViewers(loc);
            this.updateHealthDisplay();
        }
        this.lastLocation = loc;
    }

    private void updateModel(Location loc) {
        if (this.model == null) {
            return;
        }
        double dx = loc.getX() - this.lastLocation.getX();
        double dz = loc.getZ() - this.lastLocation.getZ();
        boolean movedNow = dx * dx + dz * dz > 0.0009;
        this.movingTicks = movedNow ? 4 : Math.max(0, this.movingTicks - 1);
        if (movedNow || Math.abs(loc.getY() - this.lastLocation.getY()) > 0.001
            || Math.abs(this.entity.getBodyYaw() - this.model.getYaw()) > 2.0F) {
            this.model.follow(loc, this.entity.getBodyYaw());
        }

        if (this.tick >= this.actionUntil) {
            if (this.actionUntil >= 0) {
                // Terminó una animación de acción; NpcInstance volvió a la de reposo.
                this.actionUntil = -1;
                this.currentLoop = this.model.hasAnimation(this.def.animIdle()) ? this.def.animIdle() : null;
            }
            String desired = this.movingTicks > 0 && this.model.hasAnimation(this.def.animWalk())
                ? this.def.animWalk()
                : (this.model.hasAnimation(this.def.animIdle()) ? this.def.animIdle() : null);
            if (desired == null ? this.currentLoop != null : !desired.equals(this.currentLoop)) {
                if (desired == null) {
                    this.model.stopAnimation();
                } else {
                    this.model.playAnimation(desired);
                }
                this.currentLoop = desired;
            }
        }
        this.model.tickAnimation(this.manager.sampleTicks());
    }

    private void updateTarget() {
        LivingEntity target = this.entity.getTarget();
        UUID id = target == null ? null : target.getUniqueId();
        if (id != null && !id.equals(this.lastTarget)) {
            this.lastTarget = id;
            this.fire(Trigger.TARGET, target);
        } else if (id == null) {
            this.lastTarget = null;
        }
    }

    private void updatePhase() {
        double percent = this.healthPercent();
        List<BossDefinition.Phase> phases = this.def.phases();
        while (this.phaseIndex + 1 < phases.size() && percent <= phases.get(this.phaseIndex + 1).healthBelow()) {
            this.phaseIndex++;
            this.enterPhase(phases.get(this.phaseIndex));
        }
    }

    private void enterPhase(BossDefinition.Phase phase) {
        if (phase.damage() >= 0) {
            BossAttributes.set(this.entity, Attribute.ATTACK_DAMAGE, phase.damage());
        }
        if (phase.speed() >= 0) {
            BossAttributes.set(this.entity, Attribute.MOVEMENT_SPEED, phase.speed());
        }
        for (String line : phase.message()) {
            for (Player p : Targeter.nearbyPlayers(this, this.def.messageRange())) {
                p.sendMessage(Messages.parse(this.placeholders(line, p)));
            }
        }
        if (phase.animation() != null) {
            this.playAction(phase.animation());
        }
        for (Skill skill : this.def.skills) {
            if (skill.trigger == Trigger.PHASE && phase.name().equals(skill.phaseTrigger) && skill.canRun(this, this.tick)) {
                skill.run(this.manager.plugin(), this, null, this.tick);
            }
        }
    }

    private void runTimers(long now) {
        long age = now - this.spawnTick;
        if (age <= 0) {
            return;
        }
        for (Skill skill : this.def.skills) {
            if (skill.trigger == Trigger.TIMER && age % skill.interval == 0
                && (!skill.needTarget || this.entity.getTarget() != null) && skill.canRun(this, now)) {
                skill.run(this.manager.plugin(), this, null, now);
            }
        }
    }

    private void updateViewers(Location loc) {
        if (this.model != null) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                boolean inRange = this.model.isWithinViewDistance(player);
                if (inRange && !this.model.isViewer(player)) {
                    this.model.showTo(player);
                } else if (!inRange && this.model.isViewer(player)) {
                    this.model.hideFrom(player);
                }
            }
        }
        if (this.bar != null) {
            double r2 = this.def.bossBarRange() * this.def.bossBarRange();
            Set<UUID> now = new HashSet<>();
            for (Player player : loc.getWorld().getPlayers()) {
                if (player.getLocation().distanceSquared(loc) <= r2) {
                    now.add(player.getUniqueId());
                    if (this.barViewers.add(player.getUniqueId())) {
                        player.showBossBar(this.bar);
                    }
                }
            }
            for (UUID id : List.copyOf(this.barViewers)) {
                if (!now.contains(id)) {
                    this.barViewers.remove(id);
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) {
                        p.hideBossBar(this.bar);
                    }
                }
            }
        }
    }

    void updateHealthDisplay() {
        if (this.bar != null) {
            this.bar.progress((float) Math.max(0, Math.min(1, this.healthPercent() / 100.0)));
            this.bar.name(Messages.parse(this.placeholders(this.def.bossBarText(), null)));
        }
        if (this.model != null) {
            List<String> lines = this.renderHologram();
            if (!lines.equals(this.lastHologram)) {
                this.lastHologram = lines;
                this.model.getHologramConfig().setLines(lines);
                this.model.updateHologramPlaceholders();
            }
        }
    }

    private List<String> renderHologram() {
        List<String> out = new ArrayList<>(this.def.hologram().size());
        for (String line : this.def.hologram()) {
            out.add(this.placeholders(line, null));
        }
        return out;
    }

    /** Reproduce una animación de acción (ataque, golpe, habilidad) y luego vuelve a reposo o a caminar. */
    void playAction(String name) {
        if (this.model == null || name == null) {
            return;
        }
        int length = this.model.getAnimationLengthTicks(name);
        if (length > 0 && this.model.playActionAnimation(name)) {
            this.actionUntil = this.tick + length;
            this.currentLoop = name;
        }
    }

    // ---------------------------------------------------------------- eventos

    void fire(Trigger trigger, LivingEntity source) {
        for (Skill skill : this.def.skills) {
            if (skill.trigger == trigger && skill.canRun(this, this.tick)) {
                skill.run(this.manager.plugin(), this, source, this.tick);
            }
        }
    }

    void onDamaged(LivingEntity attacker, Player playerAttacker, double amount) {
        if (playerAttacker != null) {
            this.damageBy.merge(playerAttacker.getUniqueId(), amount, Double::sum);
        }
        if (this.def.animHurt() != null && this.tick >= this.actionUntil) {
            this.playAction(this.def.animHurt());
        }
        this.fire(Trigger.DAMAGED, attacker);
        Bukkit.getScheduler().runTask(this.manager.plugin(), () -> {
            if (this.isActive()) {
                this.updatePhase();
                this.updateHealthDisplay();
            }
        });
    }

    void onAttack(LivingEntity victim) {
        this.playAction(this.def.animAttack());
        this.fire(Trigger.ATTACK, victim);
    }

    /** Lo llama el listener de muerte: botín, mensajes y animación de muerte. */
    void onDeath(Player killer, List<org.bukkit.inventory.ItemStack> drops) {
        this.dying = true;
        this.fire(Trigger.DEATH, killer);
        this.hideBar();

        List<Map.Entry<UUID, Double>> ranking = new ArrayList<>(this.damageBy.entrySet());
        ranking.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        Player top = ranking.isEmpty() ? killer : Bukkit.getPlayer(ranking.get(0).getKey());

        drops.clear();
        for (BossDefinition.Drop drop : this.def.drops()) {
            if (drop.chance() < 1 && Math.random() >= drop.chance()) {
                continue;
            }
            if (drop.command() != null) {
                List<Player> receivers = switch (drop.to()) {
                    case "top" -> top == null ? List.of() : List.of(top);
                    case "all" -> ranking.stream().map(e -> Bukkit.getPlayer(e.getKey())).filter(p -> p != null).toList();
                    default -> killer == null ? List.of() : List.of(killer);
                };
                for (Player p : receivers) {
                    String cmd = this.placeholders(drop.command(), p);
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.startsWith("/") ? cmd.substring(1) : cmd);
                }
            } else {
                drops.add(this.manager.buildDrop(drop, this));
            }
        }

        for (String line : this.def.deathMessage()) {
            String text = line.replace("%killer%", killer == null ? "?" : killer.getName());
            for (int i = 0; i < 3; i++) {
                String name = "-";
                String dmg = "0";
                if (i < ranking.size()) {
                    Player p = Bukkit.getPlayer(ranking.get(i).getKey());
                    name = p == null ? Bukkit.getOfflinePlayer(ranking.get(i).getKey()).getName() : p.getName();
                    dmg = String.valueOf((int) Math.round(ranking.get(i).getValue()));
                }
                text = text.replace("%top" + (i + 1) + "%", name == null ? "?" : name).replace("%top" + (i + 1) + "_damage%", dmg);
            }
            for (Player p : Targeter.nearbyPlayers(this, this.def.messageRange())) {
                p.sendMessage(Messages.parse(this.placeholders(text, p)));
            }
        }

        if (this.def.removeMinionsOnDeath()) {
            this.manager.removeMinionsOf(this);
        }

        int deathLength = this.model == null ? -1 : this.model.getAnimationLengthTicks(this.def.animDeath());
        if (deathLength > 0) {
            this.model.playAnimation(this.def.animDeath());
            this.dyingTicksLeft = Math.min(200, deathLength + 10);
        } else {
            this.dyingTicksLeft = 1;
        }
    }

    private void hideBar() {
        if (this.bar != null) {
            for (UUID id : this.barViewers) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) {
                    p.hideBossBar(this.bar);
                }
            }
            this.barViewers.clear();
        }
    }

    /** Quita el modelo, la barra y la entidad. Lo llama el BossManager. */
    void destroy() {
        if (this.removed) {
            return;
        }
        this.removed = true;
        this.hideBar();
        if (this.model != null) {
            this.model.destroyForAll();
        }
        if (this.entity.isValid()) {
            this.entity.remove();
        }
    }

    boolean ownsEntity(Entity other) {
        return other != null && (other.getUniqueId().equals(this.entity.getUniqueId()) || this.minions.contains(other.getUniqueId()));
    }

    String describeLocation() {
        Location l = this.entity.getLocation();
        return String.format(Locale.ROOT, "%s %d %d %d", l.getWorld() == null ? "?" : l.getWorld().getName(), l.getBlockX(), l.getBlockY(), l.getBlockZ());
    }
}
