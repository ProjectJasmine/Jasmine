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

package cn.pupperclient.hud;

import cn.pupperclient.utils.render.StartupRenderUniforms;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.backend.opengl.GlBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.minecraft.client.renderer.GlobalSettingsUniform;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.system.MemoryStack;
import static org.lwjgl.opengl.GL33C.*;

/** Reads the production startup uniform back from a real hidden OpenGL device. */
public final class StartupGpuChecks {
    private static int checks;

    public static void main(String[] args) {
        try (var fixture = new UiGpuFixture()) {
            require(RenderSystem.tryGetDevice() != null, "Unable to initialize the render device");
            require(glGetString(GL_VERSION) != null, "Unable to create hidden OpenGL context");
            try (var uniform = new GlobalSettingsUniform(); var otherUniform = new GlobalSettingsUniform()) {
                require(RenderSystem.getGlobalSettingsUniform() == null, "Globals unexpectedly initialized before startup hook");
                StartupRenderUniforms.initialize(uniform, 854, 480, 0.75, 4);
                GpuBuffer buffer = RenderSystem.getGlobalSettingsUniform();
                require(buffer != null && !buffer.isClosed(), "Startup initializer did not publish a live buffer");
                verifyContents(buffer, 854, 480, 0.75F, 0, 4, 0);
                StartupRenderUniforms.initialize(otherUniform, 1920, 1080, 0.1, 0);
                require(RenderSystem.getGlobalSettingsUniform() == buffer, "Startup hook replaced an already published uniform");
                verifyContents(buffer, 854, 480, 0.75F, 0, 4, 0);

                uniform.update(1920, 1080, 0.5, 6000L, 0f, 2, Vec3.ZERO, true);
                require(RenderSystem.getGlobalSettingsUniform() == buffer, "First frame replaced renderer-owned buffer");
                verifyContents(buffer, 1920, 1080, 0.5F, 0.25F, 2, 1);
                RenderSystem.setGlobalSettingsUniform(null);
                StartupRenderUniforms.initialize(uniform, 0, -1, 1, 0);
                require(RenderSystem.getGlobalSettingsUniform() == buffer, "Reset did not reuse renderer-owned buffer");
                verifyContents(buffer, 1, 1, 1, 0, 0, 0);
                require(glGetError() == GL_NO_ERROR, "OpenGL error after Globals initialization");
            } finally { RenderSystem.setGlobalSettingsUniform(null); }
            System.out.println("Startup GPU checks passed: " + checks + " assertions; GPU contents, existing state, first-frame update and reset.");
        }
    }

    private static void verifyContents(GpuBuffer buffer, int width, int height, float glint, float time, int blur, int rgss) {
        UiGpuFixture.finish();
        try (var stack = MemoryStack.stackPush()) {
            ByteBuffer contents = stack.malloc(GlobalSettingsUniform.UBO_SIZE).order(ByteOrder.nativeOrder());
            glBindBuffer(GL_UNIFORM_BUFFER, ((GlBuffer) buffer).handle());
            glGetBufferSubData(GL_UNIFORM_BUFFER, 0, contents);
            glBindBuffer(GL_UNIFORM_BUFFER, 0);
            require(contents.getInt(0) == 0 && contents.getInt(4) == 0 && contents.getInt(8) == 0, "Invalid initial camera block position");
            require(contents.getFloat(16) == 0 && contents.getFloat(20) == 0 && contents.getFloat(24) == 0, "Invalid initial camera offset");
            require(contents.getFloat(32) == width && contents.getFloat(36) == height, "Invalid framebuffer size");
            require(contents.getFloat(12) == glint && contents.getFloat(28) == time, "Invalid glint or game time");
            require(contents.getInt(40) == blur && contents.getInt(44) == rgss, "Invalid blur or texture filtering settings");
        }
    }

    private static void require(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
}
