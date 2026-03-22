package org.vmstudio.snowballs.forge;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import org.vmstudio.visor.api.ModLoader;
import org.vmstudio.visor.api.VisorAPI;
import org.vmstudio.snowballs.core.client.ExampleAddonClient;
import org.vmstudio.snowballs.core.client.SnowballLogic;
import org.vmstudio.snowballs.core.common.SnowballsNetworking;
import org.vmstudio.snowballs.core.common.VisorExample;
import org.vmstudio.snowballs.core.server.ExampleAddonServer;

import java.util.function.Supplier;

@Mod(VisorExample.MOD_ID)
public class ExampleMod {
    private static final String PROTOCOL_VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        SnowballsNetworking.GIVE_SNOWBALL_PACKET,
        () -> PROTOCOL_VERSION,
        PROTOCOL_VERSION::equals,
        PROTOCOL_VERSION::equals
    );

    public ExampleMod() {
        CHANNEL.registerMessage(0, GiveSnowballPacket.class,
            GiveSnowballPacket::encode,
            GiveSnowballPacket::decode,
            GiveSnowballPacket::handle);

        if (!ModLoader.get().isDedicatedServer()) {
            SnowballLogic.bridge = () -> {
                CHANNEL.sendToServer(new GiveSnowballPacket());
            };

            MinecraftForge.EVENT_BUS.addListener(this::onClientTick);
        }

        if(ModLoader.get().isDedicatedServer()){
            VisorAPI.registerAddon(
                    new ExampleAddonServer()
            );
        }else{
            VisorAPI.registerAddon(
                    new ExampleAddonClient()
            );
        }
    }

    private void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            SnowballLogic.tick();
        }
    }

    public static class GiveSnowballPacket {
        public GiveSnowballPacket() {}

        public static void encode(GiveSnowballPacket msg, FriendlyByteBuf buf) {}

        public static GiveSnowballPacket decode(FriendlyByteBuf buf) {
            return new GiveSnowballPacket();
        }

        public static void handle(GiveSnowballPacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                var player = ctx.get().getSender();
                if (player == null) return;

                ItemStack snowball = new ItemStack(Items.SNOWBALL, 1);

                if (player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty()) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, snowball);
                }
                else if (player.getItemInHand(InteractionHand.OFF_HAND).isEmpty()) {
                    player.setItemInHand(InteractionHand.OFF_HAND, snowball);
                }
                else {
                    player.getInventory().add(snowball);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
