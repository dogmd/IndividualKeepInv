package rose.individualkeepinv;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.minecraft.datafixer.DataFixTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.PersistentState;
import net.minecraft.world.PersistentStateManager;
import net.minecraft.world.PersistentStateType;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static rose.individualkeepinv.IndividualKeepInv.LOGGER;
import static rose.individualkeepinv.IndividualKeepInv.MOD_ID;

public class KeepInvMap extends PersistentState {

    public static final Codec<UUID> UUID_CODEC = Codec.STRING.xmap(
            UUID::fromString, // decode: string -> UUID
            UUID::toString    // encode: UUID -> string
    );

    public static final Codec<KeepInvMap> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(UUID_CODEC, Codec.BOOL).fieldOf("invStateMap").forGetter(kim -> kim.invStateMap),
            Codec.BOOL.fieldOf("keepInvDefault").forGetter(kim -> kim.keepInvDefault)
    ).apply(instance, KeepInvMap::new));

    public static boolean getPlayerState(PlayerEntity player) {
        var theServer = player.getEntityWorld().getServer();

        if (theServer == null) {
            LOGGER.info("Tried to get player keepInv state but server was null! ({})", player.getName());
            return false;
        }

        KeepInvMap kim = KeepInvMap.getInvStates(theServer);

        return kim.invStateMap.get(player.getUuid());
    }

    public static void setPlayerState(PlayerEntity player, boolean bool) {
        var theServer = player.getEntityWorld().getServer();

        if (theServer == null) return;

        KeepInvMap kim = KeepInvMap.getInvStates(theServer);

        kim.invStateMap.put(player.getUuid(), bool);
        kim.markDirty();
    }

    public static void setDefaultState(MinecraftServer theServer, boolean bool) {
        KeepInvMap kim = KeepInvMap.getInvStates(theServer);

        kim.keepInvDefault = bool;
        kim.markDirty();
    }

    private static final PersistentStateType<KeepInvMap> STATE_TYPE = new PersistentStateType<>(MOD_ID, KeepInvMap::new, CODEC, DataFixTypes.PLAYER);

    public HashMap<UUID, Boolean> invStateMap;
    public boolean keepInvDefault;

    public KeepInvMap() {
        invStateMap = new HashMap<>();
        keepInvDefault = false;
    }

    public KeepInvMap(Map<UUID, Boolean> map, boolean invDefault) {
        invStateMap = new HashMap<>(map);
        keepInvDefault = invDefault;
    }

    public static KeepInvMap getInvStates(MinecraftServer server) {
        PersistentStateManager psm = server.getWorld(World.OVERWORLD).getPersistentStateManager();
        return psm.getOrCreate(STATE_TYPE);
    }

    @SuppressWarnings("unused")
    public static void onJoin(ServerPlayNetworkHandler handler, PacketSender sender, MinecraftServer server) {
        var theServer = handler.player.getEntityWorld().getServer();

        if (theServer == null) return;

        KeepInvMap kim = KeepInvMap.getInvStates(theServer);

        if (!kim.invStateMap.containsKey(handler.player.getUuid())) {
            kim.invStateMap.put(handler.player.getUuid(), kim.keepInvDefault);
            kim.markDirty();
            LOGGER.info("Initialized KeepInv state for {} to {}", handler.player.getName(), kim.keepInvDefault);
        }
    }

    public static void onRespawn(ServerPlayerEntity oldPlayer, ServerPlayerEntity newPlayer, boolean alive) {
        var theServer = newPlayer.getEntityWorld().getServer();

        if (theServer == null) return;

        KeepInvMap kim = KeepInvMap.getInvStates(theServer);

        boolean keepInv = kim.invStateMap.getOrDefault(oldPlayer.getUuid(), kim.keepInvDefault);

        if (!alive) {
            if (keepInv) {
                newPlayer.copyFrom(oldPlayer, true);
                newPlayer.setHealth(20.0f);
            } else {
                newPlayer.experienceLevel = 0;
                newPlayer.totalExperience = 0;
                newPlayer.experienceProgress = 0.0f;
            }
        }
    }
}
