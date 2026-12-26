package pl.tompearl.cheats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.EnderChestBlockEntity;
import net.minecraft.block.entity.HopperBlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.chunk.WorldChunk;

/** ESP, lista modulow i koordynaty. */
public final class Hud {
    private Hud() {}

    private record Mark(BlockPos pos, int color) {}

    private static List<Mark> storage = new ArrayList<>();
    private static List<Mark> ores = new ArrayList<>();
    private static int timer;

    private static DrawContext ctx;
    private static MinecraftClient mc;
    private static Vec3d cam;
    private static double fx, fy, fz;
    private static int w, h;

    /** Skanowanie swiata co sekunde. */
    static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            storage = new ArrayList<>();
            ores = new ArrayList<>();
            return;
        }
        if (--timer > 0) return;
        timer = 20;
        List<Mark> found = new ArrayList<>();
        boolean chests = ModuleRegistry.on("ChestESP"), other = ModuleRegistry.on("StorageESP");
        if (chests || other) {
            BlockPos p = client.player.getBlockPos();
            for (int cx = (p.getX() >> 4) - 8; cx <= (p.getX() >> 4) + 8; cx++) {
                for (int cz = (p.getZ() >> 4) - 8; cz <= (p.getZ() >> 4) + 8; cz++) {
                    WorldChunk chunk = client.world.getChunkManager().getWorldChunk(cx, cz);
                    if (chunk == null) continue;
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        if (chests && (be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity))
                            found.add(new Mark(be.getPos(), 0xFFFFB340));
                        else if (chests && be instanceof EnderChestBlockEntity)
                            found.add(new Mark(be.getPos(), 0xFF3BE0C0));
                        else if (other && be instanceof ShulkerBoxBlockEntity)
                            found.add(new Mark(be.getPos(), 0xFFD46BFF));
                        else if (other && be instanceof MobSpawnerBlockEntity)
                            found.add(new Mark(be.getPos(), 0xFFFF4D6D));
                        else if (other && (be instanceof HopperBlockEntity || be instanceof AbstractFurnaceBlockEntity))
                            found.add(new Mark(be.getPos(), 0xFF9AA4B2));
                    }
                }
            }
        }
        storage = nearest(client, found, 200);

        List<Mark> ore = new ArrayList<>();
        Module m = ModuleRegistry.find("CaveFinder");
        if (m != null && m.enabled) {
            int r = (int) m.get("Promien");
            BlockPos p = client.player.getBlockPos();
            for (BlockPos pos : BlockPos.iterate(p.add(-r, -r, -r), p.add(r, r, r))) {
                BlockState s = client.world.getBlockState(pos);
                int color = 0;
                if (m.is("Diamenty") && (s.isOf(Blocks.DIAMOND_ORE) || s.isOf(Blocks.DEEPSLATE_DIAMOND_ORE))) color = 0xFF4DEBFF;
                else if (m.is("Debris") && s.isOf(Blocks.ANCIENT_DEBRIS)) color = 0xFFB0643C;
                else if (m.is("Zloto") && (s.isOf(Blocks.GOLD_ORE) || s.isOf(Blocks.DEEPSLATE_GOLD_ORE))) color = 0xFFFFD93D;
                else if (m.is("Zelazo") && (s.isOf(Blocks.IRON_ORE) || s.isOf(Blocks.DEEPSLATE_IRON_ORE))) color = 0xFFE0B8A0;
                else if (m.is("Emeraldy") && (s.isOf(Blocks.EMERALD_ORE) || s.isOf(Blocks.DEEPSLATE_EMERALD_ORE))) color = 0xFF3DFF7A;
                if (color != 0) ore.add(new Mark(pos.toImmutable(), color));
            }
        }
        ores = nearest(client, ore, 150);
    }

    private static List<Mark> nearest(MinecraftClient client, List<Mark> list, int max) {
        Vec3d p = client.player.getEyePos();
        list.sort(Comparator.comparingDouble((Mark m) -> p.distanceTo(Vec3d.ofCenter(m.pos()))));
        return list.size() > max ? new ArrayList<>(list.subList(0, max)) : list;
    }

    static void render(DrawContext context, RenderTickCounter counter) {
        mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || mc.currentScreen != null) return;
        ctx = context;
        w = context.getScaledWindowWidth();
        h = context.getScaledWindowHeight();
        Camera camera = mc.gameRenderer.getCamera();
        cam = camera.getCameraPos();
        double yaw = Math.toRadians(camera.getYaw()), pitch = Math.toRadians(camera.getPitch());
        fx = -Math.sin(yaw) * Math.cos(pitch);
        fy = -Math.sin(pitch);
        fz = Math.cos(yaw) * Math.cos(pitch);

        boolean players = ModuleRegistry.on("PlayerESP"), mobs = ModuleRegistry.on("MobESP");
        boolean items = ModuleRegistry.on("ItemESP"), tracers = ModuleRegistry.on("Tracers");
        boolean tags = ModuleRegistry.on("Nametags");
        float delta = counter.getTickProgress(false);
        if (players || mobs || items || tracers || tags) {
            for (Entity e : mc.world.getEntities()) {
                if (e == mc.player) continue;
                if (e instanceof PlayerEntity p) {
                    if (!players && !tracers && !tags) continue;
                    String name = tags ? p.getName().getString() + " " + (int) Math.ceil(p.getHealth()) + "hp "
                            + (int) mc.player.distanceTo(p) + "m" : null;
                    entity(e, delta, 0xFFFF5577, players, tracers, name);
                } else if (e instanceof MobEntity && mobs) {
                    entity(e, delta, 0xFF6BE675, true, false, null);
                } else if (e instanceof ItemEntity item && items) {
                    entity(e, delta, 0xFF5AC8FF, true, false,
                            item.getStack().getName().getString() + " x" + item.getStack().getCount());
                }
            }
        }
        for (Mark m : storage) block(m);
        for (Mark m : ores) block(m);
        overlay();
    }

    private static void overlay() {
        if (ModuleRegistry.on("Coordinates")) {
            String s = String.format("XYZ %.0f  %.0f  %.0f", mc.player.getX(), mc.player.getY(), mc.player.getZ());
            ctx.fill(4, h - 18, 10 + mc.textRenderer.getWidth(s), h - 4, 0xAA0E0F16);
            ctx.drawText(mc.textRenderer, s, 7, h - 15, 0xFFF2F0FA, false);
        }
        if (ModuleRegistry.on("ModuleList")) {
            List<String> names = new ArrayList<>();
            for (Module m : ModuleRegistry.all()) {
                if (m.enabled && !m.name.equals("ModuleList") && !m.name.equals("Notifications")) names.add(m.name);
            }
            names.sort(Comparator.comparingInt((String s) -> -mc.textRenderer.getWidth(s)));
            int y = 4;
            for (String s : names) {
                int x = w - mc.textRenderer.getWidth(s) - 8;
                ctx.fill(x - 2, y - 1, w, y + 10, 0x990E0F16);
                ctx.fill(w - 2, y - 1, w, y + 10, 0xFF9B78FF);
                ctx.drawText(mc.textRenderer, s, x + 1, y + 1, 0xFFE6DEFF, true);
                y += 11;
            }
        }
    }

    private static void entity(Entity e, float delta, int color, boolean box, boolean tracer, String name) {
        Vec3d now = e.getLerpedPos(delta);
        Box b = e.getBoundingBox().offset(now.x - e.getX(), now.y - e.getY(), now.z - e.getZ());
        if (tracer) {
            double[] c = project(now.x, now.y + e.getHeight() / 2, now.z);
            if (c != null) line(w / 2.0, h / 2.0, c[0], c[1], color);
        }
        box(b, color, box, name);
    }

    private static void block(Mark m) {
        BlockPos p = m.pos();
        box(new Box(p.getX() + 0.05, p.getY(), p.getZ() + 0.05, p.getX() + 0.95, p.getY() + 0.9, p.getZ() + 0.95),
                m.color(), true, null);
    }

    private static double[] project(double x, double y, double z) {
        double depth = (x - cam.x) * fx + (y - cam.y) * fy + (z - cam.z) * fz;
        if (depth < 0.1) return null;
        Vec3d n = mc.gameRenderer.project(new Vec3d(x, y, z));
        return new double[]{(n.x + 1) / 2 * w, (1 - n.y) / 2 * h};
    }

    private static void box(Box bb, int color, boolean draw, String name) {
        double minX = 1e9, minY = 1e9, maxX = -1e9, maxY = -1e9;
        for (int i = 0; i < 8; i++) {
            double[] p = project((i & 1) == 0 ? bb.minX : bb.maxX, (i & 2) == 0 ? bb.minY : bb.maxY,
                    (i & 4) == 0 ? bb.minZ : bb.maxZ);
            if (p == null) return;
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
            maxX = Math.max(maxX, p[0]);
            maxY = Math.max(maxY, p[1]);
        }
        if (maxX < 0 || minX > w || maxY < 0 || minY > h) return;
        int l = (int) Math.max(-2, minX), t = (int) Math.max(-2, minY);
        int r = (int) Math.min(w + 2, maxX) + 1, b = (int) Math.min(h + 2, maxY) + 1;
        if (draw) {
            ctx.fill(l, t, r, b, color & 0x22FFFFFF);
            ctx.fill(l, t, r, t + 1, color);
            ctx.fill(l, b - 1, r, b, color);
            ctx.fill(l, t + 1, l + 1, b - 1, color);
            ctx.fill(r - 1, t + 1, r, b - 1, color);
        }
        if (name != null) {
            int tw = mc.textRenderer.getWidth(name);
            int tx = (l + r) / 2 - tw / 2, ty = t - 11;
            ctx.fill(tx - 2, ty - 1, tx + tw + 2, ty + 9, 0x99000000);
            ctx.drawText(mc.textRenderer, name, tx, ty, color, false);
        }
    }

    private static void line(double x1, double y1, double x2, double y2, int color) {
        double dx = x2 - x1, dy = y2 - y1;
        int length = (int) Math.min(Math.sqrt(dx * dx + dy * dy), 2000);
        if (length < 1) return;
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate((float) x1, (float) y1);
        ctx.getMatrices().rotate((float) Math.atan2(dy, dx));
        ctx.fill(0, 0, length, 1, color);
        ctx.getMatrices().popMatrix();
    }
}
