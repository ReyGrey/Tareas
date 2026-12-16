# RsNpc

Plugin de NPCs con modelos de Blockbench (`.bbmodel`) para Paper 1.21. Cada cubo del modelo se muestra como una cabeza de jugador con su propio skin (subido a MineSkin), y las piezas se envían por paquetes con display entities.

Autor: **Rias Dev**. Basado en el código de `hellNaPc-1.0.4.jar`, decompilado con Vineflower 1.12.0 y renombrado a RsNpc.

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
- Menú: `/rsnpc` sin argumentos (o `/rsnpc gui`) abre la GUI. Ver [GUI](#gui).
- Permiso: `rsnpc.admin` (por defecto, OP).
- Configura la API key con `/rsnpc setkey <key>`.
- Pon los modelos en `plugins/RsNpc/models/`. Si un modelo tiene una animación llamada `idle`, se usa por defecto.

## GUI

Requiere el permiso `rsnpc.admin`. Los botones ejecutan los mismos subcomandos de `/rsnpc`, así que validan y responden igual que si escribieras el comando. Cuando un botón necesita texto (un id, un nombre, una skin...), el menú se cierra y te lo pide por el chat; escribe `cancelar` para volver. La pregunta caduca al minuto.

- **Lista de NPCs** (paginada): clic para editar, shift + clic derecho para eliminar. Botones para crear NPC, ver modelos y recargar.
- **Crear NPC**: escribe el id y elige *jugador* o *modelo* (si es modelo, eliges el `.bbmodel` de una lista). Se crea en tu posición.
- **Editor de NPC**:
  - Ir al NPC, traerlo a tu posición, centrarlo en el bloque y hacer que te mire.
  - Seguir con la mirada (off, 5, 10 o 20 bloques) y activar o quitar el brillo.
  - Nombre visible, cambiar id y escala (clic +0.1, clic derecho -0.1, shift + clic para escribirla).
  - Atributos: invisible, en llamas, silencioso; y en NPCs de jugador también en el suelo, temblando, pose y usar objeto.
  - Acciones al hacer clic: añadir (`[clic] [tipo] [valor]`, por ejemplo `right message Hola`), subir, bajar, eliminar y borrar todas.
  - NPC de jugador: skin y equipo (pone el objeto que tengas en la mano; clic derecho lo quita).
  - NPC de modelo: animaciones (clic la pone como animación de reposo, clic derecho la reproduce una vez).
  - Eliminar, con confirmación.
- **Modelos**: estado de cada `.bbmodel` (listo, faltan texturas o con error) y botones para bakear uno o todos.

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
