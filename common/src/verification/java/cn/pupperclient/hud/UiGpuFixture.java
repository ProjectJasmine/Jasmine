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

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.pipeline.ShaderSource;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.BackendCreationException;
import com.mojang.renderpearl.api.device.GpuDebugOptions;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import com.mojang.renderpearl.api.textures.*;
import com.mojang.renderpearl.backend.opengl.GlBackend;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;
import net.minecraft.resources.Identifier;
import static org.lwjgl.sdl.SDLError.SDL_GetError;
import static org.lwjgl.sdl.SDLInit.*;
import static org.lwjgl.opengl.GL33C.*;

/** Native calls are confined to test-device setup, synchronization and timer queries. */
final class UiGpuFixture implements AutoCloseable {
    private final GlBackend backend = new GlBackend();
    UiGpuFixture() {
        if (!SDL_Init(SDL_INIT_VIDEO)) throw new IllegalStateException("SDL initialization failed: " + SDL_GetError());
        try {
            RenderSystem.initRenderThread();
            backend.loadLibrary();
            // RenderPearl owns the hidden utility window and its OpenGL context.
            var device = backend.createDevice("Jasmine Client GPU verification", 0,
                    new GpuDebugOptions(0, false, false, false, false, false));
            RenderSystem.initRenderer(device);
            RenderSystem.setFallbackPipelineCache(new PipelineCache(RenderSystem.getPipelineBuilder(), new ShaderSource() {
                @Override public String getShader(Identifier id, ShaderType type) { return shader(id, type); }
                @Override public CachedIncludeSource getInclude(Identifier id) {
                    throw new IllegalStateException("Unexpected shader include " + id);
                }
                @Override public void close() {}
            }));
        } catch (BackendCreationException failure) {
            backend.unloadLibrary();
            SDL_Quit();
            throw new IllegalStateException("Hidden GPU device creation failed", failure);
        }
        System.out.println("Blaze3D GPU: " + glGetString(GL_RENDERER) + ", " + glGetString(GL_VERSION));
    }
    private static String shader(Identifier id, ShaderType type) {
        if (id.getPath().equals("test_globals") && type == ShaderType.FRAGMENT) return """
                #version 330
                #extension GL_ARB_separate_shader_objects : require
                """ + readShader("/assets/minecraft/shaders/include/globals.glsl") + """
                layout(location = 0) out vec4 fragColor;
                void main() {
                    int column = int(gl_FragCoord.x);
                    if (column == 0) fragColor = vec4(vec3(CameraBlockPos), GlintAlpha);
                    else if (column == 1) fragColor = vec4(CameraOffset, GameTime);
                    else fragColor = vec4(ScreenSize, float(MenuBlurRadius), float(UseRgss));
                }
                """;
        if (id.getPath().equals("test_lightmap") && type == ShaderType.FRAGMENT) return """
                #version 330
                #extension GL_ARB_separate_shader_objects : require
                uniform sampler2D Base;
                uniform sampler2D Lightmap;
                layout(location = 0) in vec2 texCoord;
                layout(location = 0) out vec4 fragColor;
                void main() { fragColor = texture(Base, texCoord) * texture(Lightmap, texCoord); }
                """;
        String path = "/assets/" + id.getNamespace() + "/shaders/" + id.getPath() + (type == ShaderType.VERTEX ? ".vsh" : ".fsh");
        return readShader(path);
    }
    private static String readShader(String path) {
        try (InputStream source = UiGpuFixture.class.getResourceAsStream(path)) {
            if (source == null) throw new IllegalStateException("Missing shader " + path);
            return new String(source.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
    }
    static void finish() { RenderSystem.getDevice().createCommandEncoder().submit(); glFinish(); }
    @Override public void close() {
        try {
            finish();
            RenderSystem.shutdownRenderer();
        } finally {
            GL.setCapabilities(null);
            backend.unloadLibrary();
            SDL_Quit();
        }
    }
    static final class Target implements AutoCloseable {
        final int width, height;
        final GpuTexture texture;
        final GpuTextureView view;
        Target(int width, int height) {
            this(width, height, GpuFormat.RGBA8_UNORM);
        }
        Target(int width, int height, GpuFormat format) {
            this.width = width; this.height = height;
            texture = RenderSystem.getDevice().createTexture("UI verification scene",
                    GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC,
                    format, width, height, 1, 1);
            view = RenderSystem.getDevice().createTextureView(texture);
        }
        void clear(float r, float g, float b, float a) {
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(texture, new Vector4f(r, g, b, a));
        }
        byte[] read() {
            var device = RenderSystem.getDevice();
            byte[] bytes = new byte[width * height * texture.getFormat().blockSize()];
            try (var staging = device.createBuffer(() -> "UI verification readback",
                    GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ, bytes.length)) {
                device.createCommandEncoder().copyTextureToBuffer(texture, staging, 0, 0);
                finish();
                try (var mapped = staging.map(true, false)) {
                    mapped.data().get(bytes);
                }
            }
            return bytes;
        }
        int channel(byte[] bytes, int x, int y, int channel) { return bytes[(y * width + x) * 4 + channel] & 255; }
        void pixel(int x, int y, int r, int g, int b, int a, String message) {
            byte[] data = read(); int[] expected = {r, g, b, a};
            for (int c = 0; c < 4; c++) if (Math.abs(channel(data, x, y, c) - expected[c]) > 2)
                throw new AssertionError(message + ": channel " + c + ", expected " + expected[c] + ", got " + channel(data, x, y, c));
        }
        @Override public void close() { view.close(); texture.close(); }
    }
}
