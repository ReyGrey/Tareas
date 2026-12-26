package dev.rstexturs.boss;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.Locale;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;

/** Atributos de entidad y búsqueda de tipos, usando solo API que existe de 1.21.9 a 26.3. */
final class BossAttributes {
    private BossAttributes() {
    }

    static void set(LivingEntity entity, Attribute attribute, double value) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    static double get(LivingEntity entity, Attribute attribute, double def) {
        AttributeInstance instance = entity.getAttribute(attribute);
        return instance == null ? def : instance.getValue();
    }

    static double maxHealth(LivingEntity entity) {
        return get(entity, Attribute.MAX_HEALTH, 20.0);
    }

    static EntityType entityType(String name) {
        if (name == null) {
            return null;
        }
        String key = name.trim().toLowerCase(Locale.ROOT);
        NamespacedKey ns = key.contains(":") ? NamespacedKey.fromString(key) : NamespacedKey.minecraft(key);
        return ns == null ? null : RegistryAccess.registryAccess().getRegistry(RegistryKey.ENTITY_TYPE).get(ns);
    }
}
