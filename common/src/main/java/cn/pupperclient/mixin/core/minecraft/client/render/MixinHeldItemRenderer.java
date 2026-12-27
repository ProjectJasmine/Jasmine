/*
 * Copyright (C) 2024-2026 Jasmine Client contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package cn.pupperclient.mixin.core.minecraft.client.render;

import net.minecraft.client.renderer.SubmitNodeCollector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import cn.pupperclient.management.mod.impl.player.OldAnimationsMod;
import cn.pupperclient.management.mod.impl.render.CustomHandMod;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class MixinHeldItemRenderer {
    @Unique
    private static final String pupper$ARM_TRANSFORM = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;"
            + "applyItemArmTransform(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/entity/HumanoidArm;F)V";

    @Shadow
    protected abstract void applyItemArmAttackTransform(PoseStack matrices, HumanoidArm arm, float swingProgress);

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V", ordinal = 1))
    private void renderFirstPersonItem(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float frameInterp, float xRot, InteractionHand hand, float attack, ItemStack item, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords, CallbackInfo ci) {
        OldAnimationsMod mod = OldAnimationsMod.getInstance();

        if (item.getItem() instanceof BowItem && mod.isEnabled() && mod.isOldBow()) {
            poseStack.translate(0f, 0.05f, 0.04f);
            poseStack.scale(0.93f, 1f, 1f);
        } else if (item.getItem() instanceof FishingRodItem && mod.isEnabled() && mod.isOldRod()) {
            poseStack.translate(0.08f, -0.027f, -0.33f);
            poseStack.scale(0.93f, 1f, 1f);
        }
    }

    @Inject(method = "submitArmWithItem", at = @At("HEAD"))
    private void applyCustomHand(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float frameInterp, float xRot, InteractionHand hand, float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords, CallbackInfo ci) {
        CustomHandMod mod = CustomHandMod.getInstance();

        if(mod.isEnabled()) {
            poseStack.translate(mod.getX(), mod.getY(), mod.getZ());
            poseStack.scale(mod.getScale(), mod.getScale(), mod.getScale());
        }
    }

    @Inject(method = "submitArmWithItem", at = {
            @At(value = "INVOKE", target = pupper$ARM_TRANSFORM, ordinal = 2, shift = At.Shift.AFTER),
            @At(value = "INVOKE", target = pupper$ARM_TRANSFORM, ordinal = 3, shift = At.Shift.AFTER),
            @At(value = "INVOKE", target = pupper$ARM_TRANSFORM, ordinal = 4, shift = At.Shift.AFTER)
    }, require = 3)
    private void applyOldSwingOffset(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, float frameInterp, float xRot, InteractionHand hand, float attack, ItemStack itemStack, float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector submitNodeCollector, int lightCoords, CallbackInfo ci) {
        if (OldAnimationsMod.getInstance().isEnabled() && OldAnimationsMod.getInstance().isOldBreaking()) {
            HumanoidArm mainArm = player.avatarRenderState.mainArm;
            HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? mainArm : mainArm.getOpposite();
            applyItemArmAttackTransform(poseStack, arm, attack);
        }
    }
}
