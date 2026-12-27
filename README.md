# Prism Engine 0.25 (NeoForge 1.21.1, cliente y servidor)

## Probar (necesita JDK 21)
    ./gradlew runClient        (Windows: gradlew.bat runClient)

En un mundo:
    /prism play prismengine:fuego_mano     (pulsa F5 para ver la tercera persona)
    /prism play prismengine:orbe_arcano
    /prism play prismengine:nova
    /prism play prismengine:ascension      (varias capas a la vez)
    /prism play prismengine:rayo
    /prism play prismengine:estela    (da golpes; F5 para verla mejor)
    /prism play prismengine:portal
    /prism profile    (mide cada etapa durante 200 fotogramas)
    /prism stress 100 prismengine:orbe_arcano   y luego  /prism stats
    /prism remove all

Al escribir el id sale la lista de prisms (y filtra por cualquier parte del nombre).

Compilar el jar: `./gradlew build` (queda en build/libs).

## Crear o editar efectos sin reiniciar
Guarda el archivo en `run/prisms/<modid>/<nombre>.prism` (en un juego normal: `.minecraft/prisms/...`).
Se recarga al guardar. Id resultante: `<modid>:<nombre>`.
Dentro de un mod: `assets/<modid>/prism/<nombre>.prism` (se recarga con F3+T).

## Editor

Se activa con `editorEnabled = true` en `config/prismengine-common.toml`. Se abre con `/prism editor`
o con el botón del menú principal.

**Inspector**: las secciones (Transform, Look, Emission, Motion, Color) empiezan cerradas; clic para abrirlas.
Los números se escriben o se arrastran (Shift para ajustar fino).

**Viewport**
- Arrastrar con el izquierdo: orbitar. Con el derecho: desplazar. Rueda: zoom.
- `Q` solo ver, `W` mover (flechas X/Y/Z o el cuadrado central), `R` escalar, `F` recentrar.
- Con una capa seleccionada se mueve su `position`; en "Effect settings", el `anchor.offset`.
- Botones Front, Side, Top y Reset.
- Varias capas a la vez: `Select all` / `Ctrl+A`, o `Ctrl+clic`. `W` las mueve juntas y `R` las escala juntas.

**Línea de tiempo**
- `<` `>` avanzan un tick, `Stop` vuelve al inicio, `Loop` y `length` cambian el ciclo.
- Cada capa tiene: desplegar curvas, ojo (ocultar), candado (bloquear) y `curve` (animar una propiedad).
- Clips: arrástralos o estira sus bordes. Clic derecho: añadir, partir o borrar. Doble clic en hueco: nuevo clip.
- Ráfagas (rombos, solo sprites): clic derecho, "add burst here". Arrastra para moverlas.
- Curvas: clic derecho o doble clic para añadir un punto; arrástralo. Clic derecho en el punto:
  linear, smooth, step o borrar.
- Ctrl + rueda: zoom en el tiempo. Shift + rueda: desplazar. Rueda: subir y bajar pistas.
- El ojo solo afecta a la vista previa, no se guarda en el archivo.

Ctrl+Z / Ctrl+Y deshacer y rehacer, Ctrl+S guardar, espacio pausar.

## Editor de shaders (grafo de nodos)

Se abre con `/prism shaders`, con el botón **Shaders** del editor de efectos, o desde una capa (`new shader`).

Hay dos tipos:
- **Material**: para sprites, trail, beam y mesh. Negro es transparente.
- **Screen**: cambia lo que ve el jugador (bajo el HUD).

Uso:
1. `New` y elige una plantilla (fire, portal, energy, underwater, damage...) o empieza vacío.
2. Clic en un bloque de la izquierda para añadirlo.
3. Arrastra desde el punto de un bloque hasta otro. Si sueltas en un hueco, propone bloques.
4. Cada bloque muestra en miniatura lo que produce; los números se arrastran.
5. Guarda. Se crea `prisms/<modid>/<nombre>.prismshader`.

