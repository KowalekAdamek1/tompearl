package pl.tompearl.cheats;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** Menu: zakladki na gorze, moduly po lewej, ustawienia po prawej. */
public final class TomPearlScreen extends Screen {
    private static final int BG = 0xF20F1017;
    private static final int PANEL = 0xFF181A24;
    private static final int HOVER = 0xFF222536;
    private static final int ACCENT = 0xFF9B78FF;
    private static final int TEXT = 0xFFF2F0FA;
    private static final int MUTED = 0xFF8A8CA3;
    private static final int ROW = 22;

    private static String tab = "Combat";
    private static Module selected;
    private int scroll, settingsScroll;
    private boolean binding;
    private Module.Setting dragging;
    private int px, py, pw, ph, listW;

    public TomPearlScreen() {
        super(Text.literal("TomPearlCheats"));
    }

    @Override
    protected void init() {
        pw = Math.min(440, width - 16);
        ph = Math.min(260, height - 16);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        listW = pw * 45 / 100;
        if (selected == null || !selected.category.equals(tab)) selected = modules().get(0);
    }

    private List<Module> modules() {
        List<Module> list = new ArrayList<>();
        for (Module m : ModuleRegistry.all()) if (m.category.equals(tab)) list.add(m);
        return list;
    }

    private int listTop() {
        return py + 50;
    }

    private int sx() {
        return px + listW + 8;
    }

    @Override
    public void renderBackground(DrawContext c, int mouseX, int mouseY, float delta) {
        c.fill(0, 0, width, height, 0x80000000);
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        round(c, px - 1, py - 1, pw + 2, ph + 2, 0x809B78FF);
        round(c, px, py, pw, ph, BG);
        c.drawText(textRenderer, "TomPearl", px + 10, py + 9, TEXT, true);
        c.drawText(textRenderer, "Cheats", px + 10 + textRenderer.getWidth("TomPearl"), py + 9, ACCENT, true);
        String hint = "PPM: ustawienia";
        c.drawText(textRenderer, hint, px + pw - 10 - textRenderer.getWidth(hint), py + 9, MUTED, false);

        int tabW = (pw - 16) / ModuleRegistry.CATEGORIES.length;
        for (int i = 0; i < ModuleRegistry.CATEGORIES.length; i++) {
            String name = ModuleRegistry.CATEGORIES[i];
            int x = px + 8 + i * tabW;
            boolean active = name.equals(tab);
            boolean hover = inside(mouseX, mouseY, x, py + 24, tabW - 2, 18);
            round(c, x, py + 24, tabW - 2, 18, active ? ACCENT : hover ? HOVER : PANEL);
            c.drawText(textRenderer, name, x + (tabW - 2 - textRenderer.getWidth(name)) / 2, py + 29,
                    active ? 0xFFFFFFFF : MUTED, false);
        }

        // lista modulow
        int bottom = py + ph - 8;
        c.enableScissor(px + 8, listTop(), px + listW, bottom);
        List<Module> list = modules();
        for (int i = 0; i < list.size(); i++) {
            Module m = list.get(i);
            int y = listTop() + i * ROW - scroll;
            boolean hover = inside(mouseX, mouseY, px + 8, y, listW - 8, ROW - 2);
            round(c, px + 8, y, listW - 8, ROW - 2, hover || m == selected ? HOVER : PANEL);
            if (m == selected) c.fill(px + 8, y + 3, px + 10, y + ROW - 5, ACCENT);
            c.drawText(textRenderer, m.name, px + 15, y + 6, m.enabled ? TEXT : MUTED, false);
            toggle(c, px + listW - 28, y + 5, m.enabled);
        }
        c.disableScissor();

        // ustawienia
        int x = sx(), sw = px + pw - 8 - x;
        round(c, x, listTop(), sw, bottom - listTop(), PANEL);
        if (selected == null) return;
        c.enableScissor(x, listTop(), x + sw, bottom);
        int y = listTop() + 8 - settingsScroll;
        c.drawText(textRenderer, selected.name, x + 10, y, ACCENT, true);
        y += 13;
        for (String line : wrap(selected.description, sw - 20)) {
            c.drawText(textRenderer, line, x + 10, y, MUTED, false);
            y += 10;
        }
        y += 6;
        String key = binding ? "Nacisnij klawisz..." : "Klawisz: " + keyName(selected.key);
        round(c, x + 10, y, sw - 20, 16, binding ? ACCENT : HOVER);
        c.drawText(textRenderer, key, x + 16, y + 4, TEXT, false);
        y += 22;
        for (Module.Setting s : selected.settings) {
            if (s.isToggle()) {
                c.drawText(textRenderer, s.name, x + 10, y + 2, TEXT, false);
                toggle(c, x + sw - 32, y + 1, s.on());
                y += 18;
            } else {
                String v = s.step >= 1 ? String.valueOf((int) s.value) : String.format("%.2f", s.value);
                c.drawText(textRenderer, s.name, x + 10, y, TEXT, false);
                c.drawText(textRenderer, v, x + sw - 10 - textRenderer.getWidth(v), y, ACCENT, false);
                int bw = sw - 20;
                int fill = (int) (bw * (s.value - s.min) / (s.max - s.min));
                c.fill(x + 10, y + 13, x + 10 + bw, y + 16, 0xFF343647);
                c.fill(x + 10, y + 13, x + 10 + fill, y + 16, ACCENT);
                round(c, x + 7 + fill, y + 11, 6, 7, 0xFFFFFFFF);
                y += 24;
            }
        }
        c.disableScissor();
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();
        int button = click.button();
        int tabW = (pw - 16) / ModuleRegistry.CATEGORIES.length;
        for (int i = 0; i < ModuleRegistry.CATEGORIES.length; i++) {
            if (inside(mx, my, px + 8 + i * tabW, py + 24, tabW - 2, 18)) {
                tab = ModuleRegistry.CATEGORIES[i];
                scroll = 0;
                settingsScroll = 0;
                binding = false;
                selected = modules().get(0);
                return true;
            }
        }
        if (my < listTop() || my > py + ph - 8) return true;
        List<Module> list = modules();
        for (int i = 0; i < list.size(); i++) {
            if (inside(mx, my, px + 8, listTop() + i * ROW - scroll, listW - 8, ROW - 2)) {
                if (selected != list.get(i)) settingsScroll = 0;
                selected = list.get(i);
                binding = false;
                if (button == 0) selected.toggle(client);
                return true;
            }
        }
        if (selected == null) return true;
        int x = sx(), sw = px + pw - 8 - x;
        int y = listTop() + 8 - settingsScroll + 13 + wrap(selected.description, sw - 20).size() * 10 + 6;
        if (inside(mx, my, x + 10, y, sw - 20, 16)) {
            binding = true;
            return true;
        }
        y += 22;
        for (Module.Setting s : selected.settings) {
            int height = s.isToggle() ? 18 : 24;
            if (inside(mx, my, x + 6, y - 2, sw - 12, height)) {
                if (s.isToggle()) {
                    s.set(s.on() ? 0 : 1);
                    ModuleRegistry.save();
                } else {
                    dragging = s;
                    drag(mx);
                }
                return true;
            }
            y += height;
        }
        return true;
    }

