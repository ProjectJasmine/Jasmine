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

package cn.pupperclient.platform;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;
import java.util.regex.Pattern;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** Detects cross-loader annotation format regressions without launching Minecraft. */
public final class MixinCompatibilityChecks {
    private static final String REDIRECT = "Lorg/spongepowered/asm/mixin/injection/Redirect;";
    private static final String MIXIN_API = "org/spongepowered/asm/mixin/injection/Redirect.class";
    private static final String FACTORY = "com/llamalad7/mixinextras/wrapper/factory/FactoryRedirectWrapperMixinTransformer.class";
    private static final String HUD = "net/minecraft/client/gui/Hud";
    private static final String HUD_GRAPHICS = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;";
    private static final String HUD_EXTRACT = "(" + HUD_GRAPHICS + ")V";
    private static final String CALLBACK = "Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;";

    private MixinCompatibilityChecks() { }

    public static void main(String[] arguments) throws Exception {
        Map<String, String> options = new HashMap<>();
        require(arguments.length == 10, "Expected classes, fixture and three dependency classpaths");
        for (int i = 0; i < arguments.length; i += 2) options.put(arguments[i], arguments[i + 1]);
        List<Path> compile = manifest(options, "compile");
        try (URLClassLoader api = loader(compile, false)) {
            require(returnType(api, "at").equals("org.spongepowered.asm.mixin.injection.At"),
                "Common Redirect.at must compile as a single annotation, not an array");
            require(returnType(api, "slice").equals("org.spongepowered.asm.mixin.injection.Slice"),
                "Common Redirect.slice must compile as a single annotation, not an array");
        }

        List<byte[]> classes = new ArrayList<>();
        for (Path directory : paths(options.get("--classes"))) {
            try (var files = Files.walk(directory.resolve("cn/pupperclient/mixin"))) {
                for (Path file : files.filter(p -> p.toString().endsWith(".class")).toList()) {
                    classes.add(Files.readAllBytes(file));
                }
            }
        }
        int redirects = 0;
        for (byte[] bytes : classes) redirects += checkScalarAnnotations(bytes, false);
        require(redirects >= 3, "Production redirect scan was incomplete");
        checkSharedHudMixin(classes);
        Path fixture = paths(options.get("--fixture")).stream()
            .map(p -> p.resolve("cn/pupperclient/platform/MixinAnnotationFixture.class"))
            .filter(Files::isRegularFile).findFirst().orElseThrow();
        byte[] probe = Files.readAllBytes(fixture);
        require(checkScalarAnnotations(probe, true) == 1, "Fixture must test both at and slice");
        classes.add(probe);

        for (String platform : List.of("fabric", "neoforge")) {
            List<Path> runtimeClasspath = manifest(options, platform);
            checkHudAnchor(runtimeClasspath, platform);
            try (URLClassLoader runtime = loader(runtimeClasspath, true)) {
                String at = returnType(runtime, "at");
                String slice = returnType(runtime, "slice");
                require(Set.of("org.spongepowered.asm.mixin.injection.At", "[Lorg.spongepowered.asm.mixin.injection.At;").contains(at),
                    "Unexpected " + platform + " Redirect.at API: " + at);
                require(Set.of("org.spongepowered.asm.mixin.injection.Slice", "[Lorg.spongepowered.asm.mixin.injection.Slice;").contains(slice),
                    "Unexpected " + platform + " Redirect.slice API: " + slice);
                for (byte[] bytes : classes) checkRuntime(runtime, bytes);
            }
        }
        System.out.println("Common Mixin compatibility passed: " + redirects
            + " production redirects, scalar at/slice, shared HUD extraction hooks accepted by Fabric and NeoForge runtimes.");
    }

    private static void checkSharedHudMixin(List<byte[]> classes) {
        String render = "cn/pupperclient/mixin/core/minecraft/client/render/";
        Map<String, Map<String, Boolean>> hooksByMixin = Map.of(
            render + "MixinInGameHud", Map.of("extractEffects", false, "extractSelectedItemName", true),
            render + "PupperInGameHud", Map.of("extractItemHotbar", true),
            render + "PupperScoreboard", Map.of("extractScoreboardSidebar", true));
        Set<String> checkedMixins = new LinkedHashSet<>();
        for (byte[] bytes : classes) {
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            var hooks = hooksByMixin.get(node.name);
            if (hooks == null) continue;
            Set<String> checkedHooks = new LinkedHashSet<>();
            for (var method : node.methods) {
                if (method.visibleAnnotations == null) continue;
                for (AnnotationNode annotation : method.visibleAnnotations) {
                    if (!annotation.desc.equals("Lorg/spongepowered/asm/mixin/injection/Inject;")) continue;
                    Object target = value(annotation, "method");
                    if (!(target instanceof List<?> names) || names.size() != 1 || !(names.getFirst() instanceof String hook)
                        || !hooks.containsKey(hook) || !checkedHooks.add(hook)) {
                        throw new AssertionError("Unexpected or duplicate HUD hook: " + target);
                    }
                    // In particular, the item-name hook must support NeoForge's height-aware overload.
                    String arguments = hook.equals("extractEffects") ? HUD_GRAPHICS : "";
                    require(method.desc.equals("(" + arguments + CALLBACK + ")V"), "Invalid HUD callback for " + hook);
                    require(hooks.get(hook) == Boolean.TRUE.equals(value(annotation, "cancellable")), "Wrong cancellation for " + hook);
                    Object points = value(annotation, "at");
                    if (!(points instanceof List<?> at) || at.size() != 1 || !(at.getFirst() instanceof AnnotationNode point)) {
                        throw new AssertionError("Unexpected HUD injection points for " + hook);
                    }
                    require("HEAD".equals(value(point, "value")), "HUD hook changed its extraction order: " + hook);
                    require(Integer.valueOf(1).equals(value(annotation, "require")), "HUD hook may silently stop working: " + hook);
                }
            }
            require(checkedHooks.equals(hooks.keySet()), "Incomplete HUD hook verification for " + node.name);
            checkedMixins.add(node.name);
        }
        require(checkedMixins.equals(hooksByMixin.keySet()), "Not all shared HUD mixins were checked");
    }

