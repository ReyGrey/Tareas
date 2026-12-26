# RsTexturs

Plugin de NPCs y **jefes** con modelos de Blockbench (`.bbmodel`) para Paper 1.21.9 a 26.3. Cada cubo del modelo se muestra como una cabeza de jugador con su propio skin (subido a MineSkin), y las piezas se envían por paquetes con display entities.

Autor: **Rias Dev**. Basado en el código de `hellNaPc-1.0.4.jar`, decompilado con Vineflower 1.12.0 (antes se llamaba RsNpc).

## Requisitos

- **Paper 1.21.9 a 26.3**, con **Java 21 o superior**. El jar está compilado para Java 21, así que funciona en 1.21.9-1.21.11 con Java 21 y en 26.x con Java 25 (que es lo que exige Paper 26.x).
- [PacketEvents](https://modrinth.com/plugin/packetevents) **2.15.1** (obligatorio; las versiones anteriores a 2.14.0 no soportan 26.3).
- Los jugadores necesitan cliente 1.21.9 o superior para ver los sprites.
- PlaceholderAPI (opcional)
- Una API key de [MineSkin](https://mineskin.org/)

## Compilar

Con JDK 21 o superior (el perfil `paper-26.3` necesita JDK 25):

```bash
mvn package
```

El jar queda en `target/RsTexturs-<versión>.jar`. Se compila contra la API de Paper 1.21.9, la versión más baja soportada, para no usar nada que no exista en ella. Para comprobar que tampoco se usa API eliminada en la versión más alta:

```bash
mvn package -Ppaper-26.3
```

Si el servidor está fuera del rango 1.21.9-26.3, el plugin arranca igual pero avisa en la consola. Paper no lo carga en versiones anteriores a 1.21.9 (`api-version: '1.21.9'`).

## Uso

- Comando: `/rstexturs` (alias `/rst`, `/npc`). Ayuda: `/rst help`.
- Menú: `/rst` sin argumentos (o `/rst gui`) abre la GUI. Ver [GUI](#gui).
- Jefes: `/rst boss`. Ver [Jefes](#jefes).
- Permiso: `rstexturs.admin` (por defecto, OP).
- Configura la API key con `/rst setkey <key>`.
- Pon los modelos en `plugins/RsTexturs/models/`. Si un modelo tiene una animación llamada `idle`, se usa por defecto.

## GUI

Requiere el permiso `rstexturs.admin`. Se abre con `/rst` o `/rst gui`. Los botones ejecutan los mismos subcomandos de `/rst`, así que validan y responden igual que los comandos.

**Todo lo que se escribe usa la Dialog API de Paper**: crear NPC, nombre visible, id, skin, escala, radio de mirada, nuevas acciones y las confirmaciones de borrado se piden en un formulario (diálogo) con botones *Guardar* y *Cancelar*. *Cancelar* vuelve al menú; `Esc` cierra el diálogo sin cambios.

**Diseño**: el de `rs_npc_edit.yml` (títulos `ʚ RS NPC … ɞ`, cristales amarillos `@ RS NPC`, degradados, sonidos de trampilla al abrir y de palanca al hacer clic). Menús, diálogos y mensajes del chat usan sprites de MiniMessage (`<sprite>` y `<head>`). El atlas de los sprites se elige solo según la versión (`blocks` en 1.21.9-1.21.10, `items` desde 1.21.11); se puede forzar en `config.yml` → `gui.sprite-atlas`.

- **Inicio (RS NPC EDIT)**: distribución de `rs_npc_edit.yml`. Todos los NPC, todas las animaciones, crear NPC, **todos los jefes** (ranura 31), bake de todos los modelos, recargar, cerrar y tu información (nombre y ping).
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
- **Jefes (RS BOSS LISTA)**: cada jefe con su vida, daño, modelo, fases, habilidades y cuántos hay vivos. Click lo invoca en tu posición; shift + click derecho elimina los vivos de ese tipo. Botones para spawners, recargar jefes, ver los avisos de carga y eliminar todos.
- **Spawners (RS BOSS SPAWNERS)**: click para ir, shift + click derecho para eliminar. *Crear spawner* abre un diálogo con id, jefe, tiempo de reaparición y rango de activación, y lo crea en tu posición.

## Jefes

Los jefes se escriben en `plugins/RsTexturs/bosses/*.yml` (cada archivo puede tener varios). La primera vez se crea `ejemplo.yml` con dos jefes comentados: `diablo_infernal` (con modelo, fases, habilidades y esbirros) y `caballero_oscuro` (sin modelo).

Cada jefe es un mob real (por ejemplo un zombi) que pone la IA, la vida y la hitbox. Si tiene `model`, el mob se vuelve invisible y el modelo lo sigue; las animaciones `idle`, `walk`, `attack`, `hurt`, `death` y `spawn` se ponen solas según lo que haga. Los jefes no se guardan en el mundo: si el chunk se descarga o el servidor se reinicia, desaparecen, y los spawners los vuelven a crear.

### Comandos

| Comando | Qué hace |
|---|---|
| `/rst boss list` | Lista los jefes y cuántos hay vivos |
| `/rst boss spawn <jefe> [cantidad] [mundo x y z]` | Invoca en tu posición, o en la indicada (también desde consola o bloques de comandos) |
| `/rst boss killall [jefe]` | Elimina los jefes vivos sin botín |
| `/rst boss info <jefe>` | Estadísticas y dónde están los vivos |
| `/rst boss reload` | Recarga los .yml de jefes (también lo hace `/rst reload`) |
| `/rst boss errors` | Muestra los avisos de la última carga |
| `/rst boss spawner create <id> <jefe> [segundos] [rango]` | Spawner en tu posición: reaparece a los *segundos* de morir, cuando hay un jugador a menos de *rango* bloques |
| `/rst boss spawner remove\|tp <id>` / `list` | Gestionar spawners (se guardan en `spawners.yml`) |

### Opciones del jefe

| Clave | Por defecto | Descripción |
|---|---|---|
| `display-name` | el id | Nombre (MiniMessage) |
| `model` | — | Modelo de `models/` sin `.bbmodel`. Si no existe, se ve el mob normal |
| `model-scale` | 1 | Tamaño del modelo |
| `entity` | zombie | Mob con IA: zombie, husk, skeleton, wither_skeleton, piglin_brute, ravager, vindicator... |
| `hitbox-scale` | 1 | Atributo `scale` del mob (tamaño de la hitbox real) |
| `health`, `damage`, `armor`, `speed`, `follow-range`, `knockback-resistance` | 100, 6, 0, 0.25, 32, 0.5 | Atributos |
| `leash` | 0 (off) | Si se aleja más de N bloques de donde apareció, vuelve |
| `immune` | — | Causas de daño que no le afectan: `FALL`, `FIRE`, `FIRE_TICK`, `LAVA`, `DROWNING`, `SUFFOCATION`, `PROJECTILE`... |
| `silent` | true si tiene modelo | Sin sonidos del mob base |
| `view-distance` | 64 | Distancia a la que se ve el modelo |
| `bossbar` | activada | `enabled`, `text`, `color` (PINK, BLUE, RED, GREEN, YELLOW, PURPLE, WHITE), `style` (PROGRESS, NOTCHED_6/10/12/20), `range` |
| `hologram` | nombre y vida | Líneas sobre el modelo; `[]` para ninguna |
| `animations` | idle, walk, attack, death | Nombres de las animaciones del modelo: `idle`, `walk`, `attack`, `hurt`, `death`, `spawn` |
| `phases` | — | Lista con `name`, `health-below` (%), y opcionales `damage`, `speed`, `message`, `animation` |
| `skills` | — | Habilidades (abajo) |
| `drops` | — | `material`, `amount` (`2` o `1-3`), `chance` (0-1), `name`, `lore`; o `command` con `to: killer\|top\|all` |
| `xp` | 0 | Experiencia al morir |
| `spawn-message`, `death-message` | — | Mensajes a los jugadores en `message-range` (64) bloques |
| `remove-minions-on-death` | true | Quita los esbirros al morir el jefe |

Marcadores en textos: `%boss%`, `%health%`, `%max_health%`, `%health_percent%`, `%phase%`, `%player%`, `%world%`, `%x%`, `%y%`, `%z%`. En `death-message` además `%killer%`, `%top1%`…`%top3%` y `%top1_damage%`…`%top3_damage%`.

### Habilidades

```yaml
skills:
  - name: onda-de-fuego      # opcional, sale en los errores
    trigger: timer           # spawn, timer, attack, damaged, phase, death, target
    interval: 160            # solo timer, en ticks (20 = 1 s)
    chance: 1.0              # 0 a 1
    cooldown: 0              # ticks
    phases: [furia]          # solo en estas fases ("inicio" es antes de la primera)
    health-below: 101        # solo con la vida (%) por debajo...
    health-above: -1         # ...o por encima
    need-target: true        # timer: solo si el jefe tiene objetivo
    targeter: nearby         # self, target, nearby, random, all
    radius: 6                # nearby y random
    amount: 1                # random
    mechanics:
      - type: damage
        amount: 7
```

`trigger: phase` necesita `phase: <nombre>`. En `attack` el objetivo `target` es la víctima, en `damaged` quien le golpeó. Cada mecánica puede llevar su propio `targeter` (y `radius`/`amount`).

| Mecánica | Parámetros |
|---|---|
| `message`, `actionbar` | `text` |
| `title` | `title`, `subtitle`, `fade-in`, `stay`, `fade-out` |
| `sound` | `sound` (ej. `entity.blaze.shoot`), `volume`, `pitch` |
| `particle` | `particle`, `count`, `spread`, `speed`, `y-offset`; `color` para dust; `material` para block/item |
| `damage` | `amount` |
| `heal` | `amount` o `percent` |
| `potion` | `effect` (ej. `slowness`), `duration` (ticks), `level` |
| `ignite` | `ticks` |
| `knockback`, `pull` | `strength`, `up` |
| `leap` | `strength`, `up` (el jefe salta hacia el objetivo) |
| `teleport` | `behind` (el jefe aparece detrás del objetivo) |
| `lightning` | `damage` (rayo visual sin quemar; daño opcional) |
| `explosion` | `power`, `fire`, `break-blocks` (false por defecto) |
| `shoot` | `projectile` (fireball, small_fireball, dragon_fireball, wither_skull, arrow, snowball, shulker_bullet), `speed`, `damage` |
| `summon` | `boss: <id>` o `entity: <tipo>`, `amount`, `spread`. Los esbirros no sueltan botín |
| `command` | `command`, `as: console\|player` |
| `animation` | `name` (animación del modelo) |
| `delay` | `ticks` (espera antes de las siguientes mecánicas) |

Los errores del yml no impiden cargar el resto: se avisa en la consola con la ruta exacta (por ejemplo `ejemplo.yml.diablo_infernal.skills[2].mechanics[1]: ...`) y se salta solo lo que está mal. Revísalos con `/rst boss errors`.

El jefe no se hace daño a sí mismo ni a sus esbirros (con explosiones, proyectiles, etc.), no se quema al sol, no se transforma (zombi ahogado, piglin en el overworld) y los slimes no se dividen.

### Jefes incluidos

`examples/jefes.yml` trae tres jefes listos para usar con modelos que ya tienes:

| Jefe | Modelo | Entidad base | Estilo |
|---|---|---|---|
| `mago_oscuro` | `wizard-npc` | zombie | 450 ❤. Esferas teledirigidas, rayos sobre jugadores al azar desde el 60 %, pulso que empuja, se teletransporta tras quien le golpea y, al 25 %, invoca 3 vex |
| `asesino_sombras` | `lr_assassin` | vindicator | 320 ❤, muy rápido. Aparece a la espalda de un jugador y lo apuñala, lanza cuchillas (tres seguidas desde el 50 %), golpe envenenado |
| `centurion` | `roman_soldier` | husk | 900 ❤, lento y casi sin retroceso. Salto aplastante con daño en área, pilum, golpe de escudo; al 50 % grita, se fortalece e invoca 2 vindicator; al 15 % recupera un 8 % de vida |

Instalación: copia `jefes.yml` a `plugins/RsTexturs/bosses/`, los modelos `wizard-npc.bbmodel`, `lr_assassin.bbmodel` y `roman_soldier.bbmodel` a `plugins/RsTexturs/models/`, haz `/rst boss reload` y, con tu API key de MineSkin, `/rst bake all`. Después, `/rst boss spawn mago_oscuro` o el menú de jefes.

## Migrar desde RsNpc o hellNaPc

**Desde RsNpc**: quita `RsNpc-*.jar`, pon `RsTexturs-*.jar` y arranca. Si existe `plugins/RsNpc/` y todavía no `plugins/RsTexturs/`, el plugin **copia** los datos (configuración, API key, modelos, NPCs y caché) al arrancar; la carpeta antigua no se toca, bórrala cuando compruebes que todo está bien.

| Antes (RsNpc) | Ahora |
|---|---|
| `/rsnpc`, `/rnpc` | `/rstexturs`, `/rst` (`/npc` se mantiene) |
| `rsnpc.admin` | `rstexturs.admin` |
| `%rsnpc_online%`, `%rsnpc_world_players%` | `%rstexturs_online%`, `%rstexturs_world_players%` (los antiguos siguen funcionando) |

**Desde hellNaPc**: para el servidor, quita `hellNaPc-*.jar`, renombra `plugins/hellNaPc/` a `plugins/RsTexturs/` y pon `RsTexturs-*.jar`. Cambia `hellnapc.admin` por `rstexturs.admin` y los marcadores `%hellnapc_...%` por `%rstexturs_...%`.
