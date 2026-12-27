package com.furiusmax.prismengine.client.editor;

import com.furiusmax.prismengine.core.anim.AnimationEdits;
import com.furiusmax.prismengine.core.anim.JsonDocument;
import com.furiusmax.prismengine.core.anim.PrismAnimation;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import static com.furiusmax.prismengine.client.editor.EditorUi.*;

/**
 * Editor of player animations: click a part of the model, drag its rings or arrows, and keyframes appear
 * on the timeline
 */
final class AnimationEditorScreen extends PreviewEditorScreen {
    private static final String[] TRACKS = {"head", "torso", "rightArm", "leftArm", "rightLeg", "leftLeg", "body",
            AnimationEdits.HAND};
    private static final String[] NAMES = {"Head", "Torso", "Right arm", "Left arm", "Right leg", "Left leg",
            "Whole body", "First person hand"};
    private static final int HAND = 7, LIST = 108, PANEL_WIDTH = 172, LABEL = 108;

    private final ToolPalette palette = new ToolPalette(this, ui, "tools.animation");
    private final Gizmo gizmo = new Gizmo();
    private JsonDocument document;
    private String name, saved;
    private PrismAnimation parsed;
    private int track = 3;
    /** Rings when turning, arrows when moving */
    private boolean moving;
    private boolean viewportDrag;
    private double draggedFar;
    /** Value of the held handle, kept unrounded while dragging */
    private double[] dragValue;
    private int dragAxis;

    /** @param open animation to start with, {@code null} for a new one */
    AnimationEditorScreen(Screen parent, String open) {
        super("Prism Animation Editor", parent);
        if (open == null) blank("mymod:new_animation");
        else open(open);
    }

    // The file

    private static JsonDocument read(String text) {
        return new JsonDocument(text, PrismAnimation::parse);
    }

    private void load(JsonDocument next, String nextName) {
        document = next;
        name = nextName;
        saved = next.text();
        forgetWarning();
        documentChanged();
        seek(0);
    }

    private void blank(String nextName) {
        load(read("{\"format\":1,\"length\":1.5,\"fadeIn\":0.12,\"fadeOut\":0.3,\"parts\":{}}"), nextName);
    }

    private void open(String id) {
        try {
            load(read(EditorFiles.read(ResourceLocation.parse(id), ".prismanim")), id);
        } catch (IOException | RuntimeException e) {
            // A name without a file yet starts empty
            if (document == null) blank(id);
            else status = "Could not open: " + e.getMessage();
        }
    }

    @Override
    JsonDocument document() {
        return document;
    }

    @Override
    boolean unsaved() {
        return !document.text().equals(saved);
    }

    @Override
    boolean save() {
        ResourceLocation id = fileName(name);
        if (id == null) return false;
        try {
            EditorFiles.write(id, ".prismanim", document.text());
        } catch (IOException e) {
            status = "Could not save: " + e.getMessage();
            return false;
        }
        saved = document.text();
        forgetWarning();
        status = "Saved to prisms/. In game: /prism anim " + name;
        return true;
    }

    @Override
    String testCommand() {
        return "prism anim " + name;
    }

    @Override
    void documentChanged() {
        parsed = PrismAnimation.parse(document.root().toString());
        time = Math.min(time, parsed.length());
    }

    // Time

    @Override
    double span() {
        return parsed.length();
    }

    @Override
    void seek(double seconds) {
        time = Math.max(0, Math.min(span(), seconds));
    }

    @Override
    void advance(double seconds) {
        time = seconds;
    }

    private double snapped() {
        return Math.min(parsed.length(), Math.round(time / SNAP) * SNAP);
    }

    private SceneRenderer.Pose pose() {
        PrismAnimation shown = playing ? parsed
                // Paused, a pose is shown in full so the first and last keys can be seen
                : new PrismAnimation(parsed.length(), parsed.loop(), 0, 0, parsed.offHand(), parsed.parts());
        return new SceneRenderer.Pose(shown, (float) time, 0, false);
    }

    // Keys

    private String track() {
        return TRACKS[track];
    }

    private void select(int index) {
        track = index;
        boolean firstPerson = index == HAND;
        if (viewport.firstPerson != firstPerson) viewport.firstPerson = firstPerson;
    }

