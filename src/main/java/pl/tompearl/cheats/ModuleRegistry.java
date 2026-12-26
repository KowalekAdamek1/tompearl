package pl.tompearl.cheats;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.FishingBobberEntity;
import net.minecraft.entity.vehicle.AbstractBoatEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.BowItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/** Wszystkie moduly i ich logika. */
public final class ModuleRegistry {
    private ModuleRegistry() {}

    public static final String[] CATEGORIES = {"Combat", "Movement", "Player", "Render", "World", "Misc"};
    private static final List<Module> MODULES = new ArrayList<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static List<Module> all() {
        return MODULES;
    }

    public static Module find(String name) {
        for (Module m : MODULES) if (m.name.equals(name)) return m;
        return null;
    }

    public static boolean on(String name) {
        Module m = find(name);
        return m != null && m.enabled;
    }

    private static Module add(String name, String category, String description) {
        Module m = new Module(name, category, description);
        MODULES.add(m);
        return m;
    }

    static {
        combat();
        movement();
        player();
        render();
        world();
        misc();
        load();
    }

    // ------------------------------------------------------------ COMBAT
    private static void combat() {
        Module killAura = add("KillAura", "Combat", "Bije cele wokol ciebie");
        killAura.slider("Zasieg", 3.0, 2.0, 6.0, 0.1).option("Gracze", true).option("Potwory", true)
                .option("Zwierzeta", false).option("Obracaj", true).option("Przez sciany", false)
                .tick(mc -> {
                    if (mc.currentScreen != null || mc.player.getAttackCooldownProgress(0f) < 0.95f) return;
                    LivingEntity target = nearest(mc, killAura);
                    if (target == null) return;
                    if (killAura.is("Obracaj")) look(mc.player, target.getEyePos().subtract(0, 0.3, 0));
                    attack(mc, target);
                });

        add("TriggerBot", "Combat", "Bije to na co patrzysz")
                .tick(mc -> {
                    if (mc.currentScreen != null || mc.player.getAttackCooldownProgress(0f) < 0.95f) return;
                    if (mc.crosshairTarget instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity e
                            && e.isAlive()) attack(mc, e);
                });

        Module clicker = add("AutoClicker", "Combat", "Klika przy trzymaniu LPM");
        clicker.slider("CPS", 10, 1, 20, 1).tick(mc -> {
            if (mc.currentScreen != null || !mc.options.attackKey.isPressed()) return;
            clicker.timer += (int) clicker.get("CPS");
            if (clicker.timer < 20) return;
            clicker.timer -= 20;
            if (mc.crosshairTarget instanceof EntityHitResult hit) attack(mc, hit.getEntity());
            else if (mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.MISS)
                mc.player.swingHand(Hand.MAIN_HAND);
        });

        Module aim = add("AimAssist", "Combat", "Delikatnie celuje w przeciwnika");
        aim.slider("Zasieg", 4.5, 2.0, 8.0, 0.5).slider("Sila", 4, 1, 20, 1).option("Gracze", true)
                .option("Potwory", true).option("Zwierzeta", false).option("Przez sciany", false)
                .tick(mc -> {
                    if (mc.currentScreen != null) return;
                    LivingEntity t = nearest(mc, aim);
                    if (t == null) return;
                    float[] want = angles(mc.player, t.getEyePos().subtract(0, 0.3, 0));
                    float max = (float) aim.get("Sila");
                    mc.player.setYaw(mc.player.getYaw() + clamp(wrap(want[0] - mc.player.getYaw()), max));
                    mc.player.setPitch(mc.player.getPitch() + clamp(want[1] - mc.player.getPitch(), max));
                });

        add("Criticals", "Combat", "Podskakuje gdy cel jest blisko")
                .tick(mc -> {
                    if (mc.player.isOnGround() && mc.options.attackKey.isPressed()
                            && mc.crosshairTarget instanceof EntityHitResult) mc.player.jump();
                });

        Module velocity = add("Velocity", "Combat", "Zmniejsza odrzut");
        velocity.slider("Poziomo %", 0, 0, 100, 5).slider("Pionowo %", 100, 0, 100, 5).tick(mc -> {
            if (mc.player.hurtTime == 9) {
                Vec3d v = mc.player.getVelocity();
                double h = velocity.get("Poziomo %") / 100.0, y = velocity.get("Pionowo %") / 100.0;
                mc.player.setVelocity(v.x * h, v.y > 0 ? v.y * y : v.y, v.z * h);
            }
        });

        add("AutoTotem", "Combat", "Trzyma totem w lewej rece")
                .tick(mc -> {
                    if (!canClick(mc) || mc.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)) return;
                    for (int i = 0; i < 36; i++) {
                        if (mc.player.getInventory().getStack(i).isOf(Items.TOTEM_OF_UNDYING)) {
                            click(mc, i < 9 ? 36 + i : i, 40, SlotActionType.SWAP);
                            return;
                        }
                    }
                });

