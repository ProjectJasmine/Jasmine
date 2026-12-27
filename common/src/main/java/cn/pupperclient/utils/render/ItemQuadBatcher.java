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

package cn.pupperclient.utils.render;

import java.util.List;
import java.util.function.Function;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.architectury.platform.Platform;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;

/** Keeps quad order and material boundaries while acquiring each consecutive buffer only once. */
public final class ItemQuadBatcher {
    private static final boolean SODIUM_PRESENT = Platform.isModLoaded("sodium");

    private ItemQuadBatcher() { }

    public static void submit(ItemFeatureRenderer.Submit submit, QuadInstance instance,
                              Function<RenderType, VertexConsumer> buffers) {
        instance.setLightCoords(submit.lightCoords());
        instance.setOverlayCoords(submit.overlayCoords());
        List<BakedQuad> quads = submit.quads();
        PoseStack.Pose pose = submit.pose();
        int[] tints = submit.tintLayers();
        boolean glint = submit.foilType() == FoilType.STANDARD;
        for (int start = 0; start < quads.size();) {
            RenderType type = renderType(quads.get(start), glint);
            int end = start + 1;
            if (type.canConsolidateConsecutiveGeometry()) {
                while (end < quads.size() && renderType(quads.get(end), glint) == type) end++;
            }
            VertexConsumer consumer = buffers.apply(type);
            boolean written = SODIUM_PRESENT && end - start > 1
                    && SodiumItemVertexBatch.write(consumer, pose, quads, start, end, tints, instance);
            if (!written) {
                for (int index = start; index < end; index++) {
                    BakedQuad quad = quads.get(index);
                    instance.setColor(tint(tints, quad.materialInfo()));
                    consumer.putBakedQuad(pose, quad, instance);
                }
            }
            start = end;
        }
    }

    private static RenderType renderType(BakedQuad quad, boolean glint) {
        BakedQuad.MaterialInfo material = quad.materialInfo();
        return glint ? material.itemGlintRenderType() : material.itemRenderType();
    }

    static int tint(int[] tints, BakedQuad.MaterialInfo material) {
        int index = material.tintIndex();
        return material.isTinted() && index >= 0 && index < tints.length ? tints[index] : -1;
    }
}
