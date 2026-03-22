package org.vmstudio.snowballs.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.vmstudio.visor.api.VisorAPI;
import org.vmstudio.visor.api.client.player.VRLocalPlayer;
import org.vmstudio.visor.api.client.player.pose.PlayerPoseClient;
import org.vmstudio.visor.api.client.player.pose.PlayerPoseType;
import org.vmstudio.visor.api.common.HandType;

public class SnowballLogic {

    public interface NetworkBridge {
        void sendGiveSnowball();
        void sendThrowSnowball(boolean isMainHand, double hx, double hy, double hz, double vx, double vy, double vz);
        void sendTossSnowball(boolean isMainHand, double hx, double hy, double hz, double vx, double vy, double vz);
        void sendCatchSnowball(int entityId, boolean isMainHand);
    }

    public static NetworkBridge bridge;

    private static int gatherTicks = 0;
    private static int cooldownTicks = 0;

    private static Vec3 lastRelMain = null;
    private static Vec3 lastRelOff = null;

    private static int mainThrowCooldown = 0;
    private static int offThrowCooldown = 0;

    private static final double HANDS_MAX_DISTANCE = 0.4;
    private static final double MAX_REACH_DISTANCE = 2.5;
    private static final int REQUIRED_TICKS = 40;

    private static final double THROW_THRESHOLD = 0.35;
    private static final double TOSS_THRESHOLD = 0.15;

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused() || mc.screen != null) return;

        VRLocalPlayer vrPlayer = VisorAPI.client().getVRLocalPlayer();
        if (vrPlayer == null || !VisorAPI.clientState().playMode().canPlayVR()) return;

        PlayerPoseClient poseTick = vrPlayer.getPoseData(PlayerPoseType.TICK);
        PlayerPoseClient poseRel = vrPlayer.getPoseData(PlayerPoseType.RELATIVE);

        if (mainThrowCooldown > 0) mainThrowCooldown--;
        if (offThrowCooldown > 0) offThrowCooldown--;

        handleThrowing(mc, poseTick, poseRel, InteractionHand.MAIN_HAND, HandType.MAIN, true);
        handleThrowing(mc, poseTick, poseRel, InteractionHand.OFF_HAND, HandType.OFFHAND, false);

        handleCatching(mc, poseTick);

        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        boolean canGather = false;
        if (mc.player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty() ||
            mc.player.getItemInHand(InteractionHand.OFF_HAND).isEmpty()) {
            canGather = true;
        } else {
            for (ItemStack item : mc.player.getInventory().items) {
                if (item.isEmpty() || (item.getItem() == Items.SNOWBALL && item.getCount() < item.getMaxStackSize())) {
                    canGather = true;
                    break;
                }
            }
        }

        if (!canGather) {
            gatherTicks = 0;
            return;
        }

        Vec3 leftHandPos = jomlToVec3(poseTick.getOffhand().getPosition());
        Vec3 rightHandPos = jomlToVec3(poseTick.getMainHand().getPosition());

        if (leftHandPos.distanceTo(rightHandPos) > HANDS_MAX_DISTANCE) {
            gatherTicks = 0;
            return;
        }

        Vec3 midPoint = leftHandPos.add(rightHandPos).scale(0.5);

        if (midPoint.distanceTo(mc.player.getEyePosition()) > MAX_REACH_DISTANCE) {
            gatherTicks = 0;
            return;
        }

        AABB handBox = new AABB(
            midPoint.x - 0.05, midPoint.y - 0.05, midPoint.z - 0.05,
            midPoint.x + 0.05, midPoint.y + 0.05, midPoint.z + 0.05
        );

        boolean isTouchingSnow = false;

        int minX = Mth.floor(handBox.minX);
        int minY = Mth.floor(handBox.minY - 0.2);
        int minZ = Mth.floor(handBox.minZ);
        int maxX = Mth.floor(handBox.maxX);
        int maxY = Mth.floor(handBox.maxY);
        int maxZ = Mth.floor(handBox.maxZ);

        for (BlockPos pos : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            BlockState state = mc.level.getBlockState(pos);
            if (state.is(BlockTags.SNOW)) {
                VoxelShape shape = state.getShape(mc.level, pos);
                if (!shape.isEmpty()) {
                    AABB blockBox = shape.bounds().move(pos);

                    if (handBox.intersects(blockBox.inflate(0.05, 0.15, 0.05))) {
                        isTouchingSnow = true;
                        break;
                    }
                }
            }
        }

        if (isTouchingSnow) {
            gatherTicks++;

            if (gatherTicks % 5 == 0) {
                VisorAPI.client().getInputManager().triggerHapticPulse(HandType.MAIN, 100f, 0.1f, 0.05f);
                VisorAPI.client().getInputManager().triggerHapticPulse(HandType.OFFHAND, 100f, 0.1f, 0.05f);
                mc.player.playSound(SoundEvents.SNOW_STEP, 0.2f, 1.2f + (mc.level.random.nextFloat() * 0.2f));
            }

            mc.level.addParticle(ParticleTypes.ITEM_SNOWBALL,
                midPoint.x + (mc.level.random.nextDouble() - 0.5) * 0.3,
                midPoint.y + (mc.level.random.nextDouble() - 0.5) * 0.3,
                midPoint.z + (mc.level.random.nextDouble() - 0.5) * 0.3,
                0, 0.05, 0);

            mc.level.addParticle(ParticleTypes.SNOWFLAKE,
                midPoint.x + (mc.level.random.nextDouble() - 0.5) * 0.4,
                midPoint.y + (mc.level.random.nextDouble() - 0.5) * 0.4,
                midPoint.z + (mc.level.random.nextDouble() - 0.5) * 0.4,
                0, 0.02, 0);

            if (gatherTicks >= REQUIRED_TICKS) {
                VisorAPI.client().getInputManager().triggerHapticPulse(HandType.MAIN, 300f, 1.0f, 0.2f);
                VisorAPI.client().getInputManager().triggerHapticPulse(HandType.OFFHAND, 300f, 1.0f, 0.2f);
                mc.player.playSound(SoundEvents.SNOW_BREAK, 1.0f, 1.0f);

                for (int i = 0; i < 15; i++) {
                    mc.level.addParticle(ParticleTypes.CLOUD,
                        midPoint.x + (mc.level.random.nextDouble() - 0.5) * 0.4,
                        midPoint.y + (mc.level.random.nextDouble() - 0.5) * 0.4,
                        midPoint.z + (mc.level.random.nextDouble() - 0.5) * 0.4,
                        0, 0.05, 0);
                }

                if (bridge != null) {
                    bridge.sendGiveSnowball();
                }

                gatherTicks = 0;
                cooldownTicks = 20;
            }
        } else {
            gatherTicks = 0;
        }
    }

    private static void handleThrowing(Minecraft mc, PlayerPoseClient poseTick, PlayerPoseClient poseRel, InteractionHand hand, HandType handType, boolean isMain) {
        if (!mc.player.getItemInHand(hand).is(Items.SNOWBALL)) {
            if (isMain) {
                lastRelMain = jomlToVec3(poseRel.getMainHand().getPosition());
            } else {
                lastRelOff = jomlToVec3(poseRel.getOffhand().getPosition());
            }
            return;
        }

        if (isMain && mainThrowCooldown > 0) return;
        if (!isMain && offThrowCooldown > 0) return;

        Vec3 currentRel = jomlToVec3(isMain ? poseRel.getMainHand().getPosition() : poseRel.getOffhand().getPosition());
        Vec3 lastRel = isMain ? lastRelMain : lastRelOff;

        if (lastRel == null) {
            if (isMain) lastRelMain = currentRel;
            else lastRelOff = currentRel;
            return;
        }

        Vec3 deltaRel = currentRel.subtract(lastRel);

        if (isMain) lastRelMain = currentRel;
        else lastRelOff = currentRel;

        Vector3f jomlDelta = new Vector3f((float)deltaRel.x, (float)deltaRel.y, (float)deltaRel.z);
        Vector3f worldOrientedDelta = poseTick.convertPositionFrom(PlayerPoseType.RELATIVE, jomlDelta)
            .add(poseTick.getOrigin().mul(-1, new Vector3f()));

        Vec3 finalVelocity = new Vec3(worldOrientedDelta.x(), worldOrientedDelta.y(), worldOrientedDelta.z());
        double speed = finalVelocity.length();

        if (speed < TOSS_THRESHOLD) return;

        Vec3 lookVec = mc.player.getLookAngle();
        Vec3 vel2d = new Vec3(finalVelocity.x, 0, finalVelocity.z);
        double forwardMotion = 1.0;

        if (vel2d.lengthSqr() > 0.0001) {
            Vec3 look2d = new Vec3(lookVec.x, 0, lookVec.z).normalize();
            forwardMotion = vel2d.normalize().dot(look2d);
        }
        if (finalVelocity.y > 0 && forwardMotion < -0.1) {
            return;
        }
        if (finalVelocity.y < -0.05 && speed < THROW_THRESHOLD) {
            return;
        }

        boolean isThrow = false;
        boolean isToss = false;

        if (speed >= THROW_THRESHOLD && forwardMotion > 0.2) {
            isThrow = true;
            if (finalVelocity.y < -0.1) {
                finalVelocity = new Vec3(finalVelocity.x, finalVelocity.y * 0.3, finalVelocity.z).normalize().scale(speed);
            }
        }
        else if (speed >= TOSS_THRESHOLD && finalVelocity.y > (speed * 0.5)) {
            isToss = true;
        }

        Vec3 worldPos = jomlToVec3(isMain ? poseTick.getMainHand().getPosition() : poseTick.getOffhand().getPosition());

        if (isThrow) {
            VisorAPI.client().getInputManager().triggerHapticPulse(handType, 200f, 0.8f, 0.1f);
            mc.player.playSound(SoundEvents.SNOWBALL_THROW, 1.0f, 0.4f / (mc.level.random.nextFloat() * 0.4f + 0.8f));

            if (bridge != null) bridge.sendThrowSnowball(isMain, worldPos.x, worldPos.y, worldPos.z, finalVelocity.x, finalVelocity.y, finalVelocity.z);
            if (isMain) mainThrowCooldown = 15; else offThrowCooldown = 15;

        } else if (isToss) {
            VisorAPI.client().getInputManager().triggerHapticPulse(handType, 100f, 0.2f, 0.05f);
            mc.player.playSound(SoundEvents.SNOWBALL_THROW, 0.3f, 1.5f);

            if (bridge != null) bridge.sendTossSnowball(isMain, worldPos.x, worldPos.y, worldPos.z, finalVelocity.x, finalVelocity.y, finalVelocity.z);
            if (isMain) mainThrowCooldown = 15; else offThrowCooldown = 15;
        }
    }

    private static void handleCatching(Minecraft mc, PlayerPoseClient poseTick) {
        AABB catchBox = mc.player.getBoundingBox().inflate(3.0);
        Vec3 mainPos = jomlToVec3(poseTick.getMainHand().getPosition());
        Vec3 offPos = jomlToVec3(poseTick.getOffhand().getPosition());

        for (ItemEntity item : mc.level.getEntitiesOfClass(ItemEntity.class, catchBox)) {
            if (item.getItem().is(Items.SNOWBALL) && item.tickCount > 10) {

                boolean mainEmpty = mc.player.getItemInHand(InteractionHand.MAIN_HAND).isEmpty();
                boolean offEmpty = mc.player.getItemInHand(InteractionHand.OFF_HAND).isEmpty();

                double distMain = mainPos.distanceTo(item.position());
                double distOff = offPos.distanceTo(item.position());

                double pullRange = 0.8;
                double catchRange = 0.25;

                boolean canCatchMain = mainEmpty && distMain < pullRange;
                boolean canCatchOff = offEmpty && distOff < pullRange;

                boolean targetMain = canCatchMain && (!canCatchOff || distMain <= distOff);
                boolean targetOff = canCatchOff && (!canCatchMain || distOff < distMain);

                if (targetMain) {
                    if (distMain < catchRange) {
                        performCatch(item, true, HandType.MAIN);
                    } else {
                        Vec3 motion = mainPos.subtract(item.position()).normalize().scale(0.3);
                        item.setDeltaMovement(motion);
                        item.setNoGravity(true);
                    }
                } else if (targetOff) {
                    if (distOff < catchRange) {
                        performCatch(item, false, HandType.OFFHAND);
                    } else {
                        Vec3 motion = offPos.subtract(item.position()).normalize().scale(0.3);
                        item.setDeltaMovement(motion);
                        item.setNoGravity(true);
                    }
                } else {
                    if (item.isNoGravity()) {
                        item.setNoGravity(false);
                    }
                }
            }
        }
    }

    private static void performCatch(ItemEntity item, boolean isMain, HandType handType) {
        VisorAPI.client().getInputManager().triggerHapticPulse(handType, 200f, 0.8f, 0.15f);
        Minecraft.getInstance().player.playSound(SoundEvents.ITEM_PICKUP, 0.8f, 2.0f);

        if (bridge != null) bridge.sendCatchSnowball(item.getId(), isMain);
        if (isMain) mainThrowCooldown = 5; else offThrowCooldown = 5;

        item.discard();
    }

    private static Vec3 jomlToVec3(Vector3fc vec) {
        return new Vec3(vec.x(), vec.y(), vec.z());
    }
}
