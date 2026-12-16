# RsNpc

Plugin de NPCs con modelos de Blockbench (`.bbmodel`) para Paper 1.21.9 a 26.3. Cada cubo del modelo se muestra como una cabeza de jugador con su propio skin (subido a MineSkin), y las piezas se envían por paquetes con display entities.

Autor: **Rias Dev**. Basado en el código de `hellNaPc-1.0.4.jar`, decompilado con Vineflower 1.12.0 y renombrado a RsNpc.

## Requisitos

- **Paper 1.21.9 a 26.3**, con **Java 25**. Paper 26.x ya exige Java 25; en 1.21.9-1.21.11 tienes que arrancar el servidor con Java 25 en lugar de Java 21.
- [PacketEvents](https://modrinth.com/plugin/packetevents) **2.15.1** (obligatorio; las versiones anteriores a 2.14.0 no soportan 26.3).
- Los jugadores necesitan cliente 1.21.9 o superior para ver los sprites.
- PlaceholderAPI (opcional)
- Una API key de [MineSkin](https://mineskin.org/)

## Compilar

Con JDK 25:

```bash
mvn package
```

El jar queda en `target/RsNpc-<versión>.jar`. Se compila contra la API de Paper 1.21.9, la versión más baja soportada, para no usar nada que no exista en ella. Para comprobar que tampoco se usa API eliminada en la versión más alta:

```bash
mvn package -Ppaper-26.3
```

Si el servidor está fuera del rango 1.21.9-26.3, el plugin arranca igual pero avisa en la consola. Paper no lo carga en versiones anteriores a 1.21.9 (`api-version: '1.21.9'`).

## Uso

- Comando: `/rsnpc` (alias `/rnpc`, `/npc`). Ayuda: `/rsnpc help`.
- Menú: `/rsnpc` sin argumentos (o `/rsnpc gui`) abre la GUI. Ver [GUI](#gui).
- Permiso: `rsnpc.admin` (por defecto, OP).
- Configura la API key con `/rsnpc setkey <key>`.
- Pon los modelos en `plugins/RsNpc/models/`. Si un modelo tiene una animación llamada `idle`, se usa por defecto.

## GUI

Requiere el permiso `rsnpc.admin`. Se abre con `/rsnpc` o `/rsnpc gui`. Los botones ejecutan los mismos subcomandos de `/rsnpc`, así que validan y responden igual que los comandos.

**Todo lo que se escribe usa la Dialog API de Paper**: crear NPC, nombre visible, id, skin, escala, radio de mirada, nuevas acciones y las confirmaciones de borrado se piden en un formulario (diálogo) con botones *Guardar* y *Cancelar*. *Cancelar* vuelve al menú; `Esc` cierra el diálogo sin cambios.

**Diseño**: el de `rs_npc_edit.yml` (títulos `ʚ RS NPC … ɞ`, cristales amarillos `@ RS NPC`, degradados, sonidos de trampilla al abrir y de palanca al hacer clic). Menús, diálogos y mensajes del chat usan sprites de MiniMessage (`<sprite>` y `<head>`). El atlas de los sprites se elige solo según la versión (`blocks` en 1.21.9-1.21.10, `items` desde 1.21.11); se puede forzar en `config.yml` → `gui.sprite-atlas`.

- **Inicio (RS NPC EDIT)**: distribución de `rs_npc_edit.yml`. Todos los NPC, todas las animaciones, crear NPC, bake de todos los modelos, recargar, cerrar y tu información (nombre y ping).
- **Lista de NPCs**: paginada. Click para editar, shift + click derecho para eliminar (con confirmación).
- **Crear NPC**: diálogo con id, tipo (jugador o cualquier modelo de `models/`) y nombre visible opcional. Se crea en tu posición.
- **Todas las animaciones**: modelos con animaciones y, dentro de cada uno, sus animaciones. Click reproduce la animación en todos los NPC con ese modelo.
- **Editor de NPC**:
  - Ir al NPC, traerlo, centrarlo y hacer que te mire.
  - Seguir con la mirada (click: off, 5, 10, 20; click derecho: barra de 0 a 64) y brillo.
  - Nombre visible, id y escala (click +0.1, click derecho -0.1, shift + click: barra de 0.1 a 10).
  - Atributos, acciones (añadir con diálogo, subir, bajar, eliminar, borrar todas).
  - NPC de jugador: skin y equipo (pone el objeto de tu mano; click derecho lo quita).
  - NPC de modelo: animaciones (click: animación de reposo; click derecho: reproducir una vez).
  - Eliminar, con confirmación.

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
