package org.vmstudio.snowballs.forge;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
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
    private static final String PROTOCOL_VERSION = "2";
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
        CHANNEL.registerMessage(1, ThrowSnowballPacket.class,
            ThrowSnowballPacket::encode,
            ThrowSnowballPacket::decode,
            ThrowSnowballPacket::handle);

        if (!ModLoader.get().isDedicatedServer()) {
            SnowballLogic.bridge = new SnowballLogic.NetworkBridge() {
                @Override
                public void sendGiveSnowball() {
                    CHANNEL.sendToServer(new GiveSnowballPacket());
                }

                @Override
                public void sendThrowSnowball(boolean isMainHand, double hx, double hy, double hz, double vx, double vy, double vz) {
                    CHANNEL.sendToServer(new ThrowSnowballPacket(isMainHand, hx, hy, hz, vx, vy, vz));
                }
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

    public static class ThrowSnowballPacket {
        private final boolean isMainHand;
        private final double hx, hy, hz, vx, vy, vz;

        public ThrowSnowballPacket(boolean isMainHand, double hx, double hy, double hz, double vx, double vy, double vz) {
            this.isMainHand = isMainHand;
            this.hx = hx; this.hy = hy; this.hz = hz;
            this.vx = vx; this.vy = vy; this.vz = vz;
        }

        public static void encode(ThrowSnowballPacket msg, FriendlyByteBuf buf) {
            buf.writeBoolean(msg.isMainHand);
            buf.writeDouble(msg.hx); buf.writeDouble(msg.hy); buf.writeDouble(msg.hz);
            buf.writeDouble(msg.vx); buf.writeDouble(msg.vy); buf.writeDouble(msg.vz);
        }

        public static ThrowSnowballPacket decode(FriendlyByteBuf buf) {
            return new ThrowSnowballPacket(
                buf.readBoolean(),
                buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readDouble(), buf.readDouble()
            );
        }

        public static void handle(ThrowSnowballPacket msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                var player = ctx.get().getSender();
                if (player == null) return;

                InteractionHand hand = msg.isMainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
                ItemStack stack = player.getItemInHand(hand);

                if (stack.is(Items.SNOWBALL)) {
                    if (!player.isCreative()) {
                        stack.shrink(1);
                    }

                    Snowball snowballEntity = new Snowball(player.level(), player);
                    snowballEntity.setItem(new ItemStack(Items.SNOWBALL));

                    Vec3 dir = new Vec3(msg.vx, msg.vy, msg.vz).normalize();
                    double offset = 0.2;
                    snowballEntity.setPos(msg.hx + dir.x * offset, msg.hy + dir.y * offset, msg.hz + dir.z * offset);

                    float speedStr = (float) new Vec3(msg.vx, msg.vy, msg.vz).length() * 3.5F;
                    snowballEntity.shoot(dir.x, dir.y, dir.z, speedStr, 1.0F);

                    player.level().addFreshEntity(snowballEntity);
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.5F, 0.4F / (player.level().getRandom().nextFloat() * 0.4F + 0.8F));
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
