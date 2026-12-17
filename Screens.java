package com.mylauncher.menu;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import java.util.*;

class Screens {
    static final int[] ACCENTS = {0xFF7C5CFF, 0xFF0FA98C, 0xFFE0567A, 0xFFD98214, 0xFF2F8FE0};

    abstract static class Flat extends Screen {
        private record Hit(int x, int y, int w, int h, Runnable run) { }
        final List<Hit> hits = new ArrayList<>();

        Flat(String title) { super(Component.literal(title)); }

        void button(GuiGraphics g, String label, int x, int y, int w, int h, boolean active, int mx, int my, Runnable run) {
            boolean over = mx >= x && mx < x + w && my >= y && my < y + h;
            g.fill(x, y, x + w, y + h, over ? 0xE03A3A50 : 0xD01E1E2C);
            g.fill(x, y, x + (active ? 3 : 0), y + h, ACCENTS[Mod.accent]);
            if (active) g.fill(x + 3, y + h - 1, x + w, y + h, ACCENTS[Mod.accent]);
            g.drawCenteredString(font, label, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
            hits.add(new Hit(x, y, w, h, run));
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
            if (e.button() == 0) for (Hit h : List.copyOf(hits))
                if (e.x() >= h.x && e.x() < h.x + h.w && e.y() >= h.y && e.y() < h.y + h.h) { h.run.run(); return true; }
            return super.mouseClicked(e, twice);
        }
    }

    static class Home extends Flat {
        Home() { super("My Launcher"); }

        @Override
        public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
            renderPanorama(g, delta);
            g.fill(0, 0, width, height, 0x70080812);
            hits.clear();
            int x = width / 2 - 80, y = height / 2 - 55;
            g.drawCenteredString(font, "MY LAUNCHER", width / 2, y - 20, ACCENTS[Mod.accent]);
            button(g, "Singleplayer", x, y, 160, 24, true, mx, my, () -> minecraft.setScreen(new SelectWorldScreen(this)));
            button(g, "Multiplayer", x, y + 28, 160, 24, false, mx, my, () -> minecraft.setScreen(new JoinMultiplayerScreen(this)));
            button(g, "Mods", x, y + 56, 78, 24, false, mx, my, () -> minecraft.setScreen(new Menu(this)));
            button(g, "Settings", x + 82, y + 56, 78, 24, false, mx, my, () -> minecraft.setScreen(new OptionsScreen(this, minecraft.options)));
            button(g, "Quit", x, y + 84, 160, 20, false, mx, my, minecraft::stop);
        }

        @Override
        public boolean shouldCloseOnEsc() { return false; }
    }

    static class Menu extends Flat {
        private final Screen parent;
        private String query = "";
        private int page;

        Menu(Screen parent) {
            super("Mods");
            this.parent = parent;
        }

        @Override
        protected void init() {
            var box = new EditBox(font, width / 2 - 70, height / 2 - 104, 140, 16, Component.literal("Search"));
            box.setHint(Component.literal("Search..."));
            box.setValue(query);
            box.setResponder(s -> { query = s.toLowerCase(); page = 0; });
            addRenderableWidget(box);
        }

        @Override
        public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
            if (minecraft.level == null) renderPanorama(g, delta);
            else renderBlurredBackground(g);
            g.fill(0, 0, width, height, 0x60000000);
            hits.clear();
            int x = width / 2 - 152, y = height / 2 - 110;
            g.fill(x, y, x + 304, y + 220, 0xF0121220);
            g.fill(x, y, x + 304, y + 2, ACCENTS[Mod.accent]);
            g.drawString(font, "MY LAUNCHER", x + 6, y + 10, ACCENTS[Mod.accent]);
            var names = Mod.ALL.stream().filter(n -> n.toLowerCase().contains(query)).toList();
            int pages = Math.max(1, (names.size() + 14) / 15);
            page = Math.floorMod(page, pages);
            for (int i = page * 15; i < Math.min(names.size(), page * 15 + 15); i++) {
                var m = Mod.modules.get(names.get(i));
                int slot = i - page * 15;
                button(g, names.get(i), x + 4 + slot % 3 * 100, y + 28 + slot / 3 * 30, 96, 26, m.on, mx, my, () -> m.on = !m.on);
            }
            button(g, "< " + (page + 1) + "/" + pages + " >", x + 4, y + 190, 58, 22, false, mx, my, () -> page++);
            button(g, "Edit HUD", x + 66, y + 190, 58, 22, false, mx, my,
                    () -> { if (minecraft.level != null) minecraft.setScreen(new Edit()); });
            button(g, "Theme", x + 128, y + 190, 54, 22, false, mx, my, () -> Mod.accent = (Mod.accent + 1) % ACCENTS.length);
            button(g, "Reset", x + 186, y + 190, 54, 22, false, mx, my, Mod::defaults);
            button(g, "Close", x + 244, y + 190, 56, 22, false, mx, my, this::onClose);
        }

        @Override
        public void onClose() { minecraft.setScreen(parent); }

        @Override
        public void removed() { Mod.save(); }

        @Override
        public boolean isPauseScreen() { return false; }
    }

    static class Edit extends Screen {
        private String drag;
        private double dx, dy;

        Edit() { super(Component.literal("Edit HUD")); }

        @Override
        public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
            g.fill(0, 0, width, height, 0x50000000);
            for (String n : Mod.HUD) if (Mod.modules.get(n).on) Mod.draw(g, n);
            g.drawCenteredString(font, "Drag: move | Scroll: size | Right-click: color/rainbow | Middle: background",
                    width / 2, height - 12, 0xFFFFFFFF);
        }

        private String at(double mx, double my) {
            for (String n : Mod.HUD) {
                var m = Mod.modules.get(n);
                if (m.on && mx >= m.x && mx <= m.x + m.w * m.scale && my >= m.y && my <= m.y + m.h * m.scale) return n;
            }
            return null;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent e, boolean twice) {
            String n = at(e.x(), e.y());
            if (n == null) return false;
            var m = Mod.modules.get(n);
            if (e.button() == 0) { drag = n; dx = e.x() - m.x; dy = e.y() - m.y; }
            if (e.button() == 1) m.color = (m.color + 1) % (Mod.COLORS.length + 1);
            if (e.button() == 2) m.bg = !m.bg;
            return true;
        }

        @Override
        public boolean mouseDragged(MouseButtonEvent e, double ddx, double ddy) {
            if (drag == null) return false;
            var m = Mod.modules.get(drag);
            m.x = (int) (e.x() - dx);
            m.y = (int) (e.y() - dy);
            return true;
        }

        @Override
        public boolean mouseReleased(MouseButtonEvent e) {
            drag = null;
            return true;
        }

        @Override
        public boolean mouseScrolled(double mx, double my, double h, double v) {
            String n = at(mx, my);
            if (n == null) return false;
            var m = Mod.modules.get(n);
            m.scale = (float) Math.max(0.5, Math.min(3, m.scale + v * 0.1));
            return true;
        }

        @Override
        public void removed() { Mod.save(); }

        @Override
        public boolean isPauseScreen() { return false; }
    }
}