    private double[] value(boolean position) {
        PrismAnimation.Track current = track == HAND
                ? parsed.offHand() : parsed.parts().get(PrismAnimation.Part.byKey(track()));
        float[] out = new float[3];
        var channel = position ? PrismAnimation.Channel.POSITION : PrismAnimation.Channel.ROTATION;
        if (current != null && current.sample(channel, (float) time, out)) return new double[] {out[0], out[1], out[2]};
        // Where the hand starts when it has no keys yet
        if (track == HAND) return position ? new double[] {-0.32, -0.22, -0.85} : new double[] {28, 15, 0};
        return new double[3];
    }

    private static String channel(boolean position) {
        return position ? "position" : "rotation";
    }

    /** Writes a value into the key at the current time, creating it */
    private void setValue(boolean position, double[] value, String group) {
        String part = track();
        boolean hand = track == HAND;
        double at = snapped();
        playing = false;
        time = at;
        double[] other = value(!position);
        edit(group, json -> {
            // A new hand key needs both values, there is nothing to take them from at first
            if (hand && AnimationEdits.indexAt(json, part, at) < 0) {
                AnimationEdits.set(json, part, at, channel(!position), other);
            }
            AnimationEdits.set(json, part, at, channel(position), value);
        });
    }

    private void addKey() {
        double[] rotation = value(false), position = value(true);
        String part = track();
        double at = snapped();
        time = at;
        edit(null, json -> {
            AnimationEdits.set(json, part, at, "rotation", rotation);
            AnimationEdits.set(json, part, at, "position", position);
        });
    }

    @Override
    void deleteSelected() {
        String part = track();
        int key = AnimationEdits.indexAt(document.root(), part, snapped());
        if (key >= 0) edit(null, json -> AnimationEdits.remove(json, part, key));
        else status = "There is no keyframe at this time";
    }

    // Drawing

    private int bottomHeight() {
        return TRANSPORT + RULER + LANE * TRACKS.length + 6;
    }

    @Override
    void draw(GuiGraphics g, float partialTick, double zoom) {
        g.fill(0, 0, viewWidth, viewHeight, BACK);
        int bottom = bottomHeight(), w = viewWidth - LIST - PANEL_WIDTH, h = viewHeight - TOP - bottom;
        SceneRenderer.Pose pose = pose();
        viewport.render(g, List.of(), pose, 1, LIST, TOP, w, h, pixelScale());
        if (!playing) overlay(pose, w, h);
        else gizmo.clear();

        String help = moving ? "Drag an arrow to move. Drag elsewhere to turn the camera"
                : "Drag a ring to rotate. Drag elsewhere to turn the camera";
        ui.text(ui.fit("Click a part of the model to select it", w - 10), LIST + 5, TOP + 5, DIM);
        ui.text(ui.fit(help, w - 10), LIST + 5, TOP + 16, DIM);
        String message = status.isEmpty() ? viewport.world.problem : status;
        ui.text(ui.fit(message, w - 10), LIST + 5, TOP + 27, TEXT);
        palette.draw(LIST, TOP, w, h, tools());
        scenePanel.draw(LIST, TOP, w, h);

        topBar();
        partList(viewHeight - bottom);
        inspector(viewWidth - PANEL_WIDTH, viewHeight - bottom);
        timeline(viewHeight - bottom);
    }

    private List<ToolPalette.Item> tools() {
        return List.of(
                new ToolPalette.Item(Icons.ROTATE, "Rotate the part (E)", !moving, () -> moving = false),
                new ToolPalette.Item(Icons.MOVE, "Move the part (W)", moving, () -> moving = true),
                ToolPalette.Item.gap(),
                new ToolPalette.Item(Icons.FRONT, "Front view", false, () -> view(0)),
                new ToolPalette.Item(Icons.SIDE, "Side view", false, () -> view((float) (Math.PI / 2))),
                new ToolPalette.Item(Icons.EYE_CAMERA, "First person, to pose the free hand", viewport.firstPerson,
                        () -> select(viewport.firstPerson ? 3 : HAND)),
                new ToolPalette.Item(Icons.RESET, "Reset camera (F)", false, this::resetCamera),
                ToolPalette.Item.gap(),
                new ToolPalette.Item(playing ? Icons.PAUSE : Icons.PLAY, "Play or pause (Space)", false, this::togglePlay),
                new ToolPalette.Item(Icons.SCENE, "Held item and arms", scenePanel.open, scenePanel::toggle));
    }

