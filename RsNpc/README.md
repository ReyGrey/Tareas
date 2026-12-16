# RsNpc

Plugin de NPCs con modelos de Blockbench (`.bbmodel`) para Paper 1.21. Cada cubo del modelo se muestra como una cabeza de jugador con su propio skin (subido a MineSkin), y las piezas se envían por paquetes con display entities.

Es el código de `hellNaPc-1.0.4.jar` decompilado con Vineflower 1.12.0 y renombrado a RsNpc.

## Requisitos

- Paper 1.21.x y Java 21
- [PacketEvents](https://modrinth.com/plugin/packetevents) 2.12+ (obligatorio)
- PlaceholderAPI (opcional)
- Una API key de [MineSkin](https://mineskin.org/)

## Compilar

```bash
mvn package
```

El jar queda en `target/RsNpc-<versión>.jar`.

## Uso

- Comando: `/rsnpc` (alias `/rnpc`, `/npc`). Ayuda: `/rsnpc help`.
- Permiso: `rsnpc.admin` (por defecto, OP).
- Configura la API key con `/rsnpc setkey <key>`.
- Pon los modelos en `plugins/RsNpc/models/`. Si un modelo tiene una animación llamada `idle`, se usa por defecto.

## Migrar desde hellNaPc

Al cambiar el nombre del plugin cambia su carpeta de datos:

1. Para el servidor y quita `hellNaPc-*.jar` de `plugins/`.
2. Renombra `plugins/hellNaPc/` a `plugins/RsNpc/`. Así conservas `config.yml`, la API key, los modelos y la caché (`cache/npc.yml`, `cache/textures.yml`, `cache/skins/`).
3. Copia `RsNpc-*.jar` a `plugins/` y arranca.

Otros cambios de nombre:

| Antes | Ahora |
|---|---|
| `/hellnapc`, `/hnpc` | `/rsnpc`, `/rnpc` (`/npc` se mantiene) |
| `hellnapc.admin` | `rsnpc.admin` |
| `%hellnapc_online%`, `%hellnapc_world_players%` en acciones de NPC | `%rsnpc_online%`, `%rsnpc_world_players%` |
| `mineskin.user-agent: "hellNaPc/1.0"` | `"RsNpc/1.0"` |