    private void drag(double mx) {
        int x = sx(), sw = px + pw - 8 - x;
        double t = Math.max(0, Math.min(1, (mx - x - 10) / (sw - 20)));
        dragging.set(dragging.min + (dragging.max - dragging.min) * t);
    }

    @Override
    public boolean mouseDragged(Click click, double offsetX, double offsetY) {
        if (dragging != null) drag(click.x());
        return true;
    }

    @Override
    public boolean mouseReleased(Click click) {
        if (dragging != null) ModuleRegistry.save();
        dragging = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int visible = py + ph - 8 - listTop();
        if (mouseX < sx()) {
            int max = Math.max(0, modules().size() * ROW - visible);
            scroll = Math.max(0, Math.min(max, scroll - (int) (vertical * ROW)));
        } else {
            settingsScroll = Math.max(0, Math.min(200, settingsScroll - (int) (vertical * 18)));
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        int key = input.key();
        if (binding) {
            selected.key = key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_DELETE ? -1 : key;
            selected.keyDown = true;
            binding = false;
            ModuleRegistry.save();
            return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            close();
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        ModuleRegistry.save();
    }

    private static String keyName(int key) {
        return key < 0 ? "brak" : InputUtil.Type.KEYSYM.createFromCode(key).getLocalizedText().getString();
    }

    private List<String> wrap(String text, int max) {
        List<String> lines = new ArrayList<>();
        String line = "";
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (textRenderer.getWidth(next) > max && !line.isEmpty()) {
                lines.add(line);
                line = word;
            } else {
                line = next;
            }
        }
        lines.add(line);
        return lines;
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static void toggle(DrawContext c, int x, int y, boolean on) {
        round(c, x, y, 20, 10, on ? ACCENT : 0xFF343647);
        round(c, x + (on ? 11 : 1), y + 1, 8, 8, 0xFFFFFFFF);
    }

    private static void round(DrawContext c, int x, int y, int w, int h, int color) {
        c.fill(x + 2, y, x + w - 2, y + 1, color);
        c.fill(x + 1, y + 1, x + w - 1, y + 2, color);
        c.fill(x, y + 2, x + w, y + h - 2, color);
        c.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, color);
        c.fill(x + 2, y + h - 1, x + w - 2, y + h, color);
    }
}
