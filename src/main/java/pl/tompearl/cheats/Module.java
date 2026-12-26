package pl.tompearl.cheats;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.MinecraftClient;

/** Jeden modul: nazwa, ustawienia, klawisz i akcje. */
public final class Module {
    public static final class Setting {
        public final String name;
        public final double min, max, step;
        public double value;

        Setting(String name, double def, double min, double max, double step) {
            this.name = name;
            this.value = def;
            this.min = min;
            this.max = max;
            this.step = step;
        }

        public boolean isToggle() {
            return step == 0;
        }

        public boolean on() {
            return value > 0.5;
        }

        public void set(double v) {
            double snapped = step == 0 ? v : Math.round(v / step) * step;
            value = Math.max(min, Math.min(max, snapped));
        }
    }

    public final String name, category, description;
    public final List<Setting> settings = new ArrayList<>();
    public boolean enabled;
    public int key = -1;
    boolean keyDown;
    int timer;

    Consumer<MinecraftClient> tick = mc -> {};
    Consumer<MinecraftClient> enable = mc -> {};
    Consumer<MinecraftClient> disable = mc -> {};

    Module(String name, String category, String description) {
        this.name = name;
        this.category = category;
        this.description = description;
    }

    Module slider(String n, double def, double min, double max, double step) {
        settings.add(new Setting(n, def, min, max, step));
        return this;
    }

    Module option(String n, boolean def) {
        settings.add(new Setting(n, def ? 1 : 0, 0, 1, 0));
        return this;
    }

    Module tick(Consumer<MinecraftClient> c) {
        tick = c;
        return this;
    }

    Module onEnable(Consumer<MinecraftClient> c) {
        enable = c;
        return this;
    }

    Module onDisable(Consumer<MinecraftClient> c) {
        disable = c;
        return this;
    }

    public double get(String n) {
        for (Setting s : settings) if (s.name.equals(n)) return s.value;
        return 0;
    }

    public boolean is(String n) {
        return get(n) > 0.5;
    }

    public void toggle(MinecraftClient mc) {
        enabled = !enabled;
        timer = 0;
        if (mc.player != null && mc.world != null) {
            if (enabled) enable.accept(mc);
            else disable.accept(mc);
        }
        ModuleRegistry.save();
    }
}
