package de.whitevisuals;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.command.RenderCommandQueue;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Die Gestalt eines Wesens als feste Flächen: einmal mit dem Renderer des Spiels aufgenommen (Skin, Rüstung, Cosmetics, Gegenstand
 * in der Hand), nach Körperteilen sortiert und zerschneidbar. Kill-Effekte bewegen danach nur noch die Stücke.
 */
final class Body {
    private Body() {}

    private static final Identifier WHITE = Identifier.of("whitevisuals", "textures/effect/white.png"), ICE = Identifier.of("whitevisuals", "textures/effect/ice.png");

    /** v: je Ecke x, y, z, u, v (Blöcke ab den Füßen, Weltachsen); core: Haut des Körperteils, bekommt beim Schneiden eine Schnittfläche; layer null = Schnittfläche */
    record Face(float[] v, float nx, float ny, float nz, int color, int light, RenderLayer layer, boolean core) {}

    /** Mitte und halbe Maße aus den core-Flächen */
    record Piece(List<Face> faces, Vector3f centre, Vector3f half) {
        static Piece of(List<Face> faces) {
            Vector3f min = new Vector3f(Float.MAX_VALUE), max = new Vector3f(-Float.MAX_VALUE);
            boolean any = faces.stream().anyMatch(Face::core);
            for (Face face : faces) if (face.core || !any) for (int i = 0; i < 20; i += 5) {
                Vector3f p = new Vector3f(face.v[i], face.v[i + 1], face.v[i + 2]);
                min.min(p);
                max.max(p);
            }
            return new Piece(faces, new Vector3f(min).add(max).mul(0.5f), new Vector3f(max).sub(min).mul(0.5f));
        }
    }

    /* ---------- Aufnehmen ---------- */

    /** Körperteile, wie sie gerade stehen; leer, wenn das Wesen kein gewöhnliches Modell hat */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static List<Piece> capture(LivingEntity entity, CameraRenderState camera) {
        var manager = MinecraftClient.getInstance().getEntityRenderDispatcher();
        EntityRenderState state = manager.getAndUpdateRenderState(entity, 1);
        if (!(state instanceof LivingEntityRenderState living)) return List.of();
        living.deathTime = 0;
        living.bodyYaw = 180; // unverdreht aufnehmen: die Schnitte liegen dann gerade zum Körper
        living.hurt = living.invisible = living.onFire = false;
        living.displayName = null;
        living.outlineColor = 0;
        living.shadowPieces.clear();
        Recorder recorder = new Recorder();
        try {
            ((EntityRenderer) manager.getRenderer(living)).render(living, new MatrixStack(), recorder, camera);
        } catch (RuntimeException error) { // fremde Mods können beliebig zeichnen: dann eben ohne Körper
            Visuals.error("body", error);
            return List.of();
        }
        return cluster(recorder.groups);
    }

    /** Quader mit derselben Mitte gehören zusammen (Arm, Ärmel, Rüstung); Cosmetics und Gegenstände hängen am nächsten Körperteil */
    static List<Piece> cluster(List<List<Face>> groups) {
        List<List<Face>> parts = new ArrayList<>();
        List<Vector3f> centres = new ArrayList<>();
        for (int pass = 0; pass < 2; pass++) for (List<Face> group : groups) {
            boolean core = group.get(0).core;
            if (core != (pass == 0)) continue;
            Vector3f centre = Piece.of(group).centre;
            int best = -1;
            float near = core ? 0.16f : 0.95f;
            for (int i = 0; i < centres.size(); i++) if (centres.get(i).distance(centre) < near) {
                near = centres.get(i).distance(centre);
                best = i;
            }
            if (best < 0) {
                parts.add(new ArrayList<>(group));
                centres.add(centre);
            } else for (Face face : group) parts.get(best).add(new Face(face.v, face.nx, face.ny, face.nz, face.color, face.light, face.layer, false));
        }
        return parts.stream().map(Piece::of).toList();
    }

    /** Nimmt statt der Befehle des Spiels gleich die fertigen Ecken auf */
    private static final class Recorder implements OrderedRenderCommandQueue, VertexConsumer {
        final List<List<Face>> groups = new ArrayList<>();
        private List<Face> faces;
        private RenderLayer layer;
        private final float[] v = new float[20];
        private int count, color, light;
        private float nx, ny, nz;

        private boolean begin(RenderLayer next) {
            // Glanz-Ebenen lägen nach dem Schneiden als zweite Haut darüber
            if (next == null || next.getDrawMode() != com.mojang.blaze3d.vertex.VertexFormat.DrawMode.QUADS || String.valueOf(next).contains("glint")) return false;
            layer = next;
            faces = new ArrayList<>();
            count = 0;
            return true;
        }