Controles: arrastrar el fondo mueve el lienzo, rueda zoom, `F` encuadra, clic derecho añade bloques,
clic derecho en una entrada quita el cable, `Supr` borra, `Ctrl+D` copia, `Ctrl+Z/Y/S`.

Para usar un material: en el inspector de la capa, `material` y elige uno marcado como `shader`.
Para un efecto de pantalla: botón `Apply in game`, o `/prism screen mymod:nombre` y `/prism screen off`.
Desde código: `ScreenEffects.set(id)` y `ScreenEffects.clear()`.

### Simple y avanzado

- **Simple** muestra los bloques fáciles. Los de `Effects` hacen un efecto entero con un solo cable.
- El `+` de un bloque enseña sus ajustes avanzados. **Advanced** los muestra todos y añade `Math` y `Code`.
- **Code**: escribes GLSL. Entradas `a b c d` (vec4), `uv`, `Time`, `particleAge`, `particleRandom`.
  Puede ser una expresión (`sin(uv.x * 10.0 + Time)`) o varias líneas con `return` de un `vec4`.
  Un bucle infinito puede congelar el juego.
- **Imágenes propias**: PNG en `prisms/<modid>/textures/<nombre>.png`, se usan como `modid:nombre`.
- `particleAge` y `particleRandom` solo varían en sprites; en trail, beam y mesh valen 0.
- En `Result`, `look: solid` tapa lo de detrás (humo oscuro) en vez de sumar luz.

### Menú, selección y grupos

- Clic derecho (o Shift+A) en el lienzo: menú con carpetas que se abren al pasar el ratón.
- Ctrl+clic o Shift+arrastrar selecciona varios. Ctrl+A todos. Ctrl+G agrupa, Ctrl+Shift+G desagrupa.
- Un grupo necesita **un solo resultado**. Lo que entraba desde fuera se vuelve entrada del bloque y los
  ajustes quedan como avanzados (`+`). No se pueden anidar grupos.
- Con el grupo seleccionado: renombrarlo y **Save block** (queda en `prisms/blocks/` y en la carpeta My blocks).

### Shaders en bloques, ítems y entidades

- En el editor: **use on** → `Item` (el de tu mano), `Block` (el que mirabas), `Mob` (el que mirabas), `Me`, `Off`.
- Comando: `/prism shader <block|item|entity> <id> <shader|off>` y `/prism shader clear`.
- Código: `PrismShaders.bind(PrismShaders.Target.ITEM, itemId, shaderId)` o `PrismShaders.bind(entity, shaderId)`.
- Las asignaciones por tipo se guardan en `prisms/bindings.json`.
- Se dibuja como una capa encima del modelo. No cubre armaduras ni bloques con modelo propio (cofres, carteles).
  En bloques se usa la forma de colisión, en un radio de 16.

### Parámetros desde código

Bloques `parameter` y `color_parameter` con un nombre. `ShaderParams.set("power", 0.8f)` o
`/prism param power 0.8`.

### Deformación, profundidad y fotograma anterior

- Entradas `push out` y `move points` de `Result` (bloques `ripple` y `wobble`). Se ven en las vistas
  Ring, Sphere, Particles y Beam, no en Flat.
- Efectos de pantalla: carpeta `World` (distancia, contornos, niebla, onda de escaneo) y `Feedback`
  (estelas, fotograma anterior). Las estelas solo se ven al aplicar el efecto en el juego.

### Formato `.prismshader`

```json
{
  "format": 1,
  "kind": "material",
  "nodes": {
    "noise": {"type": "clouds", "scale": 4},
    "flame": {"type": "circle", "size": 0.85},
    "result": {"type": "material_output", "shape": "@flame", "brightness": 1.4}
  }
}
```

- `kind`: `material` o `screen`, con un nodo `material_output` o `screen_output` respectivamente.
- Cada entrada es un valor o `"@id"` para conectarla con otro nodo. `at: [x, y]` es opcional.
- En la capa del `.prism`: `"shader": "mymod:nombre"`.

