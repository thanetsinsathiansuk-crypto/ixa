package dev.ixa;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

public class Net {
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(IxaMod.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    /** action: 0 = left click, 1 = barrage (V), 2 = execution (C) */
    public record Cast(int action) {}
    public record Cooldowns(int barrage, int execute) {}

    static void register() {
        CHANNEL.registerMessage(0, Cast.class,
                (m, buf) -> buf.writeByte(m.action()),
                buf -> new Cast(buf.readByte()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> {
                        ServerPlayer p = ctx.get().getSender();
                        if (p != null) Abilities.cast(p, m.action());
                    });
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Cooldowns.class,
                (m, buf) -> { buf.writeVarInt(m.barrage()); buf.writeVarInt(m.execute()); },
                buf -> new Cooldowns(buf.readVarInt(), buf.readVarInt()),
                (m, ctx) -> {
                    ctx.get().enqueueWork(() -> dev.ixa.client.ClientEvents.setCooldowns(m.barrage(), m.execute()));
                    ctx.get().setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void sync(ServerPlayer p, int barrage, int execute) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> p), new Cooldowns(barrage, execute));
    }
}
