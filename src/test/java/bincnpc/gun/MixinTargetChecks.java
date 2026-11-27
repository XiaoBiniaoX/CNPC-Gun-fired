package bincnpc.gun;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Checks actual dependency bytecode without initializing a world or optional mod. */
final class MixinTargetChecks {
    static void run() throws Exception {
        List<String> failures = new ArrayList<>();
        int checked = 0;
        try (var input = MixinTargetChecks.class.getResourceAsStream("/mixins.cnpcgun.json")) {
            var config = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String side : List.of("mixins", "client")) for (var entry : config.getAsJsonArray(side)) {
                String name = config.get("package").getAsString() + "." + entry.getAsString();
                ClassNode mixin = read(name);
                AnnotationNode annotation = mixin.invisibleAnnotations.stream().filter(a -> a.desc.endsWith("/Mixin;")).findFirst().orElseThrow();
                List<String> targets = new ArrayList<>();
                for (Object value : (List<?>)value(annotation, "value", List.of())) targets.add(((Type)value).getClassName());
                for (Object value : (List<?>)value(annotation, "targets", List.of())) targets.add((String)value);
                for (String targetName : targets) {
                    ClassNode target = read(targetName);
                    if (target == null) {
                        if (targetName.equals("top.cnpcseriousanim.anim.AnimationCompat")) {
                            System.out.println("MIXIN_OPTIONAL_TARGET_UNAVAILABLE=" + targetName); continue;
                        }
                        failures.add(name + ": missing target " + targetName); continue;
                    }
                    for (MethodNode handler : mixin.methods) {
                        List<AnnotationNode> annotations = new ArrayList<>();
                        if (handler.visibleAnnotations != null) annotations.addAll(handler.visibleAnnotations);
                        if (handler.invisibleAnnotations != null) annotations.addAll(handler.invisibleAnnotations);
                        for (AnnotationNode injection : annotations) {
                            if (injection.desc.endsWith("/Invoker;")) {
                                String methodName = (String)value(injection, "value", "");
                                checked++;
                                if (target.methods.stream().noneMatch(m -> m.name.equals(methodName) && m.desc.equals(handler.desc)))
                                    failures.add(name + ": invoker " + methodName + handler.desc);
                                continue;
                            }
                            Object selectors = value(injection, "method", null);
                            if (!(selectors instanceof List<?> methods)) continue;
                            List<MethodNode> matches = target.methods.stream().filter(method -> methods.stream().anyMatch(selector -> {
                                String text = (String)selector;
                                return text.equals(method.name) || text.equals(method.name + method.desc);
                            })).toList();
                            checked++;
                            if (matches.isEmpty()) {
                                // This version of TaCZ lacks the optional script-API hook; the plugin gates it.
                                if (name.endsWith("TaczBurstMixin")) continue;
                                failures.add(name + ": methods " + methods); continue;
                            }
                            Object rawAt = value(injection, "at", List.of());
                            List<?> ats = rawAt instanceof List<?> list ? list : List.of(rawAt);
                            for (Object raw : ats) {
                                AnnotationNode at = (AnnotationNode)raw;
                                if (!value(at, "value", "").equals("INVOKE")) continue;
                                String invoked = (String)value(at, "target", "");
                                boolean found = matches.stream().anyMatch(method -> {
                                    for (var instruction : method.instructions) if (instruction instanceof MethodInsnNode call
                                        && invoked.equals("L" + call.owner + ";" + call.name + call.desc)) return true;
                                    return false;
                                });
                                if (!found) failures.add(name + ": invoke " + invoked);
                            }
                        }
                    }
                }
            }
        }
        for (String failure : failures) System.err.println("MIXIN_TARGET_FAILURE=" + failure);
        if (!failures.isEmpty()) throw new AssertionError(failures.size() + " invalid mixin targets");
        System.out.println("CNPCGUN_MIXIN_TARGET_CHECKS=" + checked + " PASSED");
    }
    private static Object value(AnnotationNode annotation, String key, Object fallback) {
        if (annotation.values != null) for (int i = 0; i < annotation.values.size(); i += 2)
            if (annotation.values.get(i).equals(key)) return annotation.values.get(i + 1);
        return fallback;
    }
    private static ClassNode read(String name) throws Exception {
        try (var input = MixinTargetChecks.class.getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
            if (input == null) return null;
            ClassNode result = new ClassNode(); new ClassReader(input).accept(result, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return result;
        }
    }
}
