package dev.rstexturs.boss;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.SlimeSplitEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.projectiles.ProjectileSource;

/** Eventos del mundo que afectan a los jefes: daño, muerte, objetivos y transformaciones. */
public final class BossListener implements Listener {
    private final BossManager manager;

    public BossListener(BossManager manager) {
        this.manager = manager;
    }

    /** Inmunidades configuradas en 'immune'. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        BossInstance boss = this.manager.findByEntity(event.getEntity());
        if (boss != null && boss.getDefinition().immune().contains(event.getCause())) {
            event.setCancelled(true);
        }
    }

    /** Sin fuego amigo entre un jefe, sus esbirros y sus proyectiles. Daño propio de los proyectiles. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamageByEntity(EntityDamageByEntityEvent event) {
        BossInstance attackerTeam = this.manager.findOwner(event.getDamager());
        BossInstance victimTeam = this.manager.findOwner(event.getEntity());
        if (attackerTeam != null && attackerTeam == victimTeam) {
            event.setCancelled(true);
            return;
        }
        if (event.getDamager() instanceof Projectile projectile) {
            Double custom = projectile.getPersistentDataContainer().get(this.manager.keyProjectileDamage(), PersistentDataType.DOUBLE);
            if (custom != null) {
                event.setDamage(custom);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageMonitor(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        BossInstance victim = this.manager.findByEntity(event.getEntity());
        if (victim != null && victim.isActive()) {
            LivingEntity attacker = null;
            if (damager instanceof LivingEntity living) {
                attacker = living;
            } else if (damager instanceof Projectile projectile) {
                ProjectileSource shooter = projectile.getShooter();
                if (shooter instanceof LivingEntity living) {
                    attacker = living;
                }
            }
            victim.onDamaged(attacker, attacker instanceof Player p ? p : null, event.getFinalDamage());
        }

        BossInstance attackerBoss = this.manager.findByEntity(damager);
        if (attackerBoss != null && attackerBoss.isActive() && !attackerBoss.isApplyingSkillDamage()
            && event.getEntity() instanceof LivingEntity target) {
            attackerBoss.onAttack(target);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        BossInstance boss = this.manager.findByEntity(entity);
        if (boss != null) {
            boss.onDeath(entity.getKiller(), event.getDrops());
            event.setDroppedExp(boss.getDefinition().xp());
            return;
        }
        if (entity.getPersistentDataContainer().has(this.manager.keyMinion())) {
            // Los esbirros no sueltan botín: evita granjas de objetos con las invocaciones.
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        BossInstance a = this.manager.findOwner(event.getEntity());
        if (a != null && a == this.manager.findOwner(event.getTarget())) {
            event.setCancelled(true);
        }
    }

    /** Un zombi que se ahoga, un piglin en el overworld... los jefes no se transforman. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (this.manager.findOwner(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSlimeSplit(SlimeSplitEvent event) {
        if (this.manager.findOwner(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            this.manager.removeIfStray(entity);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        this.manager.forgetPlayer(event.getPlayer());
    }
}
