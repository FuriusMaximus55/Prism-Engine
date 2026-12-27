# Make a spell

Goal: right click a **blaze rod** and lightning jumps between your enemies. No programming.

## The fast way

<div class="steps" markdown>

### Open the triggers
Type `/prism triggers` (the editor must be [turned on](editor.md)).

### Pick the example
Open `example_chain`. It comes disabled.

### Enable and save
Press **Disabled** so it becomes enabled, then **Save**.

### Try it
`/give @s blaze_rod`, spawn a few mobs and right click.

</div>

## What happens inside

<div class="flow">
<div><b>Trigger</b><small>"when I use a blaze rod"</small></div>
<div><b>Ability</b><small>animation and timing</small></div>
<div><b>Prism</b><small>what you see</small></div>
</div>

The trigger is one small file:

```json
{"format":1,"on":"use","item":"minecraft:blaze_rod","ability":"prismengine:chain_lightning","cooldown":1.5}
```

## Change it

- Another item: change `item`.
- Longer wait between casts: change `cooldown`.
- Show an effect on hit instead:

```json
{"format":1,"on":"hit","item":"#minecraft:swords","prism":"prismengine:sword_impact","target":"enemy"}
```

!!! warning "Effects do not hurt"
    What you see is only visual. Damage is added by a mod, using the [Java API](../reference/java-api.md).