Nodos: `flames`, `electricity`, `vortex`, `shield`, `rays`, `dissolve`, `age`, `random`, `unique`, `wobble`, `ripple`, `parameter`, `color_parameter`, `color`, `number`, `position`, `time`, `image`, `particle`, `circle`, `ring`, `gradient`, `stripes`, `star`, `edges`, `clouds`, `cells`, `sparkles`, `scroll`, `distort`, `swirl`, `wave`, `zoom`, `polar`, `pixelate`, `colorize`, `brightness`, `sharpen`, `invert`, `grayscale`, `hue`, `multiply`, `add`, `subtract`, `mix`, `pulse`, `view`, `blur`, `split`, `vignette`, `film`, `shake`, `zoom_blur`, `depth`, `outline`, `distance_fog`, `scan`, `world_position`, `trails`, `previous`, `divide`, `power`, `minimum`, `maximum`, `remap`, `clamp`, `math`, `step`, `modulo`, `compare`, `distance`, `angle`, `split_channel`, `combine`, `code`, `material_output`, `screen_output`.
Los nombres de sus entradas están en `NodeTypes.java`.

## Formato 1 (para ti o para una IA)
JSON sin comentarios. Un campo desconocido es un error.

Raíz: format (1), duration (s, 0.05-600, def. 1), loop (def. false), anchor, layers (1-16).

anchor:
- type: world | entity | hand (def. world)
- side: main | off
- offset: [x,y,z] bloques, en tercera persona y mundo
- motion: [x,y,z] bloques/s, solo anclaje world
- firstPersonOffset: [derecha, arriba, profundidad] (def. [0.36,-0.28,-0.65]; -z es hacia delante)
- firstPersonScale: def. 0.4

layer:
- type: sprites (def.) | trail | beam | mesh | scan | sound | shake | flash | light
- glow: bloom de esta capa, 0-4 (def. 0 = sin bloom)
- glowRadius: tight | normal (def.) | wide
- material: textura assets/<modid>/textures/prism/<nombre>.png (def. prismengine:glow)
- space: local (sigue al ancla) | world (deja rastro); en primera persona va con la cámara salvo que la capa use orient + world
- rate: sprites/s (0-2000); burst: ráfaga (0-2000); hace falta uno de los dos
- life: s (0.05-30)
- position, velocity, acceleration: [x,y,z]
- spread: dispersión inicial; velocityRandom: variación de velocidad
- size: [inicial, final] en bloques
- color: 1 a 8 valores "#RRGGBB" o "#RRGGBBAA"
- at: anchor (def.) | feet | body
- start, stop: segundos del ciclo en los que emite la capa
- clips: en vez de start/stop, varias ventanas: `[[0, 0.5], [1, 1.5]]` (máx. 16)
- bursts: ráfagas sueltas de sprites, `[[segundo, cantidad], ...]` (máx. 32)
- curves: propiedades animadas, `{"rate": [[0, 0], [1, 2, "smooth"], [2, 1]]}`.
  Canales: rate, speed (velocidad inicial), size, alpha (multiplicadores 0-10) y x, y, z (bloques).
  Cada punto es `[segundo, valor]` o `[segundo, valor, "linear"|"smooth"|"step"]`.
  `speed` solo actúa en sprites; en trail, beam y mesh, `rate` no hace nada.
- ring: nace en un círculo horizontal de ese radio; radial: velocidad hacia fuera
- orbit: grados/s de giro alrededor del origen (solo space local)

### Comunes a todos los tipos
type, material, shader, at, start, stop, clips, curves, color, glow, glowRadius, position.
Los campos space, rate, burst, bursts, spread, velocity*, size, ring, radial y orbit son solo de sprites.

