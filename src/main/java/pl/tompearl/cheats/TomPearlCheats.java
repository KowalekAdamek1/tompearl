package pl.tompearl.cheats;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

public final class TomPearlCheats implements ClientModInitializer {
    private static KeyBinding openGui;
    private Object world;

    @Override
    public void onInitializeClient() {
        openGui = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.tompearlcheats.open",
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyBinding.Category.MISC
        ));
        HudElementRegistry.addLast(Identifier.of("tompearlcheats", "hud"), Hud::render);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(MinecraftClient client) {
        while (openGui.wasPressed()) {
            if (client.currentScreen == null) client.setScreen(new TomPearlScreen());
        }
        Hud.tick(client);
        if (client.world == null || client.player == null || client.interactionManager == null) {
            world = null;
            return;
        }
        // po wejsciu na swiat uruchom moduly zapisane jako wlaczone
        if (world != client.world) {
            world = client.world;
            for (Module m : ModuleRegistry.all()) if (m.enabled) m.enable.accept(client);
        }
        for (Module m : ModuleRegistry.all()) {
            if (m.key >= 0) {
                boolean down = client.currentScreen == null && InputUtil.isKeyPressed(client.getWindow(), m.key);
                if (down && !m.keyDown) {
                    m.toggle(client);
                    if (ModuleRegistry.on("Notifications")) {
                        client.player.sendMessage(Text.literal(m.name + (m.enabled ? " \u00a7aON" : " \u00a7cOFF")), true);
                    }
                }
                m.keyDown = down;
            }
            if (m.enabled) m.tick.accept(client);
        }
    }
}