        add("AutoArmor", "Combat", "Zaklada zbroje w puste sloty")
                .tick(mc -> {
                    if (!canClick(mc)) return;
                    for (int i = 0; i < 36; i++) {
                        ItemStack s = mc.player.getInventory().getStack(i);
                        EquippableComponent eq = s.get(DataComponentTypes.EQUIPPABLE);
                        if (eq == null) continue;
                        EquipmentSlot slot = eq.slot();
                        if (slot != EquipmentSlot.HEAD && slot != EquipmentSlot.CHEST
                                && slot != EquipmentSlot.LEGS && slot != EquipmentSlot.FEET) continue;
                        if (!mc.player.getEquippedStack(slot).isEmpty()) continue;
                        click(mc, i < 9 ? 36 + i : i, 0, SlotActionType.QUICK_MOVE);
                        return;
                    }
                });

        Module soup = add("AutoSoup", "Combat", "Je zupe przy malym HP");
        soup.slider("HP", 12, 2, 19, 1).tick(mc -> {
            if (soup.timer > 0) { soup.timer--; return; }
            if (mc.currentScreen != null || mc.player.getHealth() > soup.get("HP")) return;
            int slot = hotbar(mc, s -> s.isOf(Items.MUSHROOM_STEW));
            if (slot < 0) return;
            useSlot(mc, slot);
            soup.timer = 6;
        });

        Module pot = add("AutoPot", "Combat", "Rzuca potke leczaca pod siebie");
        pot.slider("HP", 10, 2, 19, 1).tick(mc -> {
            if (pot.timer > 0) { pot.timer--; return; }
            if (mc.currentScreen != null || mc.player.getHealth() > pot.get("HP")) return;
            int slot = hotbar(mc, ModuleRegistry::isHealPotion);
            if (slot < 0) return;
            float pitch = mc.player.getPitch();
            mc.player.setPitch(90);
            useSlot(mc, slot);
            mc.player.setPitch(pitch);
            pot.timer = 12;
        });

        Module eat = add("AutoEat", "Combat", "Je gdy jestes glodny");
        eat.slider("Glod", 14, 1, 19, 1).tick(mc -> {
            boolean hungry = mc.player.getHungerManager().getFoodLevel() <= eat.get("Glod");
            if (eat.timer == 1) {
                if (mc.player.getHungerManager().getFoodLevel() >= 20
                        || !mc.player.getInventory().getSelectedStack().contains(DataComponentTypes.FOOD)) {
                    mc.options.useKey.setPressed(false);
                    eat.timer = 0;
                } else {
                    mc.options.useKey.setPressed(true);
                }
                return;
            }
            if (!hungry || mc.currentScreen != null) return;
            int slot = hotbar(mc, s -> s.contains(DataComponentTypes.FOOD));
            if (slot < 0) return;
            mc.player.getInventory().setSelectedSlot(slot);
            mc.options.useKey.setPressed(true);
            eat.timer = 1;
        }).onDisable(mc -> mc.options.useKey.setPressed(false));