- trail: life (s que dura cada punto), width [cabeza, cola]
- beam: aim "offset" (usa to [x,y,z]) o "look" (hacia donde se mira, con length); width, segments 2-64,
  jitter (zigzag), flicker (cambios por segundo), strands 1-6
- mesh: shape ring | sphere | cylinder; radius [inicio, fin]; height (cylinder); width (grosor del ring);
  spin (grados/s), scroll (vueltas de textura/s), tile (repeticiones)

En beam y mesh, color, width y radius avanzan entre start y stop.

### Dirección, fricción y suelo
- orient: none (def.) | look | flat. Con look, x = derecha, y = arriba y z = hacia donde miras (position,
  velocity, spread, curvas x/y/z y el `to` de los beam). flat usa solo el giro horizontal. acceleration siempre
  va en ejes del mundo (la gravedad es la gravedad). En la vista previa del editor no se rota.
- anchor.lock: true fija la dirección al lanzar; girar la cámara ya no curva el efecto.
- drag: fricción 0-20 (solo sprites); frena las partículas, ideal para llamaradas.
- ground: true pega el punto de emisión al suelo (hasta 1,5 bloques por encima y 6 por debajo). Si no hay suelo
  no emite, y con orient flat solo emite donde la mira pase a menos de 2,5 bloques de él.

### Reacción en mobs (hit)
Bloque opcional en la raíz. Solo visual, no hace daño.

    "hit": { "prism": "prismengine:igni_burn", "shader": "prismengine:igni_burn",
             "range": 7, "angle": 28, "speed": 13, "time": 3 }

Los seres vivos dentro del cono (range en bloques, angle = medio ángulo) reciben ese prism y, si se indica,
el material durante time segundos, a medida que avanza el frente (speed bloques/s).

## Igni (ejemplo)
    /prism cast prismengine:igni   (habilidad completa: brazo, carga y llamarada)
    La tecla "Cast Igni" viene sin asignar; ponla en Controles. Se desactiva con exampleAbility = false.
    /prism play prismengine:igni   (solo el efecto)

Una llamarada sale de la mano, avanza recta ensanchándose, con chispas y humo; los mobs alcanzados arden.

### Onda de escáner (type: scan)
Una onda que ilumina el terreno y las entidades según su distancia al centro, con el contorno de los bloques.
- life: segundos que tarda en llegar al radio final. start: cuándo sale. Varias capas = varios pulsos.
- radius: [inicio, fin] en bloques. width: [inicio, fin] del rastro iluminado detrás del frente.
- grid: fuerza de los contornos y parpadeo de bloques (0 = onda lisa, hasta 2). color: a lo largo de la onda.
- El centro se fija al salir la onda. Se ve en el juego, no en la vista previa del editor. Sin probar con Iris.

    /prism play prismengine:scanner

## Animaciones y habilidades (0.25)
Usa playerAnimator (de KosmX, ya sin mantenimiento activo), incluida dentro del jar: no hay que instalar nada.

    /prism cast <habilidad> [objetivos]
    /prism anim <animación> [jugadores]  |  anim stop [jugadores]

Desde tu mod, en el servidor (hilo principal):

    PrismAbilities.cast(player, ResourceLocation.parse("witcher:igni"));   // animación + línea de tiempo
    PrismAbilities.cancel(player);                                          // si le interrumpen
    PrismAnimations.play(player, id);  PrismAnimations.stop(player);       // solo animación

`cast` devuelve false si no existe, está en enfriamiento o alguien canceló el evento. Para aplicar el daño en
el momento justo, escucha en NeoForge.EVENT_BUS:

    @SubscribeEvent
    public static void onAbility(PrismAbilityEvent.Action event) {
        if (event.getName().equals("igni_release")) { /* daño en cono desde event.getCaster() */ }
    }

PrismAbilityEvent.Cast se puede cancelar (sin energía, silenciado...). El formato de `.prismability` y
`.prismanim` está en FORMATO.md. Van en `assets/<modid>/prism/` o en `prisms/<modid>/`.