    private static void checkHudAnchor(List<Path> runtime, String platform) throws Exception {
        Path minecraft = findJar(runtime, HUD + ".class");
        require(minecraft != null, "Missing " + platform + " Minecraft HUD class");
        ClassNode hud = new ClassNode();
        try (JarFile jar = new JarFile(minecraft.toFile()); var stream = jar.getInputStream(jar.getJarEntry(HUD + ".class"))) {
            new ClassReader(stream).accept(hud, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        for (String hook : List.of("extractEffects", "extractItemHotbar", "extractScoreboardSidebar")) {
            require(hud.methods.stream().anyMatch(m -> m.name.equals(hook) && m.desc.equals(HUD_EXTRACT)),
                platform + " removed or changed its HUD hook: " + hook);
        }
        var itemNames = hud.methods.stream().filter(m -> m.name.equals("extractSelectedItemName")).toList();
        require(!itemNames.isEmpty() && itemNames.stream().allMatch(m -> m.desc.equals(HUD_EXTRACT)
                || m.desc.equals("(" + HUD_GRAPHICS + "I)V")), platform + " changed its item-name extraction overloads");
        boolean fabric = platform.equals("fabric");
        String dispatcher = fabric ? "extractRenderState" : "registerVanillaLayers";
        String dispatcherDescriptor = fabric ? HUD_EXTRACT : "()V";
        List<String> order = new ArrayList<>();
        var method = hud.methods.stream().filter(m -> m.name.equals(dispatcher) && m.desc.equals(dispatcherDescriptor))
            .findFirst().orElseThrow(() -> new AssertionError("Missing " + platform + " HUD dispatcher: " + dispatcher));
        for (var instruction : method.instructions) {
            if (instruction instanceof MethodInsnNode call && call.owner.equals(HUD)) order.add(call.name);
            if (instruction instanceof InvokeDynamicInsnNode dynamic) {
                for (Object argument : dynamic.bsmArgs) {
                    if (argument instanceof Handle handle && handle.getOwner().equals(HUD)) order.add(handle.getName());
                }
            }
        }
        String decorations = fabric ? "extractHotbarAndDecorations" : "maybeExtractSpectatorTooltip";
        require(order.indexOf(decorations) >= 0 && order.indexOf("extractEffects") == order.indexOf(decorations) + 1,
            platform + " no longer extracts effects immediately after hotbar decorations");
        require(order.indexOf("extractScoreboardSidebar") > order.indexOf("extractEffects"),
            platform + " no longer extracts the scoreboard after effects");
        String hotbar = fabric ? decorations : "extractHotbar";
        var hotbarMethod = hud.methods.stream().filter(m -> m.name.equals(hotbar) && m.desc.equals(HUD_EXTRACT))
            .findFirst().orElseThrow(() -> new AssertionError("Missing " + platform + " hotbar dispatcher: " + hotbar));
        boolean callsItemHotbar = false;
        for (var instruction : hotbarMethod.instructions) {
            if (instruction instanceof MethodInsnNode call && call.owner.equals(HUD) && call.name.equals("extractItemHotbar")
                && call.desc.equals(HUD_EXTRACT)) callsItemHotbar = true;
        }
        require(order.contains(hotbar) && callsItemHotbar, platform + " does not extract items from its hotbar dispatcher");
    }

    private static int checkScalarAnnotations(byte[] bytes, boolean fixture) {
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        int found = 0;
        for (var method : node.methods) {
            if (method.visibleAnnotations == null) continue;
            for (AnnotationNode annotation : method.visibleAnnotations) {
                if (!REDIRECT.equals(annotation.desc)) continue;
                found++;
                require(value(annotation, "at") instanceof AnnotationNode,
                    node.name + "." + method.name + " compiled Redirect.at as an array");
                Object slice = value(annotation, "slice");
                require(slice == null || slice instanceof AnnotationNode,
                    node.name + "." + method.name + " compiled Redirect.slice as an array");
                require(!fixture || slice != null, "Fixture lost its explicit slice");
            }
        }
        return found;
    }

    private static Object value(AnnotationNode node, String name) {
        if (node.values == null) return null;
        for (int i = 0; i < node.values.size(); i += 2) {
            if (name.equals(node.values.get(i))) return node.values.get(i + 1);
        }
        return null;
    }

    private static void checkRuntime(ClassLoader loader, byte[] bytes) throws Exception {
        Class<?> nodeType = loader.loadClass("org.objectweb.asm.tree.ClassNode");
        Class<?> readerType = loader.loadClass("org.objectweb.asm.ClassReader");
        Class<?> visitorType = loader.loadClass("org.objectweb.asm.ClassVisitor");
        Class<?> annotationType = loader.loadClass("org.objectweb.asm.tree.AnnotationNode");
        Object node = nodeType.getConstructor().newInstance();
        Object reader = readerType.getConstructor(byte[].class).newInstance((Object) bytes);
        readerType.getMethod("accept", visitorType, int.class).invoke(reader, node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        Class<?> annotations = loader.loadClass("org.spongepowered.asm.util.Annotations");
        var readList = annotations.getMethod("getValue", annotationType, String.class, boolean.class);
        for (Object method : (List<?>) nodeType.getField("methods").get(node)) {
            Object visible = method.getClass().getField("visibleAnnotations").get(method);
            if (visible == null) continue;
            for (Object annotation : (List<?>) visible) {
                if (!REDIRECT.equals(annotationType.getField("desc").get(annotation))) continue;
                require(((List<?>) readList.invoke(null, annotation, "at", true)).size() == 1,
                    "Loader could not read the compiled scalar at annotation");
                Object slice = readList.invoke(null, annotation, "slice", true);
                require(slice instanceof List<?>, "Loader could not read the compiled scalar slice annotation");
            }
        }
        Class<?> factory = loader.loadClass(FACTORY.substring(0, FACTORY.length() - 6).replace('/', '.'));
        Class<?> mixinInfo = loader.loadClass("org.spongepowered.asm.mixin.extensibility.IMixinInfo");
        factory.getMethod("transform", mixinInfo, nodeType).invoke(factory.getConstructor().newInstance(), null, node);
    }

    private static String returnType(ClassLoader loader, String property) throws Exception {
        return loader.loadClass("org.spongepowered.asm.mixin.injection.Redirect").getMethod(property).getReturnType().getName();
    }

    private static List<Path> paths(String classpath) {
        require(classpath != null && !classpath.isBlank(), "Missing dependency classpath");
        return Pattern.compile(Pattern.quote(File.pathSeparator)).splitAsStream(classpath).map(Path::of).toList();
    }

    private static List<Path> manifest(Map<String, String> options, String name) throws Exception {
        String file = options.get("--" + name + "-file");
        require(file != null, "Missing " + name + " classpath manifest");
        return paths(Files.readString(Path.of(file), StandardCharsets.UTF_8).trim());
    }

    private static URLClassLoader loader(List<Path> classpath, boolean extras) throws Exception {
        LinkedHashSet<Path> jars = new LinkedHashSet<>();
        Path mixin = findJar(classpath, MIXIN_API);
        require(mixin != null, "Missing actual Mixin API JAR");
        jars.add(mixin);
        for (String name : List.of("asm", "asm-tree", "asm-commons", "asm-util", "asm-analysis", "guava")) {
            for (Path file : classpath) {
                if (Files.isRegularFile(file) && file.getFileName().toString().startsWith(name + "-")) jars.add(file);
            }
        }
        if (extras) {
            Path factory = findJar(classpath, FACTORY);
            if (factory == null) {
                for (Path file : classpath) {
                    if (!Files.isRegularFile(file) || !file.toString().endsWith(".jar")) continue;
                    try (JarFile jar = new JarFile(file.toFile())) {
                        var entries = jar.entries();
                        while (entries.hasMoreElements()) {
                            var entry = entries.nextElement();
                            if (!entry.getName().endsWith(".jar") || !entry.getName().contains("mixinextras")) continue;
                            Path extracted = Files.createTempFile("pupper-mixinextras-", ".jar");
                            extracted.toFile().deleteOnExit();
                            try (var stream = jar.getInputStream(entry)) {
                                Files.copy(stream, extracted, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                            }
                            if (findJar(List.of(extracted), FACTORY) != null) factory = extracted;
                        }
                    }
                }
            }
            require(factory != null, "Missing actual loader MixinExtras factory transformer");
            jars.add(factory);
        }
        URL[] urls = new URL[jars.size()];
        int index = 0;
        for (Path jar : jars) urls[index++] = jar.toUri().toURL();
        return new URLClassLoader(urls, ClassLoader.getPlatformClassLoader());
    }

    private static Path findJar(List<Path> files, String entry) throws Exception {
        for (Path file : files) {
            if (!Files.isRegularFile(file) || !file.toString().endsWith(".jar")) continue;
            try (JarFile jar = new JarFile(file.toFile())) {
                if (jar.getJarEntry(entry) != null) return file;
            }
        }
        return null;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
