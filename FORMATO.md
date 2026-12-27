# Formato .prism (guía para escribirlo a mano o con una IA)

Un `.prism` es JSON. Los campos desconocidos dan error, con la lista de los válidos. Distancias en bloques, tiempos en segundos, ángulos en grados, colores `#RRGGBB` o `#RRGGBBAA`.

## Raíz

| campo | valor |
|---|---|
| `format` | `1` (obligatorio) |
| `duration` | duración de un ciclo, 0.05 a 600 |
| `loop` | `true` / `false` |
| `anchor` | `{ "type": "world" \| "entity" \| "hand", "side": "main" \| "off", "offset": [x,y,z], "motion": [x,y,z], "firstPersonOffset": [x,y,z], "firstPersonScale": 0.4, "lock": false }` |
| `bind` | solo con `hand`: `{ "hold": "always"\|"empty"\|"item"\|"block"\|"any", "items": ["#minecraft:swords"], "auto": true }` |
| `hit` | `{ "prism": "mod:efecto", "shader": "mod:material", "range": 7, "angle": 30, "speed": 14, "time": 3 }` |
| `layers` | lista de 1 a 16 capas |

## Comunes a todas las capas

`type`, `at` (`anchor`\|`feet`\|`body`), `start` y `stop` o `clips` `[[inicio,fin]]`, `position` `[x,y,z]`, `orient` (`none`\|`look`\|`flat`, con los dos últimos z apunta hacia delante), `ground`, `curves`.

`curves`: `{ "rate"|"speed"|"size"|"alpha"|"x"|"y"|"z": [[tiempo, valor, "linear"|"smooth"|"step"]] }`.

Capas que se dibujan (`sprites`, `trail`, `beam`, `mesh`, `scan`, `blade`, `ghost`) admiten además `material`, `shader`, `color` (1 a 8, repartidos en la vida), `glow` (0 a 4), `glowRadius` (`tight`\|`normal`\|`wide`).

## Tipos

**sprites** (partículas): `space` (`local` sigue al efecto, `world` deja estela), `rate`, `burst`, `bursts` `[[t,cantidad]]`, `life`, `spread`, `ring`, `radial`, `velocity`, `velocityRandom`, `acceleration`, `drag`, `orbit` (solo local), `size` `[inicial,final]`.
- Fuerzas: `turbulence` (0 a 64), `turbulenceScale` (tamaño de los remolinos), `attract` (hacia el emisor; negativo repele).
- `minSpeed`: solo emite mientras la entidad se mueve a esa velocidad.
- `from`: `point` o `body` (nacen sobre el modelo de la entidad; exige `space: world`).
- Colisión (exige `space: world`): `collide` (`none`\|`bounce`\|`stop`\|`die`), `bounce`, `onHit`, `onDeath`.
- `soft`: bloques en los que la partícula se difumina al tocar una superficie (no en modelos ni `solid`, ni en primera persona).
- Aspecto: `frames` `[columnas,filas]`, `fps`, `randomFrame`, `model`, `face` (`none`\|`velocity`\|`look`), `rotation`, `tumble`, `randomRotation`, `solid`.

**trail** (cinta que sigue al efecto): `life`, `width` `[cabeza,cola]`.

**beam** (rayo): `aim` (`offset`\|`look`), `to`, `length`, `width`, `segments`, `jitter`, `flicker`, `strands`.

**mesh**: `shape` (`ring`\|`sphere`\|`cylinder`), `radius` `[a,b]`, `height`, `width` (anillo), `spin`, `scroll`, `tile`.

**blade** (estela del arma en la mano): `life`, `base` y `tip` (píxeles de la textura del objeto, 0 a 16), `swing` (solo al atacar). En primera persona exige `anchor.type: hand`.

**ghost** (imágenes residuales del modelo, recortadas con sus texturas; `material` no se usa, y un `shader` propio pierde el recorte): `life`, `interval`, `minSpeed` (bloques/s, 1 por defecto), `rim` (0 a 1, transparenta las caras de frente). No se ve en primera persona sobre uno mismo.

**scan** (onda sobre los bloques): `life`, `radius`, `width`, `grid`.

**distort**: `mode` (`wave`\|`heat`\|`lens`), `radius`, `strength` (0 a 3), `thickness`, `life`.

**fog** (niebla volumétrica): `fill` (`sphere`\|`box`\|`cylinder`), `radius` `[inicial,final]`, `height` (caja y cilindro), `density` (0 a 8), `softness` (0 a 1), `noise` (jirones, 0 a 1), `noiseScale` (bloques), `drift` `[x,y,z]`, `emission` (0 tan oscura como el entorno, 1 brilla), `color` (con alfa), `fade` (segundos en aparecer y disiparse). Las capas `light` la iluminan.

**light**: `color`, `radius`, `intensity`, `flicker`, `follow` (índice de una capa de partículas).

**sound**: `sound`, `volume`, `pitch`, `range`. **shake**: `strength`, `frequency`, `life`, `range`. **flash**: `color`, `life`, `range`.

## Ejemplo

```json
{"format":1,"duration":2,"loop":true,"anchor":{"type":"entity"},"layers":[
  {"type":"sprites","space":"world","from":"body","rate":40,"life":0.8,"turbulence":2,
   "size":[0.15,0],"color":["#FFFFFF","#40A0FF00"],"glow":1}
]}
```

## Consejos

- Un efecto bueno suele combinar: un núcleo brillante, partículas pequeñas con turbulencia, una luz y un golpe corto (distort o flash) al empezar.
- `color` termina casi siempre en transparente (`...00`) para que no corte de golpe.
- `glow` por encima de 2 quema los colores.

# Animaciones (.prismanim)

| campo | valor |
|---|---|
| `format` | `1` |
| `length` | segundos de un ciclo |
| `loop` | se repite hasta `anim stop` |
| `fadeIn`, `fadeOut` | segundos de mezcla con la pose normal (0.1 y 0.2) |
| `firstPerson` | `{ "rightArm": true, "leftArm": true }`: brazos visibles en primera persona |
| `parts` | `head`, `torso`, `rightArm`, `leftArm`, `rightLeg`, `leftLeg`, `body` (todo el jugador) |

Cada parte: `{ "aim": false, "keys": [ { "t": 0.3, "rotation": [x,y,z], "position": [x,y,z], "ease": "inout" } ] }`.
Rotación en grados, posición en píxeles del modelo (+y arriba), `ease`: `linear`, `in`, `out`, `inout`.
Brazo derecho: `x` negativo lo levanta hacia delante (-90 = horizontal), `y` negativo lo lleva hacia el centro
(en el izquierdo es positivo). Con `aim: true` sigue la mirada. Se escriben para diestros; para zurdos se reflejan.
No hay curvatura de codo ni rodilla.

# Habilidades (.prismability)

`{ "format": 1, "animation": "mod:nombre", "cooldown": 1.2, "actions": [ ... ] }`

Cada acción lleva `at` (segundos desde el lanzamiento) y `type`:

- `prism`: `prism`, `target` (`hand` por defecto, `self`, `front` = 3 bloques delante, `look` = donde miras), `scale`, `color`.
- `projectile`: `prism`, `impact`, `speed`, `gravity`, `seek`.
- `event`: `name`. Avisa a tu código con `PrismAbilityEvent.Action`.

Ejemplo completo: `igni.prismability` e `igni_cast.prismanim` en los recursos del mod.