Para incluir Prism dentro de tu mod (jar in jar), añádelo con `jarJar(implementation(...))` en su build.gradle;
playerAnimator viaja dentro.

## Sonido, sacudida, destello y luz
Son capas normales: se colocan en la línea de tiempo con start/stop o clips y admiten at, position, orient y curves.
sound, shake y flash se disparan al empezar cada clip (alpha en curves es su fuerza) y se debilitan con la distancia.

| Capa | Campos (def.) |
|---|---|
| sound | sound (obligatorio, p. ej. "minecraft:entity.blaze.shoot"), volume (1, 0-4; el juego recorta en 1), pitch (1, 0.5-2), range (24) |
| shake | strength (1.5 grados, 0-15), frequency (14 Hz), life (0.4 s), range (16) |
| flash | color (["#FFFFFFB0","#FFFFFF00"], el alfa es la intensidad), life (0.3 s), range (16) |
| light | color, radius [inicio, fin] ([6,6]), intensity (1, 0-4), flicker (0 = fija), follow (índice de capa de partículas, -1 = ninguna) |

La luz se pinta sobre bloques y entidades visibles (una pasada de pantalla para todas), no toca la iluminación
de Minecraft y no proyecta sombras. Con follow viaja con la primera partícula de esa capa (space world).

En `config/prismengine-common.toml` (lo lee cada cliente): cameraShake (0-2), screenFlash (0-1) y
dynamicLights (0-8 luces a la vez, def. 4). A 0 se desactivan.

## Colisiones y eventos (solo sprites, con space "world")
- collide: none (def.) | bounce | stop (se queda pegada) | die
- bounce: velocidad que conserva al rebotar (def. 0.5)
- onHit: prism que arranca donde una partícula toca un bloque por primera vez (si no pones collide, muere)
- onDeath: prism que arranca donde la partícula desaparece

Los prism lanzados por eventos hacen un solo ciclo aunque tengan loop, heredan color y tamaño, y hay topes:
4 eventos por efecto y tick y 3 encadenados. Ponlos en una capa con pocas partículas (p. ej. `burst: 1`).
Chocan con bloques, no con entidades. Es solo visual: no hace daño ni rompe nada.

Ejemplo: `/prism play prismengine:fireball` lanza una bola de fuego que estalla en la pared
(fireball.prism y fireball_impact.prism).

## Modelos 3D y texturas animadas (solo sprites)

| campo | qué hace |
|---|---|
| `model` | dibuja cada partícula como un modelo: `prismengine:sword`, `rune` (plano tumbado), `plane`, `rock`, `crystal`, `cube`, o el id de un `.obj` tuyo |
| `face` | `none`, `velocity` (la punta mira hacia donde vuela) o `look` (hacia donde miras) |
| `rotation` | [x, y, z] en grados |
| `tumble` | [x, y, z] en grados por segundo |
| `randomRotation` | grados al azar por partícula (0 a 180) |
| `solid` | tapa lo que hay detrás y usa la luz del mundo, en vez de brillar |
| `frames` | [columnas, filas] de una hoja de sprites (hasta 256 cuadros). Vale con o sin modelo |
| `fps` | cuadros por segundo; con 0 la hoja se recorre una vez en la vida de la partícula |
| `randomFrame` | cada partícula empieza en un cuadro distinto |

Tus modelos van en `prisms/<nombre>/models/espada.obj` (en la carpeta del juego) o en `assets/<nombre>/models/prism/espada.obj`, y se usan como `"model": "<nombre>:espada"`. Se centran y se escalan para que su lado más largo mida 1 (`size` manda), con un máximo de 20 000 triángulos. La textura es la del `material`; desde Blockbench exporta a OBJ y usa su PNG.

Ejemplos: `prismengine:espadas` (espadas, cristales y runas alrededor del cuerpo) y `prismengine:lluvia_espadas` (espadas que caen, se clavan y levantan escombros).

