package org.vmstudio.snowballs.fabric;

import io.netty.buffer.Unpooled;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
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

        ServerPlayNetworking.registerGlobalReceiver(SnowballsNetworking.THROW_SNOWBALL_PACKET, (server, player, handler, buf, responseSender) -> {
            boolean isMainHand = buf.readBoolean();
            double hx = buf.readDouble(), hy = buf.readDouble(), hz = buf.readDouble();
            double vx = buf.readDouble(), vy = buf.readDouble(), vz = buf.readDouble();

            server.execute(() -> {
                InteractionHand hand = isMainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                ItemStack stack = player.getItemInHand(hand);

                if (stack.is(Items.SNOWBALL)) {
                    stack.shrink(1);

                    Snowball snowballEntity = new Snowball(player.level(), player);
                    snowballEntity.setItem(new ItemStack(Items.SNOWBALL));

                    Vec3 dir = new Vec3(vx, vy, vz).normalize();
                    double offset = 0.2;
                    snowballEntity.setPos(hx + dir.x * offset, hy + dir.y * offset, hz + dir.z * offset);

                    float speedStr = (float) new Vec3(vx, vy, vz).length() * 3.5F;
                    snowballEntity.shoot(dir.x, dir.y, dir.z, speedStr, 1.0F);

                    player.level().addFreshEntity(snowballEntity);
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS,
                        0.5F, 0.4F / (player.level().getRandom().nextFloat() * 0.4F + 0.8F));
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(SnowballsNetworking.TOSS_SNOWBALL_PACKET, (server, player, handler, buf, responseSender) -> {
            boolean isMainHand = buf.readBoolean();
            double hx = buf.readDouble(), hy = buf.readDouble(), hz = buf.readDouble();
            double vx = buf.readDouble(), vy = buf.readDouble(), vz = buf.readDouble();

            server.execute(() -> {
                InteractionHand hand = isMainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                ItemStack stack = player.getItemInHand(hand);

                if (stack.is(Items.SNOWBALL)) {
                    stack.shrink(1);

                    ItemEntity item = new ItemEntity(player.level(), hx, hy + 0.1, hz, new ItemStack(Items.SNOWBALL, 1));

                    item.setDeltaMovement(vx * 0.4, Math.max(vy * 1.2, 0.4), vz * 0.4);
                    item.setPickUpDelay(40);

                    player.level().addFreshEntity(item);
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(SnowballsNetworking.CATCH_SNOWBALL_PACKET, (server, player, handler, buf, responseSender) -> {
            int entityId = buf.readInt();
            boolean isMainHand = buf.readBoolean();

            server.execute(() -> {
                Entity entity = player.level().getEntity(entityId);

                if (entity instanceof ItemEntity itemEntity && itemEntity.getItem().is(Items.SNOWBALL)) {
                    InteractionHand hand = isMainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;

                    if (player.getItemInHand(hand).isEmpty()) {
                        player.setItemInHand(hand, itemEntity.getItem().copy());
                    } else {
                        player.getInventory().add(itemEntity.getItem().copy());
                    }

                    itemEntity.discard();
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

            SnowballLogic.bridge = new SnowballLogic.NetworkBridge() {

                @Override
                public void sendGiveSnowball() {
                    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                    ClientPlayNetworking.send(SnowballsNetworking.GIVE_SNOWBALL_PACKET, buf);
                }

                @Override
                public void sendThrowSnowball(boolean isMainHand, double hx, double hy, double hz, double vx, double vy, double vz) {
                    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                    buf.writeBoolean(isMainHand);
                    buf.writeDouble(hx);
                    buf.writeDouble(hy);
                    buf.writeDouble(hz);
                    buf.writeDouble(vx);
                    buf.writeDouble(vy);
                    buf.writeDouble(vz);

                    ClientPlayNetworking.send(SnowballsNetworking.THROW_SNOWBALL_PACKET, buf);
                }

                @Override
                public void sendTossSnowball(boolean isMainHand, double hx, double hy, double hz, double vx, double vy, double vz) {
                    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                    buf.writeBoolean(isMainHand);
                    buf.writeDouble(hx);
                    buf.writeDouble(hy);
                    buf.writeDouble(hz);
                    buf.writeDouble(vx);
                    buf.writeDouble(vy);
                    buf.writeDouble(vz);

                    ClientPlayNetworking.send(SnowballsNetworking.TOSS_SNOWBALL_PACKET, buf);
                }
                @Override
                public void sendCatchSnowball(int entityId, boolean isMainHand) {
                    FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
                    buf.writeInt(entityId);
                    buf.writeBoolean(isMainHand);
                    ClientPlayNetworking.send(SnowballsNetworking.CATCH_SNOWBALL_PACKET, buf);
                }
            };

            ClientTickEvents.END_CLIENT_TICK.register(client -> SnowballLogic.tick());
        }
    }
}
