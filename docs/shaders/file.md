# Shader files (.prismshader)

A graph of blocks. The editor (`/prism shaders`) writes these files for you; this page is for writing them by hand. Every block is listed in [All blocks](nodes.md).

```json
{
  "format": 1,
  "kind": "material",
  "nodes": {
    "fire": { "type": "flames", "speed": 1.8, "middle": "#FF6A00" },
    "out":  { "type": "material_output", "color": "@fire" }
  }
}
```

## Root

| Field | Allowed | What it does |
|---|---|---|
| `format` | `1` | Format version. |
| `kind` | `material`, `screen` | Material paints layers, blocks, items and mobs. Screen changes the whole view. |
| `nodes` | up to 96 | The blocks, by id (letters, digits, `_`). Exactly one must be the result block. |
| `groups` | optional | Your own reusable blocks. |

## A block

| Field | What it does |
|---|---|
| `type` | Block name from [All blocks](nodes.md), or a group. |
| `at` | `[x, y]` position in the editor. |
| any input | A value, or `"@id"` to wire the output of another block. |

Numbers are plain numbers, colors are `#RRGGBB` or `#RRGGBBAA`, images are `"modid:name"`, choices are one of the listed words. Choices, images, code and names cannot be wired.

## Limits

| Limit | Value |
|---|---|
| Blocks in a graph | 96 (256 once groups are opened) |
| Different images | 4 |
| Characters in a code block | 4000 |

Wires cannot form a loop, and the result block cannot feed another.

## Groups

A group has lowercase letters, digits and `_` in its name, its own `nodes`, an `output` (the id that leaves the group) and optional `inputs` that expose values: `{ "name", "node", "input", "label", "advanced" }`. A group cannot contain the result block or another group.

## Values from code

A parameter block reads a value by name. Set it with `/prism param <name> <value>` or `ShaderParams.set("name", 0.5f)`.