```
/prism spawn prismengine:lluvia_espadas ^ ^ ^6
/prism attach @s prismengine:espadas
```

## El servidor envía los efectos

Lo que haya en la carpeta `prisms/` del **servidor** (`.prism`, `.prismshader`, `textures/*.png`, `models/*.obj`) se envía a cada jugador al entrar, y los cambios se envían solos cada pocos segundos. Los jugadores no tienen que instalar nada salvo el mod.

- Límites: 2 MB por archivo, 16 MB en total, 512 archivos.
- Se guardan solo en memoria: al salir del servidor desaparecen y no tocan los archivos del jugador.
- Mientras estás conectado, los del servidor tienen prioridad sobre los tuyos con el mismo id.
- Un `.prismshader` del servidor ejecuta código GLSL en la gráfica del jugador. Quien no lo quiera puede poner `acceptServerFiles = false` en la configuración.

## Iris y shaderpacks

Con un shaderpack activo, Prism dibuja sus efectos y los materiales de mobs, bloques e ítems sobre la imagen ya terminada. Los efectos de la mano usan la misma proyección que la mano. Los materiales con shaderpack son **experimentales**: pueden parpadear un poco, no reciben la luz ni el desenfoque del pack y no siguen las deformaciones que este haga (hojas o agua que se mueven).

## Vista previa con escena

El botón **Scene** del visor pone suelo, unos bloques y un muñeco que levanta el brazo al empezar la línea de tiempo. Así se ven las ondas de escáner, las luces y los efectos que salen de la mano.

## Niebla volumétrica (0.23)

```
/prism spawn prismengine:niebla ^ ^ ^8
/prism spawn prismengine:nube_toxica ^ ^ ^7
/prism spawn prismengine:humo_explosion ^ ^ ^8
```

Se calcula a menor resolución: según `/prism quality`, a media pantalla con 36 pasos y hasta 40 volúmenes (high), 24 pasos y 16 (medium) o un cuarto de pantalla, 14 pasos y 6 (low). Con más de 6 a la vez se usan menos pasos en cada uno (mínimo 8). Las nieblas solapadas comparten el mismo ruido, así que se ven como una sola masa. La iluminan hasta 4 capas `light`. No tiene sombras ni rayos de sol; con shaderpack se dibuja sobre la imagen final.

Las partículas con `"soft": 0.3` se difuminan contra el suelo y las paredes en vez de cortarse.

## Entidades (0.22)

```
/prism attach @s prismengine:espectro     imágenes residuales (muévete y pulsa F5)
/prism attach @e[type=zombie,limit=1] prismengine:aura_fuego
/prism attach @s prismengine:tajo         estela al atacar con una espada
/prism spawn prismengine:vortice ^ ^ ^5
```

- `"from": "body"` en una capa de partículas las hace nacer sobre el modelo.
- `ghost` deja copias del modelo; en primera persona no ves las tuyas.
- `blade` dibuja el tajo entre `base` y `tip`, medidos en píxeles de la textura del objeto. Si tu arma es un modelo 3D, ajústalos.

El formato completo está en [FORMATO.md](FORMATO.md), pensado para dárselo a una IA.

En el editor: **New** ofrece copias de los ejemplos, y **Copy/Paste** (Ctrl+C / Ctrl+V) pasa capas entre efectos.

## Proyectiles

El servidor mueve el proyectil y decide contra qué choca; los clientes solo lo dibujan con un prism. No es una entidad de Minecraft y no se guarda con el mundo. Por sí mismo **no hace daño**: lo decides tú.

```java
PrismProjectile.of(ResourceLocation.parse("prismengine:orbe_disparo"))
        .from(player)                 // ojos, dirección y propietario
        .speed(26)
        .gravity(0)                   // bloques/s²
        .homing(objetivo, 180)        // opcional: grados por segundo
        .pierce(2)                    // entidades que atraviesa
        .impact(ResourceLocation.parse("prismengine:orbe_impacto"))
        .onEntityHit((shot, target) -> target.hurt(shot.damageSource(), 6))
        .onBlockHit((shot, hit) -> { })
        .launch();
```

