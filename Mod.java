package com.mylauncher.menu;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class Mod implements ClientModInitializer {
    static class Module {
        boolean on, bg = true;
        int x, y, color;
        float scale = 1;
        transient int w = 60, h = 14;
    }
    static final String[] HUD = {"FPS", "CPS", "Coords", "Nether", "Direction", "Rotation", "Biome", "Dimension", "Chunk",
            "Light", "Sky light", "Block light", "Speed", "Vertical speed", "Fall dist", "State", "Travelled", "Death point",
            "Ping", "Players", "Server", "Clock", "Clock 24h", "Date", "Day", "Game clock", "Weather", "Session",
            "Memory", "Render dist", "FOV", "Resolution", "Java", "CPU cores", "Username", "Watermark", "Gamemode", "Difficulty",
            "Health", "Hunger", "Saturation", "Absorption", "Air", "XP", "Armor points", "Held item", "Item name", "Offhand",
            "Arrows", "Totems", "Gapples", "Pearls", "Crystals", "Rockets", "Obsidian", "Potions", "Free slots",
            "Target", "Target mob", "Target dist", "Block below", "Effects", "Keystrokes", "Armor", "Elytra"};
    static final String[] TOGGLES = {"AutoSprint", "Fullbright", "AutoJump", "ToggleSneak", "AutoWalk", "UnlimitedFPS"};
    static final List<String> ALL = new ArrayList<>();
    static { ALL.addAll(List.of(HUD)); ALL.addAll(List.of(TOGGLES)); }
    static String death = "none";
    static double travelled;
    private static boolean wasDead, wasBright, wasFps;
    private static final boolean[] held = new boolean[3];
    static final int[] COLORS = {0xFFFFFFFF, 0xFF55FFFF, 0xFF55FF55, 0xFFFFFF55, 0xFFFF5555, 0xFFFF55FF};
    static final Map<String, Module> modules = new LinkedHashMap<>();
    static int accent;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("launchermenu-v3.json");
    private static final List<Long> left = new ArrayList<>(), right = new ArrayList<>();
    private static final long START = System.currentTimeMillis();
    private static boolean wasL, wasR;

    static void defaults() {
        modules.clear();
        int i = 0;
        for (String n : HUD) {
            Module m = new Module();
            m.x = i < 12 ? 4 : 130;
            m.y = 4 + (i % 12) * 16;
            m.on = List.of("FPS", "CPS", "Coords", "Ping", "Clock").contains(n);
            modules.put(n, m);
            i++;
        }
        for (String n : TOGGLES) modules.put(n, new Module());
    }

    static void save() {
        try { Files.writeString(FILE, new Gson().toJson(modules)); }
        catch (Exception e) { e.printStackTrace(); }
    }

    @Override
    public void onInitializeClient() {
        defaults();
        try {
            Map<String, Module> saved = new Gson().fromJson(Files.readString(FILE),
                    new TypeToken<Map<String, Module>>() {}.getType());
            saved.forEach((k, v) -> { if (modules.containsKey(k)) { v.w = 60; v.h = 14; modules.put(k, v); } });
        } catch (Exception ignored) { }

        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("launchermenu", "main"));
        var open = KeyBindingHelper.registerKeyBinding(new KeyMapping("Open Launcher Menu",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_CONTROL, category));

        var copy = KeyBindingHelper.registerKeyBinding(new KeyMapping("Copy Coordinates",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, category));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (open.consumeClick()) mc.setScreen(new Screens.Menu(null));
            while (copy.consumeClick()) if (mc.player != null)
                mc.keyboardHandler.setClipboard(mc.player.getBlockX() + " " + mc.player.getBlockY() + " " + mc.player.getBlockZ());
            if (mc.player != null && mc.level != null) tickToggles(mc);
            if (mc.screen != null && mc.screen.getClass() == TitleScreen.class) mc.setScreen(new Screens.Home());
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("launchermenu", "hud"), (g, delta) -> {
            Minecraft mc = Minecraft.getInstance();
            long now = System.currentTimeMillis(), window = mc.getWindow().handle();
            boolean l = mc.screen == null && GLFW.glfwGetMouseButton(window, 0) == GLFW.GLFW_PRESS;
            boolean r = mc.screen == null && GLFW.glfwGetMouseButton(window, 1) == GLFW.GLFW_PRESS;
            if (l && !wasL) left.add(now);
            if (r && !wasR) right.add(now);
            wasL = l;
            wasR = r;
            left.removeIf(t -> now - t > 1000);
            right.removeIf(t -> now - t > 1000);
            if (mc.options.hideGui || mc.screen instanceof Screens.Menu || mc.screen instanceof Screens.Edit) return;
            for (String n : HUD) if (modules.get(n).on) draw(g, n);
        });
    }

    private static void hold(Minecraft mc, String name, KeyMapping k, int i) {
        if (modules.get(name).on) { k.setDown(true); held[i] = true; }
        else if (held[i]) { k.setDown(false); held[i] = false; }
    }

    private static void tickToggles(Minecraft mc) {
        var p = mc.player;
        hold(mc, "AutoSprint", mc.options.keySprint, 0);
        hold(mc, "ToggleSneak", mc.options.keyShift, 1);
        hold(mc, "AutoWalk", mc.options.keyUp, 2);
        if (modules.get("AutoJump").on) mc.options.autoJump().set(true);
        if (modules.get("Fullbright").on) {
            p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.NIGHT_VISION, 400, 0, false, false, false));
            wasBright = true;
        } else if (wasBright) { p.removeEffect(net.minecraft.world.effect.MobEffects.NIGHT_VISION); wasBright = false; }
        if (modules.get("UnlimitedFPS").on) { mc.options.framerateLimit().set(260); wasFps = true; }
        else if (wasFps) { mc.options.framerateLimit().set(120); wasFps = false; }
        if (p.isDeadOrDying() && !wasDead)
            death = p.getBlockX() + " " + p.getBlockY() + " " + p.getBlockZ();
        wasDead = p.isDeadOrDying();
        travelled += Math.hypot(p.getX() - p.xo, p.getZ() - p.zo);
    }

    private static int count(Item item) {
        var inv = Minecraft.getInstance().player.getInventory();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++)
            if (inv.getItem(i).is(item)) total += inv.getItem(i).getCount();
        return total;
    }

    private static List<String> text(String n) {
        Minecraft mc = Minecraft.getInstance();
        var p = mc.player;
        var level = mc.level;
        var pos = p.blockPosition();
        return List.of(switch (n) {
            case "FPS" -> "FPS: " + mc.getFps();
            case "CPS" -> "CPS: " + left.size() + " | " + right.size();
            case "Coords" -> "XYZ: " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
            case "Nether" -> level.dimension() == net.minecraft.world.level.Level.NETHER
                    ? "Overworld: " + pos.getX() * 8 + " " + pos.getZ() * 8
                    : "Nether: " + Math.floorDiv(pos.getX(), 8) + " " + Math.floorDiv(pos.getZ(), 8);
            case "Direction" -> "Facing: " + p.getDirection().getName();
            case "Biome" -> "Biome: " + level.getBiome(pos).unwrapKey().map(k -> k.identifier().getPath()).orElse("?");
            case "Light" -> "Light: " + level.getMaxLocalRawBrightness(pos);
            case "Speed" -> String.format("Speed: %.1f b/s", Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) * 20);
            case "Ping" -> {
                var info = mc.getConnection().getPlayerInfo(p.getUUID());
                yield "Ping: " + (info == null ? 0 : info.getLatency()) + " ms";
            }
            case "Server" -> mc.getCurrentServer() == null ? "Singleplayer" : mc.getCurrentServer().ip;
            case "Clock" -> LocalTime.now().format(DateTimeFormatter.ofPattern("hh:mm a"));
            case "Date" -> LocalDate.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy"));
            case "Day" -> "Day " + level.getDayTime() / 24000;
            case "Session" -> {
                long s = (System.currentTimeMillis() - START) / 1000;
                yield String.format("Played %d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
            }
            case "Memory" -> {
                var rt = Runtime.getRuntime();
                yield "RAM: " + (rt.totalMemory() - rt.freeMemory()) / 1048576 + " MB";
            }
            case "Health" -> String.format("HP: %.1f", p.getHealth());
            case "Saturation" -> String.format("Saturation: %.1f", p.getFoodData().getSaturationLevel());
            case "Held item" -> {
                var s = p.getMainHandItem();
                yield s.isDamageableItem() ? "Durability: " + (s.getMaxDamage() - s.getDamageValue())
                        : "Holding: " + s.getCount();
            }
            case "Arrows" -> "Arrows: " + count(Items.ARROW);
            case "Totems" -> "Totems: " + count(Items.TOTEM_OF_UNDYING);
            case "Target" -> mc.hitResult instanceof BlockHitResult b && b.getType() == HitResult.Type.BLOCK
                    ? level.getBlockState(b.getBlockPos()).getBlock().getName().getString() : "No block";
            case "Rotation" -> String.format("Yaw %.0f Pitch %.0f", net.minecraft.util.Mth.wrapDegrees(p.getYRot()), p.getXRot());
            case "Death point" -> "Died at: " + death;
            case "Game clock" -> {
                long t = level.getDayTime() % 24000;
                yield String.format("World time %02d:%02d", (t / 1000 + 6) % 24, (t % 1000) * 60 / 1000);
            }
            case "Weather" -> "Weather: " + (level.isThundering() ? "Thunder" : level.isRaining() ? "Rain" : "Clear");
            case "XP" -> "XP level: " + p.experienceLevel;
            case "Hunger" -> "Food: " + p.getFoodData().getFoodLevel();
            case "Air" -> "Air: " + p.getAirSupply() / 20;
            case "Armor points" -> "Armor: " + p.getArmorValue();
            case "Absorption" -> String.format("Absorb: %.1f", p.getAbsorptionAmount());
            case "Fall dist" -> String.format("Fall: %.1f", (double) p.fallDistance);
            case "Vertical speed" -> String.format("Y speed: %.1f", p.getDeltaMovement().y * 20);
            case "Chunk" -> "Chunk: " + (pos.getX() >> 4) + " " + (pos.getZ() >> 4);
            case "Players" -> "Players: " + mc.getConnection().getOnlinePlayers().size();
            case "Render dist" -> "Render: " + mc.options.renderDistance().get();
            case "FOV" -> "FOV: " + mc.options.fov().get();
            case "Resolution" -> mc.getWindow().getWidth() + "x" + mc.getWindow().getHeight();
            case "Java" -> "Java " + System.getProperty("java.version");
            case "CPU cores" -> "Cores: " + Runtime.getRuntime().availableProcessors();
            case "Username" -> mc.getUser().getName();
            case "Watermark" -> "MY LAUNCHER";
            case "Gamemode" -> "Mode: " + mc.gameMode.getPlayerMode().getName();
            case "Difficulty" -> "Difficulty: " + level.getDifficulty().getKey();
            case "Item name" -> p.getMainHandItem().isEmpty() ? "Empty hand" : p.getMainHandItem().getHoverName().getString();
            case "Offhand" -> "Offhand: " + (p.getOffhandItem().isEmpty() ? "-" : p.getOffhandItem().getHoverName().getString());
            case "Potions" -> "Potions: " + (count(Items.POTION) + count(Items.SPLASH_POTION));
            case "Gapples" -> "Gapples: " + (count(Items.GOLDEN_APPLE) + count(Items.ENCHANTED_GOLDEN_APPLE));
            case "Pearls" -> "Pearls: " + count(Items.ENDER_PEARL);
            case "Crystals" -> "Crystals: " + count(Items.END_CRYSTAL);
            case "Rockets" -> "Rockets: " + count(Items.FIREWORK_ROCKET);
            case "Obsidian" -> "Obsidian: " + count(Items.OBSIDIAN);
            case "Free slots" -> {
                int free = 0;
                for (int i = 0; i < 36; i++) if (p.getInventory().getItem(i).isEmpty()) free++;
                yield "Free slots: " + free;
            }
            case "Target mob" -> mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult e
                    ? e.getEntity().getName().getString() : "No entity";
            case "Target dist" -> mc.hitResult == null ? "Reach: -"
                    : String.format("Reach: %.1f", mc.hitResult.getLocation().distanceTo(p.getEyePosition()));
            case "Block below" -> level.getBlockState(pos.below()).getBlock().getName().getString();
            case "Sky light" -> "Sky light: " + level.getBrightness(net.minecraft.world.level.LightLayer.SKY, pos);
            case "Block light" -> "Block light: " + level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos);
            case "Dimension" -> level.dimension().identifier().getPath();
            case "State" -> p.isSprinting() ? "Sprinting" : p.isShiftKeyDown() ? "Sneaking" : "Walking";
            case "Travelled" -> String.format("Walked: %.0f m", travelled);
            case "Clock 24h" -> LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
            case "Elytra" -> {
                var s = p.getItemBySlot(EquipmentSlot.CHEST);
                yield s.is(Items.ELYTRA) ? "Elytra: " + (s.getMaxDamage() - s.getDamageValue()) : "Elytra: -";
            }
            default -> "";
        });
    }

    static int accentColor() { return Screens.ACCENTS[accent]; }

    static int color(Module m) {
        return m.color < COLORS.length ? COLORS[m.color]
                : java.awt.Color.HSBtoRGB(System.currentTimeMillis() % 3000 / 3000f, 0.7f, 1);
    }

    static void draw(GuiGraphics g, String n) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Module m = modules.get(n);
        List<String> lines = new ArrayList<>();
        if (n.equals("Effects")) {
            for (var e : mc.player.getActiveEffects())
                lines.add(e.getEffect().value().getDisplayName().getString() + " "
                        + (e.isInfiniteDuration() ? "∞" : e.getDuration() / 20 + "s"));
            if (lines.isEmpty()) lines.add("No effects");
        } else if (!n.equals("Keystrokes") && !n.equals("Armor")) lines.addAll(text(n));

        if (n.equals("Keystrokes")) { m.w = 58; m.h = 78; }
        else if (n.equals("Armor")) { m.w = 72; m.h = 18; }
        else {
            m.w = lines.stream().mapToInt(mc.font::width).max().orElse(0) + 8;
            m.h = lines.size() * 10 + 4;
        }
        m.x = Math.max(0, Math.min(m.x, g.guiWidth() - (int) (m.w * m.scale)));
        m.y = Math.max(0, Math.min(m.y, g.guiHeight() - (int) (m.h * m.scale)));

        g.pose().pushMatrix();
        g.pose().translate((float) m.x, (float) m.y);
        g.pose().scale(m.scale, m.scale);
        if (n.equals("Keystrokes")) {
            var o = mc.options;
            key(g, m, "W", o.keyUp.isDown(), 20, 0, 18);
            key(g, m, "A", o.keyLeft.isDown(), 0, 20, 18);
            key(g, m, "S", o.keyDown.isDown(), 20, 20, 18);
            key(g, m, "D", o.keyRight.isDown(), 40, 20, 18);
            key(g, m, "LMB", o.keyAttack.isDown(), 0, 40, 28);
            key(g, m, "RMB", o.keyUse.isDown(), 30, 40, 28);
            key(g, m, "SPACE", o.keyJump.isDown(), 0, 60, 58);
        } else {
            if (m.bg) g.fill(0, 0, m.w, m.h, 0xA0101018);
            g.fill(0, 0, 2, m.h, accentColor());
            if (n.equals("Armor")) {
                var slots = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
                for (int i = 0; i < 4; i++) {
                    var s = mc.player.getItemBySlot(slots[i]);
                    g.renderItem(s, 1 + i * 18, 1);
                    g.renderItemDecorations(mc.font, s, 1 + i * 18, 1);
                }
            } else for (int i = 0; i < lines.size(); i++) g.drawString(mc.font, lines.get(i), 4, 3 + i * 10, color(m));
        }
        g.pose().popMatrix();
    }

    private static void key(GuiGraphics g, Module m, String label, boolean down, int x, int y, int w) {
        var font = Minecraft.getInstance().font;
        g.fill(x, y, x + w, y + 18, down ? accentColor() : m.bg ? 0xA0101018 : 0x30000000);
        g.fill(x, y + 17, x + w, y + 18, accentColor());
        g.drawCenteredString(font, label, x + w / 2, y + 5, color(m));
    }
}