        add("AutoWeapon", "Combat", "Wybiera miecz/topor gdy celujesz w moba")
                .tick(mc -> {
                    if (!(mc.crosshairTarget instanceof EntityHitResult h) || !(h.getEntity() instanceof LivingEntity)) return;
                    int slot = hotbar(mc, s -> s.isIn(ItemTags.SWORDS));
                    if (slot < 0) slot = hotbar(mc, s -> s.isIn(ItemTags.AXES));
                    if (slot >= 0) mc.player.getInventory().setSelectedSlot(slot);
                });

        Module bow = add("BowAimbot", "Combat", "Celuje lukiem przy naciaganiu");
        bow.slider("Zasieg", 40, 10, 80, 5).option("Gracze", true).option("Potwory", true)
                .option("Zwierzeta", false).option("Przez sciany", false)
                .tick(mc -> {
                    if (!mc.player.isUsingItem() || !(mc.player.getActiveItem().getItem() instanceof BowItem)) return;
                    LivingEntity t = nearest(mc, bow);
                    if (t == null) return;
                    double speed = 3.0 * BowItem.getPullProgress(mc.player.getItemUseTime());
                    if (speed < 0.3) return;
                    Vec3d to = t.getEyePos().subtract(0, 0.3, 0);
                    double ticks = mc.player.getEyePos().distanceTo(to) / speed;
                    to = to.add(t.getVelocity().x * ticks, 0.025 * ticks * ticks, t.getVelocity().z * ticks);
                    look(mc.player, to);
                });

        Module fastBow = add("FastBow", "Combat", "Sam puszcza strzale po naciagnieciu");
        fastBow.slider("Naciag", 20, 4, 20, 1).tick(mc -> {
            if (mc.player.isUsingItem() && mc.player.getActiveItem().getItem() instanceof BowItem
                    && mc.player.getItemUseTime() >= fastBow.get("Naciag")) mc.interactionManager.stopUsingItem(mc.player);
        });