Sin lanzador (una trampa, por ejemplo): `.at(level, posicion).direction(vector)`.

`shot.owner()` devuelve quien lo lanzó: un jugador, otra entidad o `null` (si nadie, o si ya no está). `shot.ownerId()` da su UUID y `shot.damageSource()` atribuye el daño al propietario. En `shot.data()` puedes guardar lo que quieras, como el nivel de la habilidad.

También hay eventos en el bus de NeoForge, para reaccionar a todos los proyectiles:

```java
NeoForge.EVENT_BUS.addListener((PrismProjectileEvent.HitEntity event) -> {
    Entity owner = event.getProjectile().owner();   // Player, Entity o null
    if (owner instanceof Player && event.getTarget() instanceof Villager) event.setCanceled(true);
});
```

| evento | cuándo | si se cancela |
|---|---|---|
| `Launch` | antes de salir | no se lanza |
| `HitEntity` | toca una entidad viva (nunca al propietario) | la atraviesa |
| `HitBlock` | toca un bloque | lo atraviesa |
| `End` | desaparece (`HIT_ENTITY`, `HIT_BLOCK`, `EXPIRED`, `UNLOADED`, `DISCARDED`) | no se puede |

Para rebotarlo, cambia el rumbo con `shot.setVelocity(...)` dentro de `onBlockHit`.

Prueba sin código (no hace daño):

```
/prism shoot prismengine:orbe_disparo prismengine:orbe_impacto 26
/prism shoot prismengine:orbe_disparo prismengine:orbe_impacto 14 0 seek
/prism shoot prismengine:orbe_disparo prismengine:orbe_impacto 20 15
```

`/prism shoot <prism> [impacto] [velocidad] [gravedad] [seek]`: `seek` persigue a la entidad que tengas delante.

## Distorsión (type: distort)

Deforma la imagen que hay detrás.

| campo | qué hace |
|---|---|
| `mode` | `wave` onda expansiva, `heat` aire caliente, `lens` lupa |
| `radius` | [inicial, final] en bloques |
| `strength` | fuerza, de 0 a 3 |
| `thickness` | ancho del anillo de una onda, de 0.05 a 1 |
| `life` | segundos que tarda la onda |

Se ven como mucho 8 a la vez. Ejemplo: `/prism spawn prismengine:calor ^ ^ ^5`.

## Calidad

`/prism quality low|medium|high` (se guarda; cada jugador la suya).

| | low | medium | high |
|---|---|---|---|
| partículas emitidas | 40 % | 70 % | 100 % |
| máximo de sprites | 5 000 | 10 000 | 20 000 |
| bloom y distorsión | no | sí | sí |
| luces | 2 | 4 | 8 |

Además, a partir de 24 bloques se emiten menos partículas (35 % a partir de 72). Las ráfagas pequeñas (hasta 8) no se recortan, para no romper la forma del efecto.

## Color y tamaño por lanzamiento
El mismo archivo, con otro color (RRGGBB) o tamaño (0.1-8). El color sustituye el tono y respeta brillo y blancos.

    /prism play prismengine:igni 2 40A0FF
    /prism spawn prismengine:nova ~ ~1 ~ 2 40A0FF
    /prism attach @s prismengine:igni hand 1.5 A040FF

Desde código:

    PrismEffects.attach(jugador, id, new PrismCast(0x40A0FF, 2));
    PrismEffects.spawn(level, id, posicion, yaw, pitch, PrismCast.scaled(1.5f));

PrismCast está en com.furiusmax.prismengine.core.

## Enlazar a la mano (bind)
Solo con anchor.type "hand". Se activa solo, sin comandos, para todos los jugadores que veas.

    "bind": { "hold": "item", "items": ["minecraft:diamond_sword", "#minecraft:swords"] }

