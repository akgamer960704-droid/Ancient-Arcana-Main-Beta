package com.ancientarcana.client;

import com.ancientarcana.AncientArcana;
import com.ancientarcana.registry.ModItems;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Wires the two-handed PlayerAnimator clips (ancient_shears_hold_two_handed &
 * ancient_shears_snip_two_handed) onto players holding or harvesting with Ancient Shears,
 * plus client-side boss music stopping when a Boss is tamed via Aegis Seal.
 */
@Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class AncientShearsClientAnim {
    private static final ResourceLocation LAYER_ID = AncientArcana.id("ancient_shears_layer");
    private static final ResourceLocation HOLD_ANIM_ID = AncientArcana.id("ancient_shears_hold_two_handed");
    private static final ResourceLocation SNIP_ANIM_ID = AncientArcana.id("ancient_shears_snip_two_handed");

    private static final Map<UUID, Integer> SNIP_LOCK_TICKS = new ConcurrentHashMap<>();
    private static final Map<UUID, Boolean> HOLDING_STATE = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            try {
                PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(
                        LAYER_ID, 60, player -> new ModifierLayer<>()
                );
            } catch (Throwable ignored) {
            }
        });
    }

    @SuppressWarnings("unchecked")
    private static ModifierLayer<IAnimation> getLayer(AbstractClientPlayer player) {
        try {
            var data = PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER_ID);
            if (data instanceof ModifierLayer<?> layer) {
                return (ModifierLayer<IAnimation>) layer;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void playTwoHandedSnip(int playerEntityId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Entity e = mc.level.getEntity(playerEntityId);
        if (!(e instanceof AbstractClientPlayer player)) return;

        SNIP_LOCK_TICKS.put(player.getUUID(), 22);
        ModifierLayer<IAnimation> layer = getLayer(player);
        if (layer == null) return;
        try {
            KeyframeAnimation anim = PlayerAnimationRegistry.getAnimation(SNIP_ANIM_ID);
            if (anim != null) {
                layer.setAnimation(new KeyframeAnimationPlayer(anim));
            }
        } catch (Throwable ignored) {
        }
    }

    public static void stopActiveBossMusic() {
        Minecraft mc = Minecraft.getInstance();
        try {
            mc.getMusicManager().stopPlaying();
            mc.getSoundManager().stop(null, SoundSource.MUSIC);
        } catch (Throwable ignored) {
        }
    }

    @Mod.EventBusSubscriber(modid = AncientArcana.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static class ClientTickHooks {
        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                if (!SNIP_LOCK_TICKS.isEmpty()) SNIP_LOCK_TICKS.clear();
                if (!HOLDING_STATE.isEmpty()) HOLDING_STATE.clear();
                return;
            }

            for (AbstractClientPlayer player : mc.level.players()) {
                UUID id = player.getUUID();
                int lock = SNIP_LOCK_TICKS.getOrDefault(id, 0);
                boolean justFinishedSnip = false;
                if (lock > 0) {
                    int next = lock - 1;
                    if (next > 0) {
                        SNIP_LOCK_TICKS.put(id, next);
                        continue;
                    }
                    SNIP_LOCK_TICKS.remove(id);
                    justFinishedSnip = true;
                }

                boolean holding = player.getMainHandItem().is(ModItems.ANCIENT_SHEARS.get());
                boolean prev = HOLDING_STATE.getOrDefault(id, false);
                if (holding != prev || justFinishedSnip) {
                    HOLDING_STATE.put(id, holding);
                    ModifierLayer<IAnimation> layer = getLayer(player);
                    if (layer != null) {
                        try {
                            if (holding) {
                                KeyframeAnimation holdAnim = PlayerAnimationRegistry.getAnimation(HOLD_ANIM_ID);
                                if (holdAnim != null) {
                                    layer.setAnimation(new KeyframeAnimationPlayer(holdAnim));
                                }
                            } else {
                                layer.setAnimation(null);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        }
    }
}