        Module crystal = add("CrystalAura", "Combat", "Stawia i wysadza krysztaly");
        crystal.slider("Zasieg", 4.5, 3.0, 6.0, 0.5).slider("Delay", 4, 1, 20, 1).tick(mc -> {
            if (crystal.timer > 0) { crystal.timer--; return; }
            if (mc.currentScreen != null) return;
            PlayerEntity enemy = null;
            double best = 8;
            for (Entity e : mc.world.getEntities()) {
                if (e instanceof PlayerEntity p && p != mc.player && p.isAlive() && mc.player.distanceTo(p) < best) {
                    enemy = p;
                    best = mc.player.distanceTo(p);
                }
            }
            if (enemy == null) return;
            double range = crystal.get("Zasieg");
            for (Entity e : mc.world.getEntities()) {
                if (e instanceof EndCrystalEntity && mc.player.distanceTo(e) <= range && e.distanceTo(enemy) < 5) {
                    attack(mc, e);
                    crystal.timer = (int) crystal.get("Delay");
                    return;
                }
            }
            int slot = hotbar(mc, s -> s.isOf(Items.END_CRYSTAL));
            if (slot < 0) return;
            BlockPos feet = enemy.getBlockPos();
            for (Direction d : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
                BlockPos base = feet.offset(d).down();
                BlockState state = mc.world.getBlockState(base);
                if (!(state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK))) continue;
                if (!mc.world.getBlockState(base.up()).isAir()) continue;
                Vec3d hit = Vec3d.ofCenter(base).add(0, 0.5, 0);
                if (mc.player.getEyePos().distanceTo(hit) > range) continue;
                int old = mc.player.getInventory().getSelectedSlot();
                mc.player.getInventory().setSelectedSlot(slot);
                mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(hit, Direction.UP, base, false));
                mc.player.swingHand(Hand.MAIN_HAND);
                mc.player.getInventory().setSelectedSlot(old);
                crystal.timer = (int) crystal.get("Delay");
                return;
            }
        });

        Module surround = add("Surround", "Combat", "Otacza twoje nogi obsydianem");
        surround.tick(mc -> {
            if (!mc.player.isOnGround()) return;
            int slot = hotbar(mc, s -> s.isOf(Items.OBSIDIAN));
            if (slot < 0) return;
            BlockPos p = mc.player.getBlockPos();
            for (Direction d : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
                if (place(mc, p.offset(d), slot)) return;
            }
        });

        Module web = add("Web", "Combat", "Stawia pajeczyne pod przeciwnikiem");
        web.slider("Zasieg", 4.5, 2.0, 5.0, 0.5).tick(mc -> {
            int slot = hotbar(mc, s -> s.isOf(Items.COBWEB));
            if (slot < 0) return;
            for (Entity e : mc.world.getEntities()) {
                if (e instanceof PlayerEntity p && p != mc.player && mc.player.distanceTo(p) <= web.get("Zasieg")
                        && place(mc, p.getBlockPos(), slot)) return;
            }
        });
    }

    // ------------------------------------------------------------ MOVEMENT
    private static void movement() {
        Module fly = add("Fly", "Movement", "Latanie (skok/shift gora/dol)");
        fly.slider("Predkosc", 1.0, 0.5, 5.0, 0.5).tick(mc -> {
            mc.player.getAbilities().flying = true;
            mc.player.getAbilities().setFlySpeed((float) (0.05 * fly.get("Predkosc")));
        }).onDisable(mc -> {
            mc.player.getAbilities().setFlySpeed(0.05f);
            if (!mc.player.isCreative() && !mc.player.isSpectator()) mc.player.getAbilities().flying = false;
        });

        add("NoFall", "Movement", "Brak obrazen od upadku")
                .tick(mc -> {
                    if (mc.player.fallDistance > 2.5 && !mc.player.isGliding()) {
                        mc.player.networkHandler.sendPacket(
                                new PlayerMoveC2SPacket.OnGroundOnly(true, mc.player.horizontalCollision));
                    }
                });

        Module speed = add("Speed", "Movement", "Szybsze chodzenie");
        speed.slider("Predkosc", 0.35, 0.25, 1.0, 0.05).tick(mc -> move(mc, speed.get("Predkosc"), false));

        Module bhop = add("Bhop", "Movement", "Automatyczne skakanie w biegu");
        bhop.slider("Predkosc", 0.35, 0.25, 0.8, 0.05).tick(mc -> {
            if (moving(mc)) {
                if (mc.player.isOnGround()) mc.player.jump();
                move(mc, bhop.get("Predkosc"), true);
            }
        });

        add("Jesus", "Movement", "Chodzenie po wodzie")
                .tick(mc -> {
                    if ((mc.player.isTouchingWater() || mc.player.isInLava()) && !mc.options.sneakKey.isPressed()) {
                        Vec3d v = mc.player.getVelocity();
                        mc.player.setVelocity(v.x, 0.11, v.z);
                    }
                });

        add("Spider", "Movement", "Wspinanie po scianach")
                .tick(mc -> {
                    if (mc.player.horizontalCollision) {
                        Vec3d v = mc.player.getVelocity();
                        mc.player.setVelocity(v.x, 0.2, v.z);
                    }
                });

        Module step = add("Step", "Movement", "Wchodzi na bloki bez skoku");
        step.slider("Wysokosc", 1.0, 1.0, 2.5, 0.5)
                .tick(mc -> stepHeight(mc, step.get("Wysokosc") + 0.1))
                .onDisable(mc -> stepHeight(mc, 0.6));

        Module vclip = add("VClip", "Movement", "Teleport w pionie przy wlaczeniu");
        vclip.slider("Bloki", -3, -10, 10, 1).tick(mc -> {
            mc.player.setPosition(mc.player.getX(), mc.player.getY() + vclip.get("Bloki"), mc.player.getZ());
            vclip.toggle(mc);
        });

        add("ElytraFly", "Movement", "Elytra bez fajerwerkow (spacja/shift)")
                .tick(mc -> {
                    if (!mc.player.isGliding()) return;
                    Vec3d look = mc.player.getRotationVec(1f);
                    double y = mc.options.jumpKey.isPressed() ? 0.5 : mc.options.sneakKey.isPressed() ? -0.5 : 0;
                    double f = mc.options.forwardKey.isPressed() ? 1.2 : 0;
                    mc.player.setVelocity(look.x * f, y, look.z * f);
                });

        add("BoatFly", "Movement", "Latanie lodka (spacja w gore)")
                .tick(mc -> {
                    if (mc.player.getVehicle() instanceof AbstractBoatEntity boat) {
                        Vec3d v = boat.getVelocity();
                        boat.setYaw(mc.player.getYaw());
                        boat.setVelocity(v.x, mc.options.jumpKey.isPressed() ? 0.3 : -0.02, v.z);
                    }
                });

        add("Scaffold", "Movement", "Stawia bloki pod nogami")
                .tick(mc -> {
                    int slot = hotbar(mc, s -> s.getItem() instanceof BlockItem);
                    if (slot >= 0) place(mc, mc.player.getBlockPos().down(), slot);
                });

        add("SafeWalk", "Movement", "Kuca na krawedzi bloku")
                .tick(mc -> {
                    boolean edge = mc.player.isOnGround() && mc.world.getBlockState(
                            BlockPos.ofFloored(mc.player.getX(), mc.player.getY() - 0.5, mc.player.getZ())).isAir();
                    mc.options.sneakKey.setPressed(edge || physical(mc, mc.options.sneakKey));
                })
                .onDisable(mc -> mc.options.sneakKey.setPressed(false));

        add("InventoryMove", "Movement", "Ruch przy otwartym ekwipunku")
                .tick(mc -> {
                    if (!(mc.currentScreen instanceof TomPearlScreen)
                            && !(mc.currentScreen instanceof net.minecraft.client.gui.screen.ingame.HandledScreen<?>)) return;
                    KeyBinding[] keys = {mc.options.forwardKey, mc.options.backKey, mc.options.leftKey,
                            mc.options.rightKey, mc.options.jumpKey};
                    for (KeyBinding k : keys) k.setPressed(physical(mc, k));
                });
    }

    // ------------------------------------------------------------ PLAYER
    private static void player() {
        add("AutoMine", "Player", "Sam trzyma lewy przycisk")
                .tick(mc -> {
                    if (mc.currentScreen == null) mc.options.attackKey.setPressed(true);
                })
                .onDisable(mc -> mc.options.attackKey.setPressed(false));

        add("AutoTool", "Player", "Wybiera najlepsze narzedzie")
                .tick(mc -> {
                    if (!mc.options.attackKey.isPressed() || !(mc.crosshairTarget instanceof BlockHitResult hit)
                            || mc.crosshairTarget.getType() != HitResult.Type.BLOCK) return;
                    BlockState state = mc.world.getBlockState(hit.getBlockPos());
                    int best = -1;
                    float speed = mc.player.getInventory().getSelectedStack().getMiningSpeedMultiplier(state);
                    for (int i = 0; i < 9; i++) {
                        float s = mc.player.getInventory().getStack(i).getMiningSpeedMultiplier(state);
                        if (s > speed) { speed = s; best = i; }
                    }
                    if (best >= 0) mc.player.getInventory().setSelectedSlot(best);
                });

        Module afk = add("AntiAFK", "Player", "Skacze i obraca sie co chwile");
        afk.slider("Sekundy", 10, 2, 60, 1).tick(mc -> {
            if (++afk.timer < afk.get("Sekundy") * 20) return;
            afk.timer = 0;
            mc.player.setYaw(mc.player.getYaw() + 45);
            mc.player.swingHand(Hand.MAIN_HAND);
            if (mc.player.isOnGround()) mc.player.jump();
        });

        Module fish = add("AutoFish", "Player", "Sam lowi ryby");
        fish.tick(mc -> {
            if (fish.timer > 0) {
                if (--fish.timer == 0 && mc.player.getMainHandStack().isOf(Items.FISHING_ROD)) use(mc);
                return;
            }
            if (!mc.player.getMainHandStack().isOf(Items.FISHING_ROD)) return;
            FishingBobberEntity bobber = mc.player.fishHook;
            if (bobber == null) return;
            if (bobber.isTouchingWater() && bobber.getVelocity().y < -0.2
                    && Math.abs(bobber.getVelocity().x) < 0.02) {
                use(mc);
                fish.timer = 20;
            }
        });

        add("AutoRespawn", "Player", "Odradza po smierci")
                .tick(mc -> {
                    if (mc.player.isDead()) mc.player.requestRespawn();
                });

        add("FastPlace", "Player", "Szybkie stawianie blokow")
                .tick(mc -> {
                    if (mc.currentScreen == null && mc.options.useKey.isPressed()
                            && mc.player.getMainHandStack().getItem() instanceof BlockItem
                            && mc.crosshairTarget instanceof BlockHitResult hit
                            && mc.crosshairTarget.getType() == HitResult.Type.BLOCK) {
                        mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
                        mc.player.swingHand(Hand.MAIN_HAND);
                    }
                });

        Module steal = add("ChestStealer", "Player", "Wyciaga itemy ze skrzyn");
        steal.slider("Delay", 2, 0, 10, 1).tick(mc -> {
            if (steal.timer > 0) { steal.timer--; return; }
            ScreenHandler h = mc.player.currentScreenHandler;
            int size = h instanceof GenericContainerScreenHandler g ? g.getRows() * 9
                    : h instanceof ShulkerBoxScreenHandler ? 27 : 0;
            for (int i = 0; i < size; i++) {
                if (h.getSlot(i).hasStack()) {
                    click(mc, i, 0, SlotActionType.QUICK_MOVE);
                    steal.timer = (int) steal.get("Delay");
                    return;
                }
            }
        });
    }

    // ------------------------------------------------------------ RENDER (rysowanie w Hud)
    private static void render() {
        add("PlayerESP", "Render", "Ramki na graczach");
        add("MobESP", "Render", "Ramki na mobach");
        add("ItemESP", "Render", "Ramki na lezacych itemach");
        add("ChestESP", "Render", "Skrzynie i beczki przez sciany");
        add("StorageESP", "Render", "Shulkery, hoppery, piece, spawnery");
        add("Tracers", "Render", "Linie do graczy");
        add("Nametags", "Render", "Nicki, HP i dystans");
        Module ores = add("CaveFinder", "Render", "Pokazuje rudy przez sciany");
        ores.slider("Promien", 12, 4, 24, 2).option("Diamenty", true).option("Debris", true)
                .option("Zloto", false).option("Zelazo", false).option("Emeraldy", true);

        Module bright = add("Fullbright", "Render", "Pelna jasnosc");
        bright.tick(mc -> mc.player.addStatusEffect(
                        new StatusEffectInstance(StatusEffects.NIGHT_VISION, 420, 0, false, false)))
                .onDisable(mc -> mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION));

        add("NoRender", "Render", "Usuwa slepote, ciemnosc i nudnosci")
                .tick(mc -> {
                    mc.player.removeStatusEffect(StatusEffects.BLINDNESS);
                    mc.player.removeStatusEffect(StatusEffects.DARKNESS);
                    mc.player.removeStatusEffect(StatusEffects.NAUSEA);
                });
    }

    // ------------------------------------------------------------ WORLD
    private static void world() {
        Module nuker = add("Nuker", "World", "Kopie bloki wokol (najlepiej creative)");
        nuker.slider("Promien", 3, 1, 4, 1).option("Tylko od nog", true).tick(mc -> {
            if (mc.currentScreen != null) return;
            int r = (int) nuker.get("Promien");
            BlockPos p = mc.player.getBlockPos();
            BlockPos best = null;
            double dist = 4.5;
            for (BlockPos pos : BlockPos.iterate(p.add(-r, nuker.is("Tylko od nog") ? 0 : -r, -r), p.add(r, r, r))) {
                BlockState s = mc.world.getBlockState(pos);
                if (s.isAir() || !s.getFluidState().isEmpty() || s.getHardness(mc.world, pos) < 0) continue;
                double d = mc.player.getEyePos().distanceTo(Vec3d.ofCenter(pos));
                if (d < dist) { dist = d; best = pos.toImmutable(); }
            }
            if (best != null) {
                mc.interactionManager.updateBlockBreakingProgress(best, Direction.UP);
                mc.player.swingHand(Hand.MAIN_HAND);
            }
        });
    }

    // ------------------------------------------------------------ MISC
    private static void misc() {
        Module gg = add("AutoGG", "Misc", "Pisze gg gdy cel zginie");
        add("Notifications", "Misc", "Komunikat przy wlaczaniu modulow").enabled = true;
        add("Coordinates", "Misc", "Koordynaty na ekranie");
        add("ModuleList", "Misc", "Lista wlaczonych modulow").enabled = true;
        gg.tick(mc -> {
            if (gg.timer > 0) gg.timer--;
            if (lastTarget != null && lastTarget.isDead()) {
                if (gg.timer == 0) {
                    mc.player.networkHandler.sendChatMessage("gg");
                    gg.timer = 100;
                }
                lastTarget = null;
            }
        });
    }

    // ------------------------------------------------------------ POMOCNICZE
    private static PlayerEntity lastTarget;

    private static void attack(MinecraftClient mc, Entity e) {
        if (e instanceof PlayerEntity p) lastTarget = p;
        mc.interactionManager.attackEntity(mc.player, e);
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    private static LivingEntity nearest(MinecraftClient mc, Module m) {
        LivingEntity best = null;
        double range = m.get("Zasieg");
        for (Entity entity : mc.world.getEntities()) {
            if (!(entity instanceof LivingEntity e) || e == mc.player || !e.isAlive()) continue;
            if (e instanceof ArmorStandEntity) continue;
            if (e instanceof PlayerEntity p) {
                if (!m.is("Gracze") || p.isSpectator() || p.isCreative()) continue;
            } else if (e instanceof Monster) {
                if (!m.is("Potwory")) continue;
            } else if (!(e instanceof MobEntity) || !m.is("Zwierzeta")) {
                continue;
            }
            double d = mc.player.distanceTo(e);
            if (d > range || (!m.is("Przez sciany") && !mc.player.canSee(e))) continue;
            range = d;
            best = e;
        }
        return best;
    }

    private static float wrap(float deg) {
        deg %= 360;
        if (deg >= 180) deg -= 360;
        if (deg < -180) deg += 360;
        return deg;
    }

    private static float clamp(float v, float max) {
        return Math.max(-max, Math.min(max, v));
    }

    private static float[] angles(ClientPlayerEntity p, Vec3d to) {
        Vec3d d = to.subtract(p.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90f;
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        return new float[]{yaw, pitch};
    }

    private static void look(ClientPlayerEntity p, Vec3d to) {
        float[] a = angles(p, to);
        p.setYaw(p.getYaw() + wrap(a[0] - p.getYaw()));
        p.setPitch(a[1]);
    }

    private static int hotbar(MinecraftClient mc, Predicate<ItemStack> test) {
        for (int i = 0; i < 9; i++) if (test.test(mc.player.getInventory().getStack(i))) return i;
        return -1;
    }

    private static void use(MinecraftClient mc) {
        mc.interactionManager.interactItem(mc.player, Hand.MAIN_HAND);
        mc.player.swingHand(Hand.MAIN_HAND);
    }

    private static void useSlot(MinecraftClient mc, int slot) {
        int old = mc.player.getInventory().getSelectedSlot();
        mc.player.getInventory().setSelectedSlot(slot);
        use(mc);
        mc.player.getInventory().setSelectedSlot(old);
    }

    private static boolean isHealPotion(ItemStack s) {
        if (!s.isOf(Items.SPLASH_POTION)) return false;
        PotionContentsComponent c = s.get(DataComponentTypes.POTION_CONTENTS);
        if (c == null) return false;
        for (StatusEffectInstance e : c.getEffects()) {
            if (e.getEffectType().equals(StatusEffects.INSTANT_HEALTH)) return true;
        }
        return false;
    }

    private static boolean canClick(MinecraftClient mc) {
        return mc.currentScreen == null && mc.player.currentScreenHandler == mc.player.playerScreenHandler
                && mc.player.currentScreenHandler.getCursorStack().isEmpty();
    }

    private static void click(MinecraftClient mc, int slot, int button, SlotActionType type) {
        mc.interactionManager.clickSlot(mc.player.currentScreenHandler.syncId, slot, button, type, mc.player);
    }

    /** Stawia blok z podanego slotu, opierajac go o sasiedni blok. */
    private static boolean place(MinecraftClient mc, BlockPos pos, int slot) {
        if (!mc.world.getBlockState(pos).isReplaceable()) return false;
        for (Direction d : Direction.values()) {
            BlockPos support = pos.offset(d);
            if (mc.world.getBlockState(support).isReplaceable()) continue;
            Direction side = d.getOpposite();
            Vec3d hit = Vec3d.ofCenter(support).add(side.getOffsetX() * 0.5, side.getOffsetY() * 0.5, side.getOffsetZ() * 0.5);
            if (mc.player.getEyePos().distanceTo(hit) > 4.8) continue;
            int old = mc.player.getInventory().getSelectedSlot();
            mc.player.getInventory().setSelectedSlot(slot);
            mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(hit, side, support, false));
            mc.player.swingHand(Hand.MAIN_HAND);
            mc.player.getInventory().setSelectedSlot(old);
            return true;
        }
        return false;
    }

    private static boolean moving(MinecraftClient mc) {
        return mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed()
                || mc.options.leftKey.isPressed() || mc.options.rightKey.isPressed();
    }

    private static void move(MinecraftClient mc, double speed, boolean air) {
        if (!moving(mc) || (!air && !mc.player.isOnGround())) return;
        double f = (mc.options.forwardKey.isPressed() ? 1 : 0) - (mc.options.backKey.isPressed() ? 1 : 0);
        double s = (mc.options.leftKey.isPressed() ? 1 : 0) - (mc.options.rightKey.isPressed() ? 1 : 0);
        double len = Math.sqrt(f * f + s * s);
        if (len == 0) return;
        double yaw = Math.toRadians(mc.player.getYaw());
        double x = (-Math.sin(yaw) * f + Math.cos(yaw) * s) / len;
        double z = (Math.cos(yaw) * f + Math.sin(yaw) * s) / len;
        mc.player.setVelocity(x * speed, mc.player.getVelocity().y, z * speed);
    }

    private static void stepHeight(MinecraftClient mc, double v) {
        EntityAttributeInstance a = mc.player.getAttributeInstance(EntityAttributes.STEP_HEIGHT);
        if (a != null) a.setBaseValue(v);
    }

    private static boolean physical(MinecraftClient mc, KeyBinding k) {
        int code = InputUtil.fromTranslationKey(k.getBoundKeyTranslationKey()).getCode();
        return code > 31 && InputUtil.isKeyPressed(mc.getWindow(), code);
    }

    // ------------------------------------------------------------ CONFIG
    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("tompearlcheats.json");
    }

    public static void save() {
        JsonObject root = new JsonObject();
        for (Module m : MODULES) {
            JsonObject o = new JsonObject();
            o.addProperty("enabled", m.enabled);
            o.addProperty("key", m.key);
            for (Module.Setting s : m.settings) o.addProperty("s:" + s.name, s.value);
            root.add(m.name, o);
        }
        try {
            Files.writeString(file(), GSON.toJson(root));
        } catch (Exception e) {
            System.err.println("TomPearlCheats config: " + e);
        }
    }

    private static void load() {
        try {
            if (!Files.exists(file())) return;
            JsonObject root = GSON.fromJson(Files.readString(file()), JsonObject.class);
            for (Module m : MODULES) {
                if (root == null || !root.has(m.name)) continue;
                JsonObject o = root.getAsJsonObject(m.name);
                if (o.has("enabled")) m.enabled = o.get("enabled").getAsBoolean();
                if (o.has("key")) m.key = o.get("key").getAsInt();
                for (Module.Setting s : m.settings) {
                    if (o.has("s:" + s.name)) s.set(o.get("s:" + s.name).getAsDouble());
                }
            }
        } catch (Exception e) {
            System.err.println("TomPearlCheats config: " + e);
        }
    }
}
