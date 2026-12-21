package kim.biryeong.minigamelib.camera.api;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CameraEffects {
    private static final Map<UUID, Float> FOV_BY_PLAYER = new ConcurrentHashMap<>();
    private static boolean initialized;
    private static boolean warnedDisabled;

    private CameraEffects() {
    }

    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (FOV_BY_PLAYER.isEmpty() || (server.getTickCount() % 20 != 0 && server.overworld().getGameTime() % 120 != 0)) {
                return;
            }

            FOV_BY_PLAYER.forEach((uuid, fov) -> {
                ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                if (player != null) {
                    sync(player);
                }
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> FOV_BY_PLAYER.remove(handler.getPlayer().getUUID()));
    }

    public static void setFov(ServerPlayer player, float fov) {
        Objects.requireNonNull(player, "player");
        if (!Float.isFinite(fov) || fov < 1.0f || fov >= 180.0f) {
            throw new IllegalArgumentException("fov must be finite and in the range [1.0, 180.0)");
        }
        if (!kim.biryeong.minigamelib.shaderfx.impl.ModConfig.getInstance().dynamicFovShader ) {
            if (warnedDisabled) return;
            warnedDisabled = true;
            org.slf4j.LoggerFactory.getLogger("minigamelib").warn("CameraEffects.setFov needs \"dynamic-fov-shader\": true in config/minigame-lib/shaderfx.json (off by default on 26.3)");
            return;
        }
        Float prior = FOV_BY_PLAYER.put(player.getUUID(), fov);
        if (prior == null || prior.intValue() != (int)fov) sync(player);
    }

    public static void resetFov(ServerPlayer player) {
        Objects.requireNonNull(player, "player");
        if (FOV_BY_PLAYER.remove(player.getUUID()) != null) sync(player);
    }

    public static Float getFov(ServerPlayer player) { return FOV_BY_PLAYER.get(player.getUUID()); }

    public static void sync(ServerPlayer player) {
        var view = kim.biryeong.minigamelib.cinematic.CameraViews.get(player);
        var level = view == null ? player.level() : view.level();
        Float fov = getFov(player);
        long time = fov == null ? level.getGameTime() : encodedTime(level.getGameTime(), fov.intValue());
        kim.biryeong.minigamelib.cinematic.CameraViews.send(player, new ClientboundSetTimePacket(time, ((net.minecraft.server.level.ServerLevel) level).clockManager().createFullSyncPacket().clockUpdates()));
    }

    // One 128-tick band per degree, 120 ticks of clock and eight ticks of drift margin.
    static long encodedTime(long tick, int fov) {
        return (fov - 181L) * 128 + Math.floorMod(tick, 120);
    }

    /** Add only to GPU start stamps. Gameplay and server-side expiry use real time. */
    public static int clockOffset(ServerPlayer player, long tick) {
        Float fov = getFov(player);
        return fov == null ? 0 : Math.floorMod(encodedTime(tick, fov.intValue()) - tick, 24000);
    }
}