    private void view(float yaw) {
        if (viewport.firstPerson) select(3);
        viewport.view(yaw, 0);
    }

    /** Outline of the selected part and its handles */
    private void overlay(SceneRenderer.Pose pose, int w, int h) {
        PlayerPuppet puppet = viewport.world.puppet;
        Vec3 pivot;
        List<Gizmo.Handle> handles = new ArrayList<>();
        double[] rotation = value(false);
        if (track == HAND) {
            Quaternionf camera = new Quaternionf().rotationY((float) Math.PI);
            double[] position = value(true);
            Vector3f p = camera.transform(new Vector3f((float) position[0], (float) position[1], (float) position[2]));
            pivot = new Vec3(p.x, p.y + SceneRenderer.EYE_HEIGHT, p.z);
            if (moving) {
                for (int i = 0; i < 3; i++) handles.add(new Gizmo.Handle(i, false, camera.transform(unit(i))));
            } else {
                // Same order of turns as the hand is drawn with, the preview shows the left one
                Quaternionf turn = new Quaternionf().rotationY((float) Math.toRadians(-rotation[1]));
                Vector3f pitch = turn.transform(unit(0)), yaw = unit(1).negate();
                Vector3f roll = turn.rotateX((float) Math.toRadians(rotation[0] - 90), new Quaternionf()).transform(unit(1));
                handles.add(new Gizmo.Handle(0, true, camera.transform(pitch)));
                handles.add(new Gizmo.Handle(1, true, camera.transform(yaw)));
                handles.add(new Gizmo.Handle(2, true, camera.transform(roll)));
            }
        } else {
            if (viewport.firstPerson) return;
            puppet.pose(pose.animation(), pose.time(), 0, false);
            PrismAnimation.Part part = PrismAnimation.Part.byKey(track());
            boolean body = part == PrismAnimation.Part.BODY;
            // The whole body is placed in the world, the others inside the model
            Matrix4f parent = body ? new Matrix4f() : puppet.parentSpace();
            pivot = body ? puppet.bodyPivot() : point(puppet.partSpace(part), 0, 0, 0);
            if (!body) outline(puppet.partSpace(part), PlayerPuppet.box(part));
            if (moving) {
                for (int i = 0; i < 3; i++) {
                    Vector3f unit = parent.transformDirection(unit(i)).div(16);
                    // Up in the file is down in the space of the model
                    if (i == 1 && !body) unit.negate();
                    handles.add(new Gizmo.Handle(i, false, unit));
                }
            } else {
                float y = (float) Math.toRadians(rotation[1]), z = (float) Math.toRadians(rotation[2]);
                Quaternionf outer = new Quaternionf().rotationZ(z);
                handles.add(new Gizmo.Handle(0, true,
                        parent.transformDirection(new Quaternionf(outer).rotateY(y).transform(unit(0)))));
                handles.add(new Gizmo.Handle(1, true, parent.transformDirection(outer.transform(unit(1)))));
                handles.add(new Gizmo.Handle(2, true, parent.transformDirection(unit(2))));
            }
        }
        gizmo.draw(ui, viewport, pivot, handles, track == HAND ? 0.17 : 0.45);
    }

    private static Vector3f unit(int axis) {
        return new Vector3f(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0);
    }

    private static Vec3 point(Matrix4f matrix, float x, float y, float z) {
        Vector3f p = matrix.transformPosition(new Vector3f(x, y, z));
        return new Vec3(p.x, p.y, p.z);
    }

    /** @return the corners of a box on screen, {@code null} entries behind the camera */
    private float[][] corners(Matrix4f space, float[] box) {
        float[][] out = new float[8][];
        for (int i = 0; i < 8; i++) {
            Vec3 p = point(space, box[(i & 1) == 0 ? 0 : 3] / 16, box[(i & 2) == 0 ? 1 : 4] / 16,
                    box[(i & 4) == 0 ? 2 : 5] / 16);
            out[i] = viewport.project(p.x, p.y, p.z);
        }
        return out;
    }

