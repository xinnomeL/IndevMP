package coop;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/** Keeps reflection and tick patches on one ABI while running each build's own code. */
final class NativeProjection extends Remapper {
    private final NativeTickBridge.Loader loader;
    private final Map<String, String> classes = new HashMap<>();
    private final Map<String, String> originalClasses = new HashMap<>();
    private final Map<String, Map<String, String>> fields = new HashMap<>();
    private final Map<String, Map<String, String>> methods = new HashMap<>();
    private final Map<String, ClassReader> hierarchy = new HashMap<>();
    private final Map<String, Set<String>> declaredFields = new HashMap<>();

    NativeProjection(NativeTickBridge.Loader loader, BuildProfile build) throws IOException {
        this.loader = loader;
        InputStream resource = NativeProjection.class.getResourceAsStream("/native-mappings/" + build.id + ".tsv");
        if (resource == null) throw new IOException("Missing native mapping for " + build.id);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(resource, StandardCharsets.UTF_8))) {
            for (String line; (line = reader.readLine()) != null;) {
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] columns = line.split("\t");
                switch (columns[0]) {
                    case "CLASS":
                        classes.put(columns[1], columns[2]);
                        originalClasses.put(columns[2], columns[1]);
                        break;
                    case "FIELD":
                    case "METHOD":
                        Map<String, Map<String, String>> members = columns[0].equals("FIELD") ? fields : methods;
                        members.computeIfAbsent(columns[1], ignored -> new HashMap<>())
                            .put(columns[3] + " " + columns[2], columns[4]);
                        break;
                    default:
                        throw new IOException("Invalid native mapping entry: " + columns[0]);
                }
            }
        }
    }

    String originalClass(String projected) {
        String original = originalClasses.get(projected);
        return original == null && !classes.containsKey(projected) ? projected : original;
    }

    byte[] project(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        hierarchy.put(reader.getClassName(), reader);
        ClassWriter writer = new ClassWriter(reader, 0);
        reader.accept(new ClassRemapper(writer, this), 0);
        return writer.toByteArray();
    }

    @Override
    public String map(String internalName) {
        return classes.getOrDefault(internalName, internalName);
    }

    @Override
    public String mapFieldName(String owner, String name, String descriptor) {
        String mapped = inherited(fields, owner, name + " " + descriptor);
        return mapped == null ? name : mapped;
    }

    @Override
    public String mapMethodName(String owner, String name, String descriptor) {
        if (name.startsWith("<")) return name;
        String mapped = inherited(methods, owner, name + " " + descriptor);
        return mapped == null ? name : mapped;
    }

    private String inherited(Map<String, Map<String, String>> members, String owner, String key) {
        if (owner == null || owner.startsWith("java/")) return null;
        Map<String, String> own = members.get(owner);
        if (own != null && own.containsKey(key)) return own.get(key);
        ClassReader reader = hierarchy.computeIfAbsent(owner, this::readClass);
        if (reader == null) return null;
        if (members == fields && declaredFields.computeIfAbsent(owner, ignored -> fieldsOf(reader)).contains(key)) {
            return null;
        }
        String parent = inherited(members, reader.getSuperName(), key);
        if (parent != null) return parent;
        for (String implemented : reader.getInterfaces()) {
            String inherited = inherited(members, implemented, key);
            if (inherited != null) return inherited;
        }
        return null;
    }

    private Set<String> fieldsOf(ClassReader reader) {
        Set<String> names = new HashSet<>();
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                names.add(name + " " + descriptor);
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return names;
    }

    private ClassReader readClass(String name) {
        URL resource = loader.findResource(name + ".class");
        if (resource == null) return null;
        try (InputStream input = resource.openStream()) {
            return new ClassReader(input);
        } catch (IOException exception) {
            throw new IllegalStateException("Reading native class " + name, exception);
        }
    }
}
