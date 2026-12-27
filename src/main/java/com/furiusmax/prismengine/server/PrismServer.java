package com.furiusmax.prismengine.server;

import com.furiusmax.prismengine.core.PrismDefinition;
import com.furiusmax.prismengine.PrismConfig;
import com.furiusmax.prismengine.core.PrismCast;
import com.furiusmax.prismengine.core.PrismDefinition.AnchorType;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.commands.SharedSuggestionProvider;
import java.util.concurrent.CompletableFuture;
import java.util.List;
import java.util.ArrayList;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.furiusmax.prismengine.core.shader.ShaderGraph;
import com.furiusmax.prismengine.network.PrismPayloads;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * Server events and the {@code /prism} command
 */
public final class PrismServer {
    private static final ResourceLocation IGNI = ResourceLocation.fromNamespaceAndPath("prismengine", "igni");
    private static final ResourceLocation CHARGED =
            ResourceLocation.fromNamespaceAndPath("prismengine", "orbe_cargado");

    private PrismServer() {}

    public static void register() {
        PrismTriggers.register();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            ServerFiles.tick(e.getServer());
            PrismEffects.tick(e.getServer());
            PrismProjectiles.tick();
            PrismAbilities.tick();
        });
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> commands(e));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.StartTracking e) -> {
            if (e.getEntity() instanceof ServerPlayer viewer && e.getTarget() instanceof ServerPlayer target) {
                PrismAnimations.startTracking(viewer, target);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) {
                PrismAbilities.cancel(player);
                PrismAnimations.forget(player);
            }
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            // Before any effect, so the player already has what they need to draw it
            if (e.getEntity() instanceof ServerPlayer player) {
                ServerFiles.join(player);
                ServerShaders.join(player);
            }
            forget(e);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> forget(e));
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> forget(e));
        // Dead or discarded entities take their effects with them, unloaded ones keep them
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getEntity().level().isClientSide()) return;
            PrismEffects.stopAll(e.getEntity());
            if (e.getEntity() instanceof ServerPlayer player) PrismAnimations.stop(player);
        });
        NeoForge.EVENT_BUS.addListener((EntityLeaveLevelEvent e) -> {
            var reason = e.getEntity().getRemovalReason();
            if (!e.getLevel().isClientSide() && reason != null && reason.shouldDestroy()) {
                PrismEffects.stopAll(e.getEntity());
            }
        });
        // Held effects are saved with the world, they have to be gone before that
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> PrismAbilities.dropCharges());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> {
            PrismEffects.serverStopped();
            PrismProjectiles.clear();
            ServerFiles.stopped();
            ServerShaders.stopped();
            PrismAbilities.clear();
            PrismTriggers.clear();
            PrismAnimations.clear();
        });
    }

    private static void forget(PlayerEvent e) {
        if (e.getEntity() instanceof ServerPlayer player) {
            PrismEffects.forget(player);
            PrismProjectiles.forget(player.getUUID());
        }
    }

    /** Handles the example key, any client can send it: the cooldown of the ability rate limits it */
    public static void castIgni(ServerPlayer player, PrismPayloads.CastIgni cast) {
        if (PrismConfig.EXAMPLE_ABILITY.get() && !player.isSpectator()) PrismAbilities.cast(player, IGNI);
    }

    /** Handles the key of the charged example, it can only hold and let go of that one */
    public static void chargeExample(ServerPlayer player, boolean start) {
        if (!PrismConfig.EXAMPLE_ABILITY.get() || player.isSpectator()) return;
        if (start) PrismAbilities.startCharge(player, CHARGED);
        else if (CHARGED.equals(PrismAbilities.charging(player))) PrismAbilities.release(player);
    }

    /** Every command is run by the server, so what it shows is shown to everyone */
    private static void commands(RegisterCommandsEvent e) {
        var spawnId = prism("id")
                .executes(c -> spawn(c.getSource(), ResourceLocationArgument.getId(c, "id"),
                        c.getSource().getPosition(), PrismCast.NONE))
                .then(argument("pos", Vec3Argument.vec3())
                        .executes(c -> spawn(c.getSource(), ResourceLocationArgument.getId(c, "id"),
                                Vec3Argument.getVec3(c, "pos"), PrismCast.NONE))
                        .then(cast((c, cast) -> spawn(c.getSource(), ResourceLocationArgument.getId(c, "id"),
                                Vec3Argument.getVec3(c, "pos"), cast))));
        var attachId = prism("id")
                .executes(c -> attach(c.getSource(), EntityArgument.getEntities(c, "targets"),
                        ResourceLocationArgument.getId(c, "id"), null, PrismCast.NONE))
                .then(where("auto", null))
                .then(where("hand", true))
                .then(where("body", false));
        var playId = prism("id")
                .executes(c -> play(c.getSource(), ResourceLocationArgument.getId(c, "id"), PrismCast.NONE))
                .then(cast((c, cast) -> play(c.getSource(), ResourceLocationArgument.getId(c, "id"), cast)));
        e.getDispatcher().register(literal("prism")
                .then(operator("play").then(playId))
                .then(operator("cast").then(files("id", ".prismability")
                        .executes(c -> cast(c.getSource(), ResourceLocationArgument.getId(c, "id"),
                                List.of(c.getSource().getPlayerOrException())))
                        .then(argument("targets", EntityArgument.entities())
                                .executes(c -> cast(c.getSource(), ResourceLocationArgument.getId(c, "id"),
                                        EntityArgument.getEntities(c, "targets"))))))
                .then(operator("anim")
                        .then(literal("stop")
                                .executes(c -> stopAnimation(List.of(c.getSource().getPlayerOrException())))
                                .then(argument("targets", EntityArgument.players())
                                        .executes(c -> stopAnimation(EntityArgument.getPlayers(c, "targets")))))
                        .then(files("id", ".prismanim")
                                .executes(c -> animate(c.getSource(), ResourceLocationArgument.getId(c, "id"),
                                        List.of(c.getSource().getPlayerOrException())))
                                .then(argument("targets", EntityArgument.players())
                                        .executes(c -> animate(c.getSource(), ResourceLocationArgument.getId(c, "id"),
                                                EntityArgument.getPlayers(c, "targets"))))))
                .then(operator("spawn").then(spawnId))
                .then(operator("link").then(argument("target", EntityArgument.entity()).then(prism("id")
                        .executes(c -> link(c.getSource(), EntityArgument.getEntity(c, "target"),
                                ResourceLocationArgument.getId(c, "id"), 0))
                        .then(argument("jumps", IntegerArgumentType.integer(1, 16))
                                .executes(c -> link(c.getSource(), EntityArgument.getEntity(c, "target"),
                                        ResourceLocationArgument.getId(c, "id"),
                                        IntegerArgumentType.getInteger(c, "jumps")))))))
                .then(operator("attach").then(argument("targets", EntityArgument.entities()).then(attachId)))
                .then(operator("shoot").then(shoot()))
                .then(operator("remove")
                        .then(literal("nearby")
                                .executes(c -> removed(c.getSource(), PrismEffects.removeNearby(
                                        c.getSource().getLevel(), c.getSource().getPosition(), 8)))
                                .then(argument("radius", DoubleArgumentType.doubleArg(0))
                                        .executes(c -> removed(c.getSource(), PrismEffects.removeNearby(
                                                c.getSource().getLevel(), c.getSource().getPosition(),
                                                DoubleArgumentType.getDouble(c, "radius"))))))
                        .then(literal("entity").then(argument("targets", EntityArgument.entities()).executes(c -> {
                            int n = 0;
                            for (Entity target : EntityArgument.getEntities(c, "targets")) n += PrismEffects.stopAll(target);
                            return removed(c.getSource(), n);
                        })))
                        .then(literal("all").executes(c -> removed(c.getSource(),
                                PrismEffects.removeAll(c.getSource().getServer())))))
                .then(operator("list").executes(c -> list(c.getSource())))
                .then(operator("stress").then(argument("count", IntegerArgumentType.integer(1, 512))
                        .then(prism("id").executes(PrismServer::stress))))
                .then(operator("screen")
                        .then(literal("off").executes(c -> screen(c, null, List.of(c.getSource().getPlayerOrException())))
                                .then(argument("targets", EntityArgument.players())
                                        .executes(c -> screen(c, null, EntityArgument.getPlayers(c, "targets")))))
                        .then(graph("id", ShaderGraph.Kind.SCREEN)
                                .executes(c -> screen(c, ResourceLocationArgument.getId(c, "id"),
                                        List.of(c.getSource().getPlayerOrException())))
                                .then(argument("targets", EntityArgument.players())
                                        .executes(c -> screen(c, ResourceLocationArgument.getId(c, "id"),
                                                EntityArgument.getPlayers(c, "targets"))))))
                .then(shaderCommand())
                .then(operator("param").then(argument("name", StringArgumentType.word())
                        .then(argument("value", FloatArgumentType.floatArg()).executes(c -> {
                            ServerShaders.param(c.getSource().getServer(), StringArgumentType.getString(c, "name"),
                                    FloatArgumentType.getFloat(c, "value"));
                            return 1;
                        }))))
                // The rest belongs to the screen of whoever runs it, so it needs no permission
                .then(literal("editor").executes(c -> action(c, "editor", "")))
                .then(literal("triggers").executes(c -> action(c, "triggers", "")))
                .then(literal("shaders").executes(c -> action(c, "shaders", "")))
                .then(literal("quality").then(argument("level", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[] {"low", "medium", "high"}, b))
                        .executes(c -> action(c, "quality", StringArgumentType.getString(c, "level")))))
                .then(literal("bloom")
                        .then(literal("on").executes(c -> action(c, "bloom", "on")))
                        .then(literal("off").executes(c -> action(c, "bloom", "off"))))
                .then(literal("stats").executes(c -> action(c, "stats", "")))
                .then(literal("profile").executes(c -> action(c, "profile", ""))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> operator(String name) {
        return literal(name).requires(source -> source.hasPermission(2));
    }

    /** An effect argument listing every effect the server has */
    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> prism(String name) {
        return files(name, ".prism");
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> files(String name, String extension) {
        return argument(name, ResourceLocationArgument.id())
                .suggests((c, b) -> matching(ServerPrisms.ids(extension), b));
    }

    private static int cast(CommandSourceStack source, ResourceLocation id, Collection<? extends Entity> targets) {
        int n = 0;
        for (Entity target : targets) {
            if (target instanceof LivingEntity living && PrismAbilities.cast(living, id)) n++;
        }
        if (n == 0) source.sendFailure(Component.literal("Cannot cast " + id + ": unknown, invalid or on cooldown"));
        return n;
    }

    /** A beam from whoever runs it to a target, jumping on to others if asked */
    private static int link(CommandSourceStack source, Entity target, ResourceLocation id, int jumps)
            throws CommandSyntaxException {
        Entity from = source.getEntityOrException();
        if (ServerPrisms.get(id) == null || target == from) {
            source.sendFailure(Component.literal("Cannot link: unknown effect or the target is yourself"));
            return 0;
        }
        if (jumps > 0 && from instanceof LivingEntity caster && target instanceof LivingEntity first) {
            PrismEffects.chain(from, PrismTargets.chain(caster, first, jumps, 6), id, PrismCast.NONE);
        } else {
            PrismEffects.link(from, target, id, PrismCast.NONE);
        }
        return 1;
    }

    private static int animate(CommandSourceStack source, ResourceLocation id, Collection<ServerPlayer> targets) {
        int n = 0;
        for (ServerPlayer player : targets) {
            if (PrismAnimations.play(player, id)) n++;
        }
        if (n == 0) source.sendFailure(Component.literal("Cannot play " + id + ": the server has no valid file for it"));
        return n;
    }

    private static int stopAnimation(Collection<ServerPlayer> targets) {
        targets.forEach(PrismAnimations::stop);
        return targets.size();
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> graph(String name, ShaderGraph.Kind kind) {
        return argument(name, ResourceLocationArgument.id()).suggests((c, b) -> {
            List<ResourceLocation> ids = new ArrayList<>();
            for (ResourceLocation id : ServerPrisms.ids(".prismshader")) {
                if (isKind(id, kind)) ids.add(id);
            }
            return matching(ids, b);
        });
    }

    /** Unlike the vanilla helper, typing any part of a name finds it, without its namespace */
    private static CompletableFuture<Suggestions> matching(Iterable<ResourceLocation> ids, SuggestionsBuilder builder) {
        String typed = builder.getRemainingLowerCase();
        for (ResourceLocation id : ids) {
            if (id.toString().contains(typed)) builder.suggest(id.toString());
        }
        return builder.buildFuture();
    }

    private static boolean isKind(ResourceLocation id, ShaderGraph.Kind kind) {
        String source = ServerPrisms.shader(id);
        try {
            return source != null && ShaderGraph.parse(source).kind() == kind;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** {@code /prism shader <block|item|entity> <id> <shader>|off}, or {@code clear} to remove every binding */
    private static LiteralArgumentBuilder<CommandSourceStack> shaderCommand() {
        var root = operator("shader").then(literal("clear").executes(c -> {
            ServerShaders.clear(c.getSource().getServer());
            return 1;
        }));
        for (String kind : new String[] {"block", "item", "entity"}) {
            root.then(literal(kind).then(argument("target", ResourceLocationArgument.id())
                    .suggests((c, b) -> matching(switch (kind) {
                        case "block" -> BuiltInRegistries.BLOCK.keySet();
                        case "item" -> BuiltInRegistries.ITEM.keySet();
                        default -> BuiltInRegistries.ENTITY_TYPE.keySet();
                    }, b))
                    .then(literal("off").executes(c -> {
                        ServerShaders.bind(c.getSource().getServer(), kind,
                                ResourceLocationArgument.getId(c, "target"), null);
                        return 1;
                    }))
                    .then(graph("id", ShaderGraph.Kind.MATERIAL).executes(c -> {
                        ResourceLocation shader = ResourceLocationArgument.getId(c, "id");
                        if (!isKind(shader, ShaderGraph.Kind.MATERIAL)) {
                            c.getSource().sendFailure(Component.literal("Not a material shader: " + shader));
                            return 0;
                        }
                        ServerShaders.bind(c.getSource().getServer(), kind,
                                ResourceLocationArgument.getId(c, "target"), shader);
                        return 1;
                    }))));
        }
        return root;
    }

    /** Starts an effect where its file expects it: in front of the source, or on whoever runs the command */
    private static int play(CommandSourceStack source, ResourceLocation id, PrismCast cast) {
        var definition = ServerPrisms.get(id);
        if (definition == null) return fail(source, id);
        Entity self = source.getEntity();
        if (breaksTarget(definition)) {
            // Those layers have nothing to draw without the mob the caster is looking at
            Entity target = self instanceof LivingEntity living ? PrismTargets.aimedAt(living, 32) : null;
            if (target == null) {
                source.sendFailure(Component.literal("Look at a mob first: " + id + " works on a target"));
                return 0;
            }
            var rotation = source.getRotation();
            return PrismEffects.aim(target, id, rotation.y, rotation.x, cast) == null ? fail(source, id) : 1;
        }
        if (self != null && definition.anchor().type() != AnchorType.WORLD) {
            return attach(source, List.of(self), id, null, cast);
        }
        Vec3 look = Vec3.directionFromRotation(source.getRotation());
        Vec3 from = self != null ? self.getEyePosition() : source.getPosition();
        return spawn(source, id, from.add(look.scale(3)), cast);
    }

    private static boolean breaksTarget(PrismDefinition definition) {
        for (var layer : definition.layers()) {
            if (layer.type() == PrismDefinition.Type.SHATTER && "target".equals(layer.grand().source())) return true;
        }
        return false;
    }

    private static int screen(CommandContext<CommandSourceStack> c, ResourceLocation shader,
                              Collection<ServerPlayer> targets) {
        if (shader != null && !isKind(shader, ShaderGraph.Kind.SCREEN)) {
            c.getSource().sendFailure(Component.literal("Not a screen shader: " + shader));
            return 0;
        }
        for (ServerPlayer player : targets) send(player, "screen", shader == null ? "" : shader.toString());
        return targets.size();
    }

    private static int action(CommandContext<CommandSourceStack> c, String action, String argument)
            throws CommandSyntaxException {
        send(c.getSource().getPlayerOrException(), action, argument);
        return 1;
    }

    private static void send(ServerPlayer player, String action, String argument) {
        if (player.connection.hasChannel(PrismPayloads.Action.TYPE)) {
            PacketDistributor.sendToPlayer(player, new PrismPayloads.Action(action, argument, "", 0));
        }
    }

    private static int list(CommandSourceStack source) {
        var effects = PrismEffects.all(source.getServer());
        say(source, effects.size() + " saved effects");
        effects.stream().limit(20).forEach(effect -> say(source, effect.prism() + " "
                + (effect.entity() == null ? "at " + net.minecraft.core.BlockPos.containing(effect.pos()).toShortString()
                : "on entity " + effect.entity())));
        return effects.size();
    }

    /** Fills a grid in front of the source, to measure performance */
    private static int stress(CommandContext<CommandSourceStack> c) {
        CommandSourceStack source = c.getSource();
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        int count = IntegerArgumentType.getInteger(c, "count");
        int columns = (int) Math.ceil(Math.sqrt(count));
        Vec3 from = source.getPosition();
        int started = 0;
        for (int n = 0; n < count; n++) {
            Vec3 pos = from.add((n % columns - columns / 2.0) * 1.5, 1, 3 + n / columns * 1.5);
            if (PrismEffects.spawn(source.getLevel(), id, pos) != null) started++;
        }
        if (started == 0) return fail(source, id);
        say(source, "Started " + started + " effects, /prism remove all clears them");
        return started;
    }

    /** {@code <prism> [impact] [speed] [gravity] [seek]} */
    private static RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> shoot() {
        var seek = literal("seek").executes(c -> shoot(c, true, FloatArgumentType.getFloat(c, "gravity"), true));
        var gravity = argument("gravity", FloatArgumentType.floatArg(-50, 50))
                .executes(c -> shoot(c, true, FloatArgumentType.getFloat(c, "gravity"), false))
                .then(seek);
        var speed = argument("speed", FloatArgumentType.floatArg(1, 200))
                .executes(c -> shoot(c, true, 0, false))
                .then(gravity);
        var impact = prism("impact")
                .executes(c -> shoot(c, true, 0, false))
                .then(speed);
        return prism("id")
                .executes(c -> shoot(c, false, 0, false))
                .then(impact);
    }

    private static int shoot(CommandContext<CommandSourceStack> c, boolean impact, float gravity, boolean seek) {
        CommandSourceStack source = c.getSource();
        ResourceLocation id = ResourceLocationArgument.getId(c, "id");
        Vec3 look = Vec3.directionFromRotation(source.getRotation());
        var shot = PrismProjectile.of(id).gravity(gravity);
        if (source.getEntity() != null) shot.from(source.getEntity());
        else shot.at(source.getLevel(), source.getPosition()).direction(look);
        if (impact) shot.impact(ResourceLocationArgument.getId(c, "impact"));
        // Arguments left out of the command are not there to read
        if (c.getNodes().stream().anyMatch(node -> node.getNode().getName().equals("speed"))) {
            shot.speed(FloatArgumentType.getFloat(c, "speed"));
        }
        if (seek) {
            Entity target = inFront(source.getLevel(), source.getEntity(), source.getPosition(), look);
            if (target != null) shot.homing(target, 180);
        }
        return shot.launch() == null ? fail(source, id) : 1;
    }

    /** @return the living entity closest to the line of sight, within 32 blocks */
    static Entity inFront(ServerLevel level, Entity self, Vec3 from, Vec3 look) {
        Entity best = null;
        double closest = 0.7;
        var box = new net.minecraft.world.phys.AABB(from, from).inflate(32);
        for (Entity entity : level.getEntities(self, box, e -> e instanceof LivingEntity && e.isAlive())) {
            double facing = entity.position().subtract(from).normalize().dot(look);
            if (facing > closest) {
                closest = facing;
                best = entity;
            }
        }
        return best;
    }

    private interface Cast {
        int run(CommandContext<CommandSourceStack> context, PrismCast cast) throws CommandSyntaxException;
    }

    /** The optional {@code <scale> [color]} ending of a command */
    private static RequiredArgumentBuilder<CommandSourceStack, Float> cast(Cast action) {
        return argument("scale", FloatArgumentType.floatArg(0.1f, 8))
                .executes(c -> action.run(c, PrismCast.scaled(FloatArgumentType.getFloat(c, "scale"))))
                .then(argument("color", StringArgumentType.word()).executes(c -> {
                    float scale = FloatArgumentType.getFloat(c, "scale");
                    try {
                        return action.run(c, new PrismCast(
                                PrismCast.parseColor(StringArgumentType.getString(c, "color")), scale));
                    } catch (IllegalArgumentException ex) {
                        c.getSource().sendFailure(Component.literal(ex.getMessage()));
                        return 0;
                    }
                }));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> where(String name, Boolean hand) {
        return literal(name)
                .executes(c -> attach(c.getSource(), EntityArgument.getEntities(c, "targets"),
                        ResourceLocationArgument.getId(c, "id"), hand, PrismCast.NONE))
                .then(cast((c, cast) -> attach(c.getSource(), EntityArgument.getEntities(c, "targets"),
                        ResourceLocationArgument.getId(c, "id"), hand, cast)));
    }

    private static int spawn(CommandSourceStack source, ResourceLocation id, Vec3 pos, PrismCast cast) {
        var rotation = source.getRotation();
        if (PrismEffects.spawn(source.getLevel(), id, pos, rotation.y, rotation.x, cast) == null) return fail(source, id);
        return 1;
    }

    /** @param hand where to attach, {@code null} to follow what the file declares */
    private static int attach(CommandSourceStack source, Collection<? extends Entity> targets, ResourceLocation id,
                              Boolean hand, PrismCast cast) {
        int n = 0;
        for (Entity target : targets) {
            float yaw = target.getViewYRot(1), pitch = target.getViewXRot(1);
            UUID handle = hand == null ? PrismEffects.attach(target, id, yaw, pitch, cast)
                    : PrismEffects.attach(target, id, hand, yaw, pitch, cast);
            if (handle != null) n++;
        }
        return n == 0 ? fail(source, id) : n;
    }

    private static int fail(CommandSourceStack source, ResourceLocation id) {
        source.sendFailure(Component.literal("Cannot start " + id + ": the server has no valid file for it"));
        return 0;
    }

    private static int removed(CommandSourceStack source, int n) {
        say(source, "Removed " + n + " effects");
        return n;
    }

    private static void say(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
