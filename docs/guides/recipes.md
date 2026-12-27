# Recipes

Copy one into `prisms/myeffects/name.prism` and play it with `/prism play myeffects:name`.

## Campfire

```json
{"format":1,"duration":2,"loop":true,"anchor":{"type":"world"},"layers":[
  {"type":"sprites","rate":90,"life":1.1,"spread":0.25,"velocity":[0,1.4,0],"velocityRandom":0.35,
   "turbulence":2,"size":[0.35,0],"color":["#FFF2B0","#FF7A10","#80100000"],"glow":1.2},
  {"type":"light","color":["#FFA040"],"radius":[6,6],"flicker":8}
]}
```

## Explosion

```json
{"format":1,"duration":1.5,"anchor":{"type":"world"},"layers":[
  {"type":"sprites","burst":260,"life":1,"velocityRandom":8,"drag":3,
   "size":[0.3,0],"color":["#FFF6C0","#FF7020","#40000000"],"glow":1.8},
  {"type":"distort","mode":"wave","life":0.6,"radius":[0.5,7],"strength":0.8},
  {"type":"flash","life":0.25,"range":20},
  {"type":"shake","strength":3,"life":0.5,"range":20},
  {"type":"sound","sound":"minecraft:entity.generic.explode","range":32}
]}
```

## Magic circle

```json
{"format":1,"duration":4,"loop":true,"anchor":{"type":"world"},"layers":[
  {"type":"sprites","rate":220,"life":1.2,"ring":1.5,"orbit":140,"velocity":[0,0.5,0],
   "size":[0.14,0],"color":["#FFFFFF","#B060FF","#3010A000"],"glow":1.4},
  {"type":"mesh","shape":"ring","radius":[1.5,1.5],"width":[0.15,0.15],"spin":90,"color":["#B48CFF"],"glow":1}
]}
```

## Sword trail

Hold a sword and swing.

```json
{"format":1,"duration":5,"loop":true,"anchor":{"type":"hand"},"layers":[
  {"type":"trail","life":0.45,"width":[0.45,0],"color":["#FFFFFFEE","#FF4FD8AA","#5A2BFF00"],"glow":1.8}
]}
```

## Healing aura

Put it on yourself with `/prism attach @s myeffects:name`.

```json
{"format":1,"duration":2,"loop":true,"anchor":{"type":"entity"},"layers":[
  {"type":"sprites","space":"world","from":"body","rate":50,"life":1,"velocity":[0,0.8,0],
   "turbulence":1,"size":[0.12,0],"color":["#FFFFFF","#60FF90","#10804000"],"glow":1}
]}
```

## Remember a hit

Freeze a zombie made of ice and let it burst.

```json
{"format":1,"duration":4.2,"anchor":{"type":"world","lock":true},"layers":[
  {"type":"shatter","at":"feet","entity":"minecraft:zombie","style":"ice","hold":1.2,"life":4},
  {"type":"sound","sound":"minecraft:block.glass.break","start":1.2,"range":32}
]}
```
