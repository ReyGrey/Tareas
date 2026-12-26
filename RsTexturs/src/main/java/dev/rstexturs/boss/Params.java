package dev.rstexturs.boss;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;

/**
 * Lectura tolerante de un bloque del yml (una habilidad, una mecánica, un drop...).
 * Los errores se acumulan con la ruta para mostrarlos en consola sin detener la carga.
 */
final class Params {
    private final Map<String, Object> values;
    private final String path;
    private final List<String> errors;

    Params(Map<?, ?> raw, String path, List<String> errors) {
        this.values = new LinkedHashMap<>();
        if (raw != null) {
            raw.forEach((k, v) -> this.values.put(String.valueOf(k).toLowerCase(Locale.ROOT), v));
        }
        this.path = path;
        this.errors = errors;
    }

    static Params of(ConfigurationSection section, String path, List<String> errors) {
        return new Params(section == null ? Map.of() : section.getValues(false), path, errors);
    }

    String path() {
        return this.path;
    }

    boolean has(String key) {
        return this.values.containsKey(key);
    }

    Object raw(String key) {
        Object value = this.values.get(key);
        return value instanceof ConfigurationSection section ? section.getValues(false) : value;
    }

    String string(String key, String def) {
        Object v = this.values.get(key);
        return v == null ? def : String.valueOf(v);
    }

    String required(String key) {
        String v = this.string(key, null);
        if (v == null || v.isBlank()) {
            this.error("falta '" + key + "'");
            return null;
        }
        return v;
    }

    double number(String key, double def) {
        Object v = this.values.get(key);
        if (v == null) {
            return def;
        }
        if (v instanceof Number n) {
            return n.doubleValue();
        }
        try {
            return Double.parseDouble(String.valueOf(v).trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            this.error("'" + key + "' debe ser un número, no '" + v + "'");
            return def;
        }
    }

    int integer(String key, int def) {
        return (int) Math.round(this.number(key, def));
    }

    boolean bool(String key, boolean def) {
        Object v = this.values.get(key);
        if (v == null) {
            return def;
        }
        if (v instanceof Boolean b) {
            return b;
        }
        String s = String.valueOf(v).trim().toLowerCase(Locale.ROOT);
        if (s.equals("true") || s.equals("yes") || s.equals("si") || s.equals("sí")) {
            return true;
        }
        if (s.equals("false") || s.equals("no")) {
            return false;
        }
        this.error("'" + key + "' debe ser true o false");
        return def;
    }

    /** Lista de textos; acepta también un solo texto. */
    List<String> strings(String key) {
        Object v = this.values.get(key);
        List<String> out = new ArrayList<>();
        if (v instanceof List<?> list) {
            list.forEach(o -> out.add(String.valueOf(o)));
        } else if (v != null) {
            out.add(String.valueOf(v));
        }
        return out;
    }

    /** Lista de bloques (mapas), por ejemplo la lista de mecánicas de una habilidad. */
    List<Params> children(String key) {
        Object v = this.values.get(key);
        List<Params> out = new ArrayList<>();
        if (v instanceof List<?> list) {
            for (int i = 0; i < list.size(); i++) {
                Object item = list.get(i);
                if (item instanceof ConfigurationSection section) {
                    item = section.getValues(false);
                }
                if (item instanceof Map<?, ?> map) {
                    out.add(new Params(map, this.path + "." + key + "[" + (i + 1) + "]", this.errors));
                } else {
                    this.errors.add(this.path + "." + key + "[" + (i + 1) + "]: se esperaba un bloque con 'type:'");
                }
            }
        } else if (v != null) {
            this.error("'" + key + "' debe ser una lista");
        }
        return out;
    }

    Params child(String key) {
        Object v = this.raw(key);
        return new Params(v instanceof Map<?, ?> map ? map : Map.of(), this.path + "." + key, this.errors);
    }

    void error(String message) {
        this.errors.add(this.path + ": " + message);
    }
}
