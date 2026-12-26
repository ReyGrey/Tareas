package dev.rstexturs.boss;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;

/** Un jefe tal como está escrito en plugins/RsTexturs/bosses/*.yml. */
public final class BossDefinition {
    private String id;
    private String file;
    private String displayName;
    private String model;
    private EntityType entityType;
    private double health;
    private double damage;
    private double armor;
    private double speed;
    private double followRange;
    private double knockbackResistance;
    private float modelScale;
    private double hitboxScale;
    private double viewDistance;
    private double leash;
    private boolean silent;
    private final Set<DamageCause> immune = EnumSet.noneOf(DamageCause.class);
    private boolean bossBarEnabled;
    private String bossBarText;
    private BossBar.Color bossBarColor;
    private BossBar.Overlay bossBarOverlay;
    private double bossBarRange;
    private List<String> hologram;
    private String animIdle;
    private String animWalk;
    private String animAttack;
    private String animHurt;
    private String animDeath;
    private String animSpawn;
    private final List<Phase> phases = new ArrayList<>();
    final List<Skill> skills = new ArrayList<>();
    private final List<Drop> drops = new ArrayList<>();
    private int xp;
    private List<String> spawnMessage;
    private List<String> deathMessage;
    private double messageRange;
    private boolean removeMinionsOnDeath;

    public record Phase(String name, double healthBelow, List<String> message, double damage, double speed, String animation) {
    }

    public record Drop(Material material, int min, int max, double chance, String name, List<String> lore, String command, String to) {
    }

    private BossDefinition() {
    }

