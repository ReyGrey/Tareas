package dev.rstexturs.boss;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.plugin.Plugin;

/** Una habilidad: cuándo se activa, con qué condiciones, a quién afecta y qué hace. */
final class Skill {
    final String name;
    final Trigger trigger;
    final int interval;
    final double chance;
    final int cooldown;
    final Set<String> phases;
    final String phaseTrigger;
    final double healthBelow;
    final double healthAbove;
    final boolean needTarget;
    final Targeter targeter;
    final List<Mechanics.Mechanic> mechanics;

    private Skill(String name, Trigger trigger, int interval, double chance, int cooldown, Set<String> phases, String phaseTrigger,
                  double healthBelow, double healthAbove, boolean needTarget, Targeter targeter, List<Mechanics.Mechanic> mechanics) {
        this.name = name;
        this.trigger = trigger;
        this.interval = interval;
        this.chance = chance;
        this.cooldown = cooldown;
        this.phases = phases;
        this.phaseTrigger = phaseTrigger;
        this.healthBelow = healthBelow;
        this.healthAbove = healthAbove;
        this.needTarget = needTarget;
        this.targeter = targeter;
        this.mechanics = mechanics;
    }

    static Skill parse(Params p, int index) {
        Trigger trigger = Trigger.parse(p.string("trigger", null));
        if (trigger == null) {
            p.error("'trigger' no válido. Usa spawn, timer, attack, damaged, phase, death o target");
            return null;
        }
        int interval = Math.max(1, p.integer("interval", 100));
        if (trigger == Trigger.TIMER && !p.has("interval")) {
            p.error("los timer necesitan 'interval' (en ticks; 20 = 1 segundo)");
        }
        double chance = Math.max(0, Math.min(1, p.number("chance", 1)));
        int cooldown = Math.max(0, p.integer("cooldown", 0));
        Set<String> phases = p.strings("phases").stream().map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        String phaseTrigger = p.string("phase", null);
        if (trigger == Trigger.PHASE && (phaseTrigger == null || phaseTrigger.isBlank())) {
            p.error("los triggers 'phase' necesitan 'phase: <nombre de la fase>'");
            return null;
        }
        double below = p.number("health-below", 101);
        double above = p.number("health-above", -1);
        boolean needTarget = p.bool("need-target", trigger == Trigger.TIMER);
        Targeter targeter = Targeter.parse(p);

        List<Mechanics.Mechanic> mechanics = new ArrayList<>();
        for (Params m : p.children("mechanics")) {
            Mechanics.Mechanic parsed = Mechanics.parse(m);
            if (parsed != null) {
                mechanics.add(parsed);
            }
        }
        if (mechanics.isEmpty()) {
            p.error("la habilidad no tiene mecánicas válidas en 'mechanics'");
            return null;
        }
        String name = p.string("name", "habilidad-" + index);
        return new Skill(name, trigger, interval, chance, cooldown, phases,
            phaseTrigger == null ? null : phaseTrigger.toLowerCase(Locale.ROOT), below, above, needTarget, targeter, mechanics);
    }

    boolean canRun(BossInstance boss, long tick) {
        if (!this.phases.isEmpty() && !this.phases.contains(boss.getPhaseName())) {
            return false;
        }
        double percent = boss.healthPercent();
        if (percent > this.healthBelow || percent < this.healthAbove) {
            return false;
        }
        if (this.cooldown > 0 && tick < boss.cooldownUntil(this)) {
            return false;
        }
        return this.chance >= 1 || ThreadLocalRandom.current().nextDouble() < this.chance;
    }

    /** Ejecuta las mecánicas en orden; 'delay' espera antes de seguir con las siguientes. */
    void run(Plugin plugin, BossInstance boss, LivingEntity trigger, long tick) {
        if (this.cooldown > 0) {
            boss.setCooldown(this, tick + this.cooldown);
        }
        if (this.needTarget && trigger == null && boss.getEntity().getTarget() == null) {
            return;
        }
        List<LivingEntity> targets = this.targeter.resolve(boss, trigger);
        this.runFrom(plugin, boss, trigger, targets, 0);
    }

    private void runFrom(Plugin plugin, BossInstance boss, LivingEntity trigger, List<LivingEntity> targets, int start) {
        for (int i = start; i < this.mechanics.size(); i++) {
            Mechanics.Mechanic mechanic = this.mechanics.get(i);
            int delay = mechanic.delayTicks();
            if (delay > 0) {
                int next = i + 1;
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (boss.isActive() || this.trigger == Trigger.DEATH) {
                        this.runFrom(plugin, boss, trigger, targets, next);
                    }
                }, delay);
                return;
            }
            try {
                List<LivingEntity> own = mechanic.targeter() == null ? targets : mechanic.targeter().resolve(boss, trigger);
                mechanic.run(boss, own.stream().filter(t -> t.isValid() || t == boss.getEntity()).toList(), trigger);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("[Jefes] Error en la habilidad '" + this.name + "' de " + boss.getDefinition().id() + ": " + ex.getMessage());
            }
        }
    }
}
