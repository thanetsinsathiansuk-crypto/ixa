package dev.ixa.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public class LanceExtensions implements IClientItemExtensions {
    public static final LanceExtensions INSTANCE = new LanceExtensions();
    private LanceRenderer renderer;

    private static final HumanoidModel.ArmPose THRUST = HumanoidModel.ArmPose.create("IXA_THRUST", false,
            (model, entity, arm) -> {
                float s = entity.attackAnim;
                float x = -0.35F;
                if (s > 0) x = s < 0.25F ? -0.35F + s * 3.6F : 0.55F - (float) Math.sin((s - 0.25F) / 0.75F * Math.PI) * 1.4F - (s - 0.25F) * 1.2F;
                (arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm).xRot = x;
            });

    @Override
    public BlockEntityWithoutLevelRenderer getCustomRenderer() {
        if (renderer == null) renderer = new LanceRenderer();
        return renderer;
    }

    @Override
    public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        return THRUST;
    }

    @Override
    public boolean applyForgeHandTransform(PoseStack ps, LocalPlayer player, HumanoidArm arm, ItemStack stack,
                                           float partial, float equip, float swing) {
        int side = arm == HumanoidArm.RIGHT ? 1 : -1;
        float thrust = (float) Math.sin(Math.sqrt(swing) * Math.PI);
        ps.translate(side * 0.56F, -0.52F - equip * 0.6F, -0.72F);
        ps.translate(-side * 0.22F * thrust, 0.12F * thrust, -0.85F * thrust);
        return true;
    }
}