    static BossDefinition parse(String id, String file, Params p) {
        BossDefinition d = new BossDefinition();
        d.id = id;
        d.file = file;
        d.displayName = p.string("display-name", id);
        d.model = p.string("model", null);
        String type = p.string("entity", "zombie");
        d.entityType = BossAttributes.entityType(type);
        if (d.entityType == null || d.entityType.getEntityClass() == null || !Mob.class.isAssignableFrom(d.entityType.getEntityClass())) {
            p.error("'entity: " + type + "' no es un mob con IA (por ejemplo zombie, husk, skeleton, wither_skeleton, piglin_brute, ravager)");
            return null;
        }
        d.health = Math.max(1, p.number("health", 100));
        d.damage = Math.max(0, p.number("damage", 6));
        d.armor = Math.max(0, p.number("armor", 0));
        d.speed = Math.max(0, p.number("speed", 0.25));
        d.followRange = Math.max(1, p.number("follow-range", 32));
        d.knockbackResistance = Math.max(0, Math.min(1, p.number("knockback-resistance", 0.5)));
        d.modelScale = (float) Math.max(0.05, p.number("model-scale", 1));
        d.hitboxScale = Math.max(0.0625, Math.min(16, p.number("hitbox-scale", 1)));
        d.viewDistance = Math.max(16, p.number("view-distance", 64));
        d.leash = Math.max(0, p.number("leash", 0));
        d.silent = p.bool("silent", d.model != null);
        for (String cause : p.strings("immune")) {
            try {
                d.immune.add(DamageCause.valueOf(cause.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ex) {
                p.error("'immune: " + cause + "' no es una causa de daño (por ejemplo FALL, FIRE, FIRE_TICK, LAVA, DROWNING, SUFFOCATION, PROJECTILE)");
            }
        }

        Params bar = p.child("bossbar");
        d.bossBarEnabled = bar.bool("enabled", true);
        d.bossBarText = bar.string("text", "%boss% <gray>%health%/%max_health%");
        d.bossBarColor = enumOr(bar, "color", BossBar.Color.class, BossBar.Color.RED);
        d.bossBarOverlay = enumOr(bar, "style", BossBar.Overlay.class, BossBar.Overlay.PROGRESS);
        d.bossBarRange = Math.max(8, bar.number("range", 48));

        d.hologram = p.has("hologram") ? p.strings("hologram") : List.of("%boss%", "<red>❤ <white>%health%<gray>/%max_health%");

        Params anims = p.child("animations");
        d.animIdle = anims.string("idle", "idle");
        d.animWalk = anims.string("walk", "walk");
        d.animAttack = anims.string("attack", "attack");
        d.animHurt = anims.string("hurt", null);
        d.animDeath = anims.string("death", "death");
        d.animSpawn = anims.string("spawn", null);

        for (Params ph : p.children("phases")) {
            String name = ph.required("name");
            if (name == null) {
                continue;
            }
            double below = ph.number("health-below", -1);
            if (below <= 0 || below > 100) {
                ph.error("'health-below' debe ser un porcentaje entre 1 y 100");
                continue;
            }
            d.phases.add(new Phase(name.toLowerCase(Locale.ROOT), below, ph.strings("message"),
                ph.number("damage", -1), ph.number("speed", -1), ph.string("animation", null)));
        }
        d.phases.sort((a, b) -> Double.compare(b.healthBelow(), a.healthBelow()));

        List<Params> skillList = p.children("skills");
        for (int i = 0; i < skillList.size(); i++) {
            Skill skill = Skill.parse(skillList.get(i), i + 1);
            if (skill != null) {
                d.skills.add(skill);
            }
        }

        for (Params dr : p.children("drops")) {
            String command = dr.string("command", null);
            Material material = null;
            if (command == null) {
                String matName = dr.required("material");
                material = matName == null ? null : Material.matchMaterial(matName);
                if (material == null || !material.isItem() || material.isAir()) {
                    dr.error("material '" + matName + "' no existe o no es un objeto");
                    continue;
                }
            }
            int[] amount = range(dr, dr.string("amount", "1"));
            String to = dr.string("to", "killer").toLowerCase(Locale.ROOT);
            if (!List.of("killer", "top", "all").contains(to)) {
                dr.error("'to' debe ser killer, top o all");
                to = "killer";
            }
            d.drops.add(new Drop(material, amount[0], amount[1], Math.max(0, Math.min(1, dr.number("chance", 1))),
                dr.string("name", null), dr.strings("lore"), command, to));
        }
        d.xp = Math.max(0, p.integer("xp", 0));
        d.spawnMessage = p.strings("spawn-message");
        d.deathMessage = p.strings("death-message");
        d.messageRange = Math.max(8, p.number("message-range", 64));
        d.removeMinionsOnDeath = p.bool("remove-minions-on-death", true);
        return d;
    }

    private static int[] range(Params p, String raw) {
        try {
            String[] parts = raw.trim().split("-", 2);
            int min = Integer.parseInt(parts[0].trim());
            int max = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : min;
            return new int[]{Math.max(1, Math.min(min, max)), Math.max(1, Math.max(min, max))};
        } catch (NumberFormatException ex) {
            p.error("'amount' debe ser un número o un rango como 1-3");
            return new int[]{1, 1};
        }
    }

    private static <E extends Enum<E>> E enumOr(Params p, String key, Class<E> type, E def) {
        String raw = p.string(key, null);
        if (raw == null) {
            return def;
        }
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            p.error("'" + key + ": " + raw + "' no es válido");
            return def;
        }
    }

    public String id() { return this.id; }
    public String file() { return this.file; }
    public String displayName() { return this.displayName; }
    public String model() { return this.model; }
    public EntityType entityType() { return this.entityType; }
    public double health() { return this.health; }
    public double damage() { return this.damage; }
    public double armor() { return this.armor; }
    public double speed() { return this.speed; }
    public double followRange() { return this.followRange; }
    public double knockbackResistance() { return this.knockbackResistance; }
    public float modelScale() { return this.modelScale; }
    public double hitboxScale() { return this.hitboxScale; }
    public double viewDistance() { return this.viewDistance; }
    public double leash() { return this.leash; }
    public boolean silent() { return this.silent; }
    public Set<DamageCause> immune() { return this.immune; }
    public boolean bossBarEnabled() { return this.bossBarEnabled; }
    public String bossBarText() { return this.bossBarText; }
    public BossBar.Color bossBarColor() { return this.bossBarColor; }
    public BossBar.Overlay bossBarOverlay() { return this.bossBarOverlay; }
    public double bossBarRange() { return this.bossBarRange; }
    public List<String> hologram() { return this.hologram; }
    public String animIdle() { return this.animIdle; }
    public String animWalk() { return this.animWalk; }
    public String animAttack() { return this.animAttack; }
    public String animHurt() { return this.animHurt; }
    public String animDeath() { return this.animDeath; }
    public String animSpawn() { return this.animSpawn; }
    public List<Phase> phases() { return this.phases; }
    public int skillCount() { return this.skills.size(); }
    public List<Drop> drops() { return this.drops; }
    public int xp() { return this.xp; }
    public List<String> spawnMessage() { return this.spawnMessage; }
    public List<String> deathMessage() { return this.deathMessage; }
    public double messageRange() { return this.messageRange; }
    public boolean removeMinionsOnDeath() { return this.removeMinionsOnDeath; }
}