    private void outline(Matrix4f space, float[] box) {
        float[][] c = corners(space, box);
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit < 8; bit <<= 1) {
                int j = i | bit;
                if (j != i && c[i] != null && c[j] != null) ui.line(c[i][0], c[i][1], c[j][0], c[j][1], 1, 0xFFFFD166);
            }
        }
    }

    /** Selects the part under the mouse, the one with the closest center if several overlap */
    private void pickPart(double x, double y) {
        if (viewport.firstPerson) return;
        PlayerPuppet puppet = viewport.world.puppet;
        SceneRenderer.Pose pose = pose();
        puppet.pose(pose.animation(), pose.time(), 0, false);
        int best = -1;
        double closest = Double.MAX_VALUE;
        for (int i = 0; i < 6; i++) {
            PrismAnimation.Part part = PrismAnimation.Part.byKey(TRACKS[i]);
            float[] box = PlayerPuppet.box(part);
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
            for (float[] c : corners(puppet.partSpace(part), box)) {
                if (c == null) continue;
                x0 = Math.min(x0, c[0]);
                y0 = Math.min(y0, c[1]);
                x1 = Math.max(x1, c[0]);
                y1 = Math.max(y1, c[1]);
            }
            if (x < x0 || x > x1 || y < y0 || y > y1) continue;
            // Distance to the middle of the box, relative to its size
            double distance = Math.hypot((x - (x0 + x1) / 2) / Math.max(1, x1 - x0),
                    (y - (y0 + y1) / 2) / Math.max(1, y1 - y0));
            if (distance < closest) {
                closest = distance;
                best = i;
            }
        }
        if (best >= 0) select(best);
    }

    private void topBar() {
        topBackground("ANIMATION");
        ui.button(70, 4, 30, "New", false, () -> {
            if (mayDiscard()) blank("mymod:new_animation");
        });
        List<String> animations = new ArrayList<>();
        EditorFiles.list(".prismanim").forEach(id -> animations.add(id.toString()));
        ui.dropdown(103, 4, 46, "open.animation", "Open", animations, Collections.nCopies(animations.size(), ""), id -> {
            if (mayDiscard()) open(id);
        });
        int x = fileButtons(152);
        ui.textBox(x, 4, Math.max(70, Math.min(150, viewWidth - x - 140)), "name.animation", name, value -> name = value);
        if (parent != null) ui.button(viewWidth - 132, 4, 34, "Back", false, this::onClose);
        scaleButtons();
    }

    private void partList(int bottomEdge) {
        ui.g.fill(0, TOP, LIST, bottomEdge, PANEL);
        ui.text("1. Pick a part", 6, TOP + 5, TEXT);
        for (int i = 0; i < TRACKS.length; i++) {
            int index = i;
            int y = TOP + 17 + i * ROW + (i == HAND ? 6 : 0);
            ui.button(4, y, LIST - 8, NAMES[i], track == i, () -> select(index));
            if (AnimationEdits.track(document.root(), TRACKS[i]) != null) ui.g.fill(6, y + 5, 9, y + 8, 0xFFF4A259);
        }
    }

    private int values(int x, int y, int w, String heading, boolean position, String[] labels, double step) {
        ui.text(heading, x, y, position == moving ? TEXT : DIM);
        y += 11;
        double[] current = value(position);
        for (int i = 0; i < 3; i++) {
            int axis = i;
            ui.g.fill(x, y + 2, x + 3, y + 11, Gizmo.COLORS[i]);
            ui.text(labels[i], x + 7, y + 3, DIM);
            ui.numberBox(x + 70, y, w - 70, channel(position) + i + track(), current[i], step, v -> {
                double[] next = value(position);
                next[axis] = v;
                setValue(position, next, channel(position) + axis);
            });
            y += ROW;
        }
        return y + 4;
    }

    private void inspector(int x, int bottomEdge) {
        ui.g.fill(x, TOP, viewWidth, bottomEdge, PANEL);
        int left = x + 6, w = PANEL_WIDTH - 12, y = TOP + 5;
        ui.text("2. Pose it: " + NAMES[track], left, y, ACCENT);
        y += 13;
        boolean hand = track == HAND;
        y = values(left, y, w, "Rotation (degrees)", false,
                hand ? new String[] {"Pitch", "Yaw", "Roll"} : new String[] {"Tilt X", "Turn Y", "Roll Z"}, 1);
        y = values(left, y, w, hand ? "Position (blocks)" : "Position (pixels)", true,
                hand ? new String[] {"Right", "Up", "Depth"} : new String[] {"Side X", "Up Y", "Depth Z"},
                hand ? 0.005 : 0.05);

        int key = AnimationEdits.indexAt(document.root(), track(), snapped());
        String second = EditorUi.format(Math.round(time * 100) / 100.0) + "s";
        ui.text(key >= 0 ? "Keyframe at " + second : "No keyframe at " + second, left, y, key >= 0 ? 0xFFF4A259 : DIM);
        y += 11;
        ui.button(left, y, w / 2 - 1, "Add", false, this::addKey);
        ui.button(left + w / 2 + 1, y, w / 2 - 1, "Delete", false, this::deleteSelected);
        y += ROW;
        String part = track();
        if (key >= 0) {
            JsonObject current = AnimationEdits.keys(document.root(), part).get(key).getAsJsonObject();
            pickRow(left, y, w, "Curve", "ease", current.has("ease") ? current.get("ease").getAsString() : "inout",
                    List.of("linear", "in", "out", "inout"), value -> edit(null,
                            json -> AnimationEdits.keys(json, part).get(key).getAsJsonObject().addProperty("ease", value)));
            y += ROW;
        }
        JsonObject info = AnimationEdits.track(document.root(), part);
        if (info != null && !hand) {
            boolean aim = info.has("aim") && info.get("aim").getAsBoolean();
            ui.button(left, y, w, aim ? "Follows the aim: yes" : "Follows the aim: no", aim,
                    () -> edit(null, json -> AnimationEdits.track(json, part).addProperty("aim", !aim)));
            y += ROW;
        }

        y += 3;
        ui.g.fill(left, y, left + w, y + 1, LINE);
        y += 5;
        ui.text("Whole animation", left, y, TEXT);
        y += 12;
        setting(left, y, w, "Seconds", "length", parsed.length(), 0.05,
                v -> edit("length", json -> AnimationEdits.length(json, Math.max(0.1, Math.min(600, v)))));
        y += ROW;
        setting(left, y, w, "Fade in", "fadeIn", parsed.fadeIn(), 0.01, v -> edit("fadeIn",
                json -> json.add("fadeIn", AnimationEdits.number(Math.max(0, Math.min(10, v))))));
        y += ROW;
        setting(left, y, w, "Fade out", "fadeOut", parsed.fadeOut(), 0.01, v -> edit("fadeOut",
                json -> json.add("fadeOut", AnimationEdits.number(Math.max(0, Math.min(10, v))))));
        y += ROW;
        ui.button(left, y, w, parsed.loop() ? "Loops: yes" : "Loops: no", parsed.loop(),
                () -> edit(null, json -> json.addProperty("loop", !parsed.loop())));
    }

    private void setting(int x, int y, int w, String label, String key, double value, double step,
                         java.util.function.DoubleConsumer apply) {
        ui.text(label, x, y + 3, DIM);
        ui.numberBox(x + 70, y, w - 70, "setting." + key, value, step, apply);
    }

    private void timeline(int top) {
        ui.g.fill(0, top, viewWidth, viewHeight, PANEL);
        ui.g.fill(0, top, viewWidth, top + 1, LINE);
        ui.button(4, top + 3, 40, playing ? "Pause" : "Play", playing, this::togglePlay);
        ui.button(47, top + 3, 40, "Start", false, () -> {
            playing = false;
            seek(0);
        });
        ui.text("3. Move in time, pose again. Keyframes: drag to retime, double click to add, right click for more",
                94, top + 6, DIM);

        int x0 = LABEL, width = viewWidth - 14 - x0, rulerY = top + TRANSPORT;
        ruler(x0, rulerY, width);
        int y = rulerY + RULER;
        for (int row = 0; row < TRACKS.length; row++, y += LANE) {
            int index = row;
            ui.text(ui.fit(NAMES[row], LABEL - 8), 6, y + 2, track == row ? TEXT : DIM);
            ui.g.fill(x0, y, x0 + width, y + LANE - 1, track == row ? 0xFF3A3560 : (row & 1) == 0 ? BOX : 0xFF24242E);
            ui.zone(0, y, x0, LANE, () -> select(index));
            ui.zone(x0, y, width + 1, LANE, () -> {
                select(index);
                scrub(x0, width);
            }, null, null, () -> {
                select(index);
                scrub(x0, width);
                addKey();
            });
            keys(row, x0, width, y);
        }
        cursor(x0, width, rulerY, y);
    }

    private void keys(int row, int x0, int width, int y) {
        String part = TRACKS[row];
        JsonArray keys = AnimationEdits.keys(document.root(), part);
        for (int i = 0; i < keys.size(); i++) {
            double second = keys.get(i).getAsJsonObject().get("t").getAsDouble();
            int x = at(second, x0, width);
            boolean current = track == row && Math.abs(second - time) < 0.026;
            int color = current ? TEXT : 0xFFF4A259;
            for (int k = 0; k < 5; k++) ui.g.fill(x - k, y + 1 + k, x + k + 1, y + LANE - 2 - k, color);
            int[] index = {i};
            double[] moved = {0};
            ui.zone(x - 5, y, 11, LANE, () -> {
                select(row);
                playing = false;
                seek(second);
            }, (dx, dy) -> {
                select(row);
                playing = false;
                moved[0] += dx / width * span();
                double next = Math.max(0, Math.min(parsed.length(), Math.round((second + moved[0]) / SNAP) * SNAP));
                time = next;
                edit("drag.key", json -> index[0] = AnimationEdits.move(json, part, index[0], next));
            }, () -> {
                select(row);
                playing = false;
                seek(second);
                ui.popup(List.of("Delete", "linear", "in", "out", "inout"), choice -> {
                    if (choice.equals("Delete")) deleteSelected();
                    else edit(null, json -> AnimationEdits.keys(json, part).get(index[0]).getAsJsonObject()
                            .addProperty("ease", choice));
                });
            }, null);
        }
    }

    // Input

    @Override
    boolean backgroundPressed(double x, double y) {
        viewportDrag = x >= LIST && x < viewWidth - PANEL_WIDTH && y >= TOP && y < viewHeight - bottomHeight();
        draggedFar = 0;
        dragValue = null;
        if (viewportDrag && pressedButton == 0) {
            Gizmo.Handle handle = gizmo.press(x, y);
            if (handle != null) {
                playing = false;
                dragAxis = handle.axis();
                dragValue = value(moving);
            }
        }
        return viewportDrag;
    }

    @Override
    void backgroundDragged(double dx, double dy) {
        if (!viewportDrag) return;
        draggedFar += Math.abs(dx) + Math.abs(dy);
        if (dragValue != null) {
            dragValue[dragAxis] += gizmo.drag(dx, dy) * (hasShiftDown() ? 0.2 : 1);
            setValue(moving, dragValue.clone(), "gizmo");
            return;
        }
        if (viewport.firstPerson) return;
        double pixels = pixelScale();
        if (pressedButton == 0) viewport.orbit(dx * pixels / 2, dy * pixels / 2);
        else viewport.pan(dx * pixels / 2, dy * pixels / 2);
    }

    @Override
    void released() {
        if (viewportDrag && dragValue == null && draggedFar < 2 && pressedButton == 0) pickPart(mouseX(), mouseY());
        viewportDrag = false;
        dragValue = null;
        gizmo.release();
    }

    @Override
    void wheel(double x, double y, double amount) {
        if (scenePanel.wheel(x, y, amount)) return;
        if (y < viewHeight - bottomHeight() && !viewport.firstPerson) viewport.zoom(amount);
    }

    @Override
    boolean shortcut(int key) {
        if (key == GLFW.GLFW_KEY_E) moving = false;
        else if (key == GLFW.GLFW_KEY_W) moving = true;
        else if (key == GLFW.GLFW_KEY_K) addKey();
        else return super.shortcut(key);
        return true;
    }
}