        /** cuboids: je sechs Flächen sind ein Quader des Modells, sonst ist alles ein Stück */
        private void end(boolean cuboids) {
            face();
            int step = cuboids ? 6 : Math.max(1, faces.size());
            for (int i = 0; i < faces.size(); i += step) {
                List<Face> group = new ArrayList<>();
                for (Face f : faces.subList(i, Math.min(faces.size(), i + step))) group.add(new Face(f.v, f.nx, f.ny, f.nz, f.color, f.light, f.layer, cuboids));
                groups.add(group);
            }
        }

        private void face() {
            if (count == 4) faces.add(new Face(v.clone(), nx, ny, nz, color, light, layer, false));
            if (count == 4) count = 0;
        }

        @Override public VertexConsumer vertex(float x, float y, float z) {
            face();
            v[count * 5] = x;
            v[count * 5 + 1] = y;
            v[count * 5 + 2] = z;
            count++;
            return this;
        }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return color(a << 24 | r << 16 | g << 8 | b); }
        @Override public VertexConsumer color(int argb) { color = argb; return this; }
        @Override public VertexConsumer texture(float u, float w) { v[count * 5 - 2] = u; v[count * 5 - 1] = w; return this; }
        @Override public VertexConsumer overlay(int u, int w) { return this; }
        @Override public VertexConsumer light(int u, int w) { light = u & 0xFFFF | w << 16; return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { nx = x; ny = y; nz = z; return this; }
        @Override public VertexConsumer lineWidth(float width) { return this; }

        @Override public RenderCommandQueue getBatchingQueue(int order) { return this; }
        @Override public <S> void submitModel(Model<? super S> model, S state, MatrixStack matrices, RenderLayer layer, int light, int overlay, int color,
                net.minecraft.client.texture.Sprite sprite, int outline, ModelCommandRenderer.CrumblingOverlayCommand crumbling) {
            if (!begin(layer)) return;
            model.setAngles(state);
            model.render(matrices, sprite == null ? this : sprite.getTextureSpecificVertexConsumer(this), light, overlay, color);
            end(true);
        }
        @Override public void submitModelPart(ModelPart part, MatrixStack matrices, RenderLayer layer, int light, int overlay, net.minecraft.client.texture.Sprite sprite,
                boolean sheeted, boolean glint, int color, ModelCommandRenderer.CrumblingOverlayCommand crumbling, int outline) {
            if (!begin(layer)) return;
            part.render(matrices, sprite == null ? this : sprite.getTextureSpecificVertexConsumer(this), light, overlay, color);
            end(false);
        }
        @Override public void submitItem(MatrixStack matrices, net.minecraft.item.ItemDisplayContext context, int light, int overlay, int outline, int[] tints, List<BakedQuad> quads,
                RenderLayer layer, ItemRenderState.Glint glint) {
            if (!begin(layer)) return;
            for (BakedQuad quad : quads) {
                int tint = quad.hasTint() && quad.tintIndex() < tints.length ? tints[quad.tintIndex()] : -1;
                quad(matrices.peek(), quad, (tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, 1, light, overlay);
            }
            end(false);
        }
        @Override public void submitCustom(MatrixStack matrices, RenderLayer layer, Custom custom) {
            if (!begin(layer)) return;
            custom.render(matrices.peek(), this);
            end(false);
        }
        @Override public void submitCustom(LayeredCustom custom) {}
        @Override public void submitShadowPieces(MatrixStack matrices, float radius, List<EntityRenderState.ShadowPiece> pieces) {}
        @Override public void submitLabel(MatrixStack matrices, Vec3d pos, int y, net.minecraft.text.Text label, boolean seen, int light, double distance, CameraRenderState camera) {}
        @Override public void submitText(MatrixStack matrices, float x, float y, net.minecraft.text.OrderedText text, boolean shadow,
                net.minecraft.client.font.TextRenderer.TextLayerType type, int light, int color, int background, int outline) {}
        @Override public void submitFire(MatrixStack matrices, EntityRenderState state, Quaternionf rotation) {}
        @Override public void submitLeash(MatrixStack matrices, EntityRenderState.LeashData leash) {}
        @Override public void submitBlock(MatrixStack matrices, net.minecraft.block.BlockState state, int light, int overlay, int outline) {}
        @Override public void submitMovingBlock(MatrixStack matrices, net.minecraft.client.render.block.MovingBlockRenderState state) {}
        @Override public void submitBlockStateModel(MatrixStack matrices, RenderLayer layer, net.minecraft.client.render.model.BlockStateModel model, float r, float g, float b, int light, int overlay, int outline) {}
    }

    /* ---------- Schneiden ---------- */

    /** An der Ebene quer zur Achse (0 x, 1 y, 2 z) in höchstens zwei Stücke; der Schnitt durch den Körper wird mit einer Fläche geschlossen */
    static List<Piece> cut(Piece piece, int axis, float at) {
        List<Piece> out = new ArrayList<>();
        for (int side = -1; side <= 1; side += 2) {
            List<Face> faces = new ArrayList<>();
            List<float[]> rim = new ArrayList<>();
            for (Face face : piece.faces) clip(face, axis, at, side, faces, rim);
            cap(rim, axis, side, faces);
            if (!faces.isEmpty()) out.add(Piece.of(faces));
        }
        return out;
    }

    /** In Brocken von höchstens size Kantenlänge */
    static List<Piece> chunks(Piece piece, float size) {
        List<Piece> out = List.of(piece);
        for (int axis = 0; axis < 3; axis++) {
            int parts = Math.min(4, Math.max(1, Math.round(piece.half.get(axis) * 2 / size)));
            for (int k = 1; k < parts; k++) {
                float at = piece.centre.get(axis) + piece.half.get(axis) * (2f * k / parts - 1);
                List<Piece> next = new ArrayList<>();
                for (Piece p : out) if (Math.abs(p.centre.get(axis) - at) < p.half.get(axis) - 1e-3f) next.addAll(cut(p, axis, at)); else next.add(p);
                out = next;
            }
        }
        return out;
    }

    private static void clip(Face face, int axis, float at, int side, List<Face> faces, List<float[]> rim) {
        float[][] poly = new float[8][];
        int n = 0;
        for (int i = 0; i < 4; i++) {
            int a = i * 5, b = (i + 1) % 4 * 5;
            float da = (face.v[a + axis] - at) * side, db = (face.v[b + axis] - at) * side;
            if (da >= 0) poly[n++] = java.util.Arrays.copyOfRange(face.v, a, a + 5);
            if (da < 0 != db < 0) {
                float t = da / (da - db);
                float[] p = new float[5];
                for (int k = 0; k < 5; k++) p[k] = face.v[a + k] + (face.v[b + k] - face.v[a + k]) * t;
                poly[n++] = p;
                if (face.core) rim.add(p);
            }
        }
        fan(poly, n, face.nx, face.ny, face.nz, face.color, face.light, face.layer, face.core, faces);
    }

    private static void cap(List<float[]> rim, int axis, int side, List<Face> faces) {
        if (rim.size() < 3) return;
        int p = (axis + 1) % 3, q = (axis + 2) % 3;
        float mp = 0, mq = 0;
        for (float[] c : rim) {
            mp += c[p] / rim.size();
            mq += c[q] / rim.size();
        }
        float cp = mp, cq = mq;
        rim.sort(java.util.Comparator.comparingDouble(c -> Math.atan2(c[q] - cq, c[p] - cp)));
        List<float[]> ring = new ArrayList<>();
        for (float[] c : rim) {
            float[] last = ring.isEmpty() ? null : ring.get(ring.size() - 1);
            if (last == null || Math.abs(c[p] - last[p]) + Math.abs(c[q] - last[q]) > 1e-4f) ring.add(new float[] {c[0], c[1], c[2], 0.5f, 0.5f});
        }
        float[] n = new float[3];
        n[axis] = -side;
        fan(ring.toArray(new float[0][]), ring.size(), n[0], n[1], n[2], -1, 0xF000F0, null, true, faces);
    }

    private static void fan(float[][] poly, int n, float nx, float ny, float nz, int color, int light, RenderLayer layer, boolean core, List<Face> faces) {
        for (int i = 1; i + 1 < n; i += 2) {
            float[] v = new float[20];
            float[][] corners = {poly[0], poly[i], poly[i + 1], poly[Math.min(i + 2, n - 1)]};
            for (int k = 0; k < 4; k++) System.arraycopy(corners[k], 0, v, k * 5, 5);
            faces.add(new Face(v, nx, ny, nz, color, light, layer, core));
        }
    }

    /* ---------- Zeichnen ---------- */

    /** Farbe je Höhe (Blöcke ab den Füßen) */
    interface Tint {
        int at(float y);
    }

    static final Tint PLAIN = y -> 0xFFFFFF;

    /** Stück an seinem Platz: at = Mitte in der Welt */
    record Placed(Piece piece, Vec3d at, Quaternionf turn, float scale) {}

    /** inside: Farbe der Schnittflächen; Ebene für Ebene, damit das Spiel nicht für jedes Stück neu ansetzt */
    static void draw(List<Placed> pieces, VertexConsumerProvider consumers, MatrixStack.Entry entry, Vec3d eye, Tint tint, int inside) {
        java.util.Set<RenderLayer> layers = new java.util.LinkedHashSet<>();
        for (Placed placed : pieces) for (Face face : placed.piece.faces) layers.add(face.layer);
        for (RenderLayer layer : layers) {
            VertexConsumer out = consumers.getBuffer(layer == null ? RenderLayers.entityCutoutNoCull(WHITE) : layer);
            for (Placed placed : pieces) for (Face face : placed.piece.faces) {
                if (face.layer != layer) continue;
                Vector3f n = placed.turn.transform(new Vector3f(face.nx, face.ny, face.nz)), p = new Vector3f();
                for (int i = 0; i < 20; i += 5) {
                    placed.turn.transform(p.set(face.v[i], face.v[i + 1], face.v[i + 2]).sub(placed.piece.centre).mul(placed.scale));
                    put(out, entry, placed.at, eye, p, n, layer == null ? 0xFF000000 | inside : times(face.color, tint.at(face.v[i + 1])), face.v[i + 3], face.v[i + 4], layer == null ? 0xF000F0 : face.light);
                }
            }
        }
    }

    /** Eishülle um die Haut: durchscheinend, dick genug, um auch über Rüstung zu liegen; cover = Farbe mit Deckkraft je Höhe */
    static void ice(List<Placed> pieces, VertexConsumerProvider consumers, MatrixStack.Entry entry, Vec3d eye, Tint cover, float thick, boolean cracked) {
        VertexConsumer out = consumers.getBuffer(RenderLayers.eyes(ICE));
        for (Placed placed : pieces) for (Face face : placed.piece.faces) {
            if (!face.core) continue;
            Vector3f half = placed.piece.half, n = placed.turn.transform(new Vector3f(face.nx, face.ny, face.nz)), p = new Vector3f();
            int skip = Math.abs(face.nx) > 0.7f ? 0 : Math.abs(face.ny) > 0.7f ? 1 : 2, a = skip == 0 ? 2 : 0, b = skip == 1 ? 2 : 1;
            float wide = Math.max(1, 2 * Math.max(half.get(a), half.get(b)));
            for (int i = 0; i < 20; i += 5) {
                p.set(face.v[i], face.v[i + 1], face.v[i + 2]).sub(placed.piece.centre);
                float u = (p.get(a) + half.get(a)) / wide, v = (half.get(b) - p.get(b)) / wide;
                p.add(Math.signum(p.x) * thick, Math.signum(p.y) * thick, Math.signum(p.z) * thick).mul(placed.scale);
                put(out, entry, placed.at, eye, placed.turn.transform(p), n, shaded(cover.at(face.v[i + 1]), n), (cracked ? 0.5f : 0) + 0.01f + u * 0.48f, 0.01f + v * 0.98f, 0xF000F0);
            }
        }
    }

    private static void put(VertexConsumer out, MatrixStack.Entry entry, Vec3d at, Vec3d eye, Vector3f p, Vector3f n, int argb, float u, float v, int light) {
        out.vertex(entry, (float) (at.x - eye.x) + p.x, (float) (at.y - eye.y) + p.y, (float) (at.z - eye.z) + p.z).color(argb).texture(u, v)
            .overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV).light(light).normal(entry, n.x, n.y, n.z);
    }

    /** Leuchtebenen kennen kein Licht: Flächen von Hand abstufen, oben hell, unten dunkel (sonst fehlt die Form; das Licht des Spiels färbte Weiß beige) */
    private static int shaded(int argb, Vector3f n) {
        int k = Math.round(255 * Math.min(1, 0.76f + 0.24f * n.y + 0.1f * Math.abs(n.x)));
        return times(argb, k << 16 | k << 8 | k);
    }

    /** Farbe mal Tönung, Deckkraft bleibt */
    private static int times(int argb, int rgb) {
        return argb & 0xFF000000 | (argb >> 16 & 255) * (rgb >> 16 & 255) / 255 << 16 | (argb >> 8 & 255) * (rgb >> 8 & 255) / 255 << 8 | (argb & 255) * (rgb & 255) / 255;
    }
}
