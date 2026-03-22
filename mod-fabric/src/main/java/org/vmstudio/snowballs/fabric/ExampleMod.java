package org.vmstudio.snowballs.fabric;

import io.netty.buffer.Unpooled;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.vmstudio.visor.api.ModLoader;
import org.vmstudio.visor.api.VisorAPI;
import org.vmstudio.snowballs.core.client.ExampleAddonClient;
import org.vmstudio.snowballs.core.client.SnowballLogic;
import org.vmstudio.snowballs.core.common.SnowballsNetworking;
import org.vmstudio.snowballs.core.server.ExampleAddonServer;

public class ExampleMod implements ModInitializer {
    @Override
    public void onInitialize() {

        ServerPlayNetworking.registerGlobalReceiver(SnowballsNetworking.GIVE_SNOWBALL_PACKET, (server, player, handler, buf, responseSender) -> {
            server.execute(() -> {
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
        });

        if(ModLoader.get().isDedicatedServer()){
            VisorAPI.registerAddon(
                    new ExampleAddonServer()
            );
        }else{
            VisorAPI.registerAddon(
                    new ExampleAddonClient()
            );

            SnowballLogic.bridge = () -> {
                FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                ClientPlayNetworking.send(SnowballsNetworking.GIVE_SNOWBALL_PACKET, buf);
            };

            ClientTickEvents.END_CLIENT_TICK.register(client -> SnowballLogic.tick());
        }
    }
}