- hold: always (def.) | empty | item (no bloques) | block | any (item o bloque)
- items: ids o #tags; vacío = toda la categoría
- auto: def. true. Con false solo filtra los efectos que lances tú.

anchor.side decide qué mano se comprueba.

## Multijugador y guardado
El mod va en el servidor y en los clientes. Lo que lanza el servidor lo ven todos los que estén a menos de
128 bloques y se guarda con el mundo: los efectos con loop hasta que los quites, los demás hasta que terminan.
Si la entidad muere o desaparece, sus efectos se quitan.

    /prism play <id> [escala] [color]            donde lo pide el archivo: delante de ti o en ti
    /prism spawn <id> [x y z] [escala] [color]
    /prism attach <objetivos> <id> [auto|hand|body] [escala] [color]
    /prism shoot <prism> [impacto] [velocidad] [gravedad] [seek]
    /prism remove nearby [radio]  |  remove entity <objetivos>  |  remove all
    /prism list
    /prism stress <cantidad> <id>
    /prism screen <shader>|off [jugadores]
    /prism shader <block|item|entity> <id> <shader>|off  |  shader clear
    /prism param <nombre> <valor>

Todos los ejecuta el servidor y necesitan trucos u operador. Las materias de `shader` se guardan con el
mundo y los ven todos; los `param` duran hasta que se cierre el servidor. `editor`, `shaders`, `quality`,
`bloom`, `stats` y `profile` afectan solo a tu pantalla y no piden permisos.

Para servidor dedicado, los .prism y .prismshader propios van en prisms/<namespace>/ del servidor: solo esos
(y los que traen los mods) salen en la lista.

### Desde tu mod (habilidades, en el servidor)
    // En el lado servidor, hilo principal
    UUID aura = PrismEffects.attach(entidad, ResourceLocation.parse("mimod:aura"));
    PrismEffects.stop(level.getServer(), aura);            // por identificador (guárdalo si lo necesitas)
    PrismEffects.stop(entidad, ResourceLocation.parse("mimod:aura"));   // por tipo
    PrismEffects.spawn(level, ResourceLocation.parse("mimod:explosion"), posicion);
    PrismEffects.attach(proyectil, ResourceLocation.parse("mimod:estela"));

PrismEffects está en com.furiusmax.prismengine.server.

## Solo local (código de cliente)
    PrismManager.playAt(id, posicion);
    PrismManager.attach(id, entidad);
    PrismInstance fuego = PrismManager.attachToHand(id, jugador);
    fuego.stop();

## Límites de la 0.25
- /prism bloom on|off activa o desactiva todo el bloom (no se guarda). La fuerza se ajusta con glow en cada capa.
- Cada glowRadius distinto en pantalla añade una pasada de desenfoque.
- La estela nace en el punto de la mano, no en la punta del arma.
- Sprites y mallas usan instancing; estelas y rayos se generan en la CPU. Tope: 20 000 sprites.
- La mano sigue al modelo del jugador; en otras entidades es aproximada.
- firstPersonOffset solo se usa si la mano no llega a dibujarse.
- Los efectos de la carpeta del jugador solo los ve él; para que los vean todos, ponlos en la carpeta del servidor.
- Los materiales puestos desde el editor de shaders (no con comandos) siguen siendo locales.
- Con shaderpacks (Iris) los materiales en mobs, bloques e ítems son experimentales.
- Los modelos no proyectan sombra ni se ordenan entre sí salvo los solid. Los .obj no leen .mtl.
- Solo chocan las partículas con collide: el resto atraviesa paredes (la pared tapa lo que queda detrás).
- Los shaders propios que ignoran el color de la capa no cambian con el color por lanzamiento.
- El editor reproduce el sonido y las colisiones (contra su suelo), pero no la sacudida, el destello, la luz ni los eventos.
- Cliente y servidor deben usar la misma versión del mod.
- El shader de un mob cubre su modelo, no su sombra, su armadura ni lo que lleva en la mano.
