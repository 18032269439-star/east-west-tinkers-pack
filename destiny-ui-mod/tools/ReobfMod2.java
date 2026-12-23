import org.objectweb.asm.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/**
 * Reobfuscates a mod jar from Mojmap (official) to SRG names, like ForgeGradle's reobf.
 * Builds the mapping by joining Mojang's official mappings (obf -> official)
 * with Forge's TSRG (obf -> SRG) on (obfClass, obfName, obfDesc).
 */
public class ReobfMod2 {
    // official class internal -> official->srg member map: "name+desc" -> srgName (methods), "name" -> srgName (fields)
    static Map<String, Map<String, String>> methodMap = new HashMap<>();
    static Map<String, Map<String, String>> fieldMap = new HashMap<>();
    static Map<String, String> superMap = new HashMap<>();
    static Map<String, List<String>> interfaceMap = new HashMap<>();

    public static void main(String[] args) throws Exception {
        String mojangMappings = args[0];
        String tsrg = args[1];
        String mojmapJar = args[2]; // for hierarchy only
        String inMod = args[3];
        String outMod = args[4];
        // optional: extra jars for hierarchy (dependencies like spore, epca)
        String[] extraJars = args.length > 5 ? args[5].split(",") : new String[0];

        System.out.println("Building mapping...");
        buildMapping(mojangMappings, tsrg, mojmapJar, inMod, extraJars);
        int m = methodMap.values().stream().mapToInt(Map::size).sum();
        int f = fieldMap.values().stream().mapToInt(Map::size).sum();
        System.out.println("methods: " + m + ", fields: " + f);

        System.out.println("Remapping mod...");
        remapMod(inMod, outMod);
        System.out.println("wrote " + outMod);
    }

    // key: obfClass + "." + obfName + obfDesc -> official name
    static Map<String, String> obfToOfficial = new HashMap<>();

    static String toObfDesc(String officialDesc, Map<String, String> officialToObf) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < officialDesc.length()) {
            char c = officialDesc.charAt(i);
            if (c == 'L') {
                int e = officialDesc.indexOf(';', i);
                String cls = officialDesc.substring(i + 1, e);
                sb.append('L').append(officialToObf.getOrDefault(cls, cls)).append(';');
                i = e + 1;
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    static void buildMapping(String mojangFile, String tsrgFile, String mojmapJar, String inMod, String[] extraJars) throws Exception {
        // Pass 1: Mojang mappings -> obf class map, and obf member -> official name
        Map<String, String> officialToObfClass = new HashMap<>();
        Map<String, String> obfToOfficialClass = new HashMap<>();
        List<String> lines = Files.readAllLines(Path.of(mojangFile));
        for (String raw : lines) {
            if (raw.isEmpty() || raw.charAt(0) == '#') continue;
            if (raw.charAt(0) != ' ') {
                int arrow = raw.indexOf(" -> ");
                String official = raw.substring(0, arrow).replace('.', '/');
                String obf = raw.substring(arrow + 4, raw.length() - 1).replace('.', '/');
                officialToObfClass.put(official, obf);
                obfToOfficialClass.put(obf, official);
            }
        }
        // Pass 2: obf members -> official names
        String curObf = null;
        for (String raw : lines) {
            if (raw.isEmpty() || raw.charAt(0) == '#') continue;
            if (raw.charAt(0) != ' ') {
                int arrow = raw.indexOf(" -> ");
                curObf = raw.substring(arrow + 4, raw.length() - 1).replace('.', '/');
            } else if (curObf != null) {
                String t = raw.trim();
                int arrow = t.indexOf(" -> ");
                if (arrow < 0) continue;
                String obfName = t.substring(arrow + 4);
                String left = t.substring(0, arrow).trim().replaceFirst("^\\d+:\\d+:", "");
                if (left.contains("(")) {
                    int paren = left.indexOf('(');
                    int space = left.lastIndexOf(' ', paren);
                    if (space < 0) continue;
                    String name = left.substring(space + 1, paren);
                    if (name.equals("<init>") || name.equals("<clinit>")) continue;
                    String params = left.substring(paren + 1, left.lastIndexOf(')'));
                    String ret = left.substring(0, space);
                    StringBuilder officialDesc = new StringBuilder("(");
                    if (!params.isEmpty()) {
                        for (String p : params.split(",")) officialDesc.append(toOfficialDesc(p.trim()));
                    }
                    officialDesc.append(')').append(toOfficialDesc(ret.trim()));
                    String obfDesc = toObfDesc(officialDesc.toString(), officialToObfClass);
                    obfToOfficial.put(curObf + "." + obfName + obfDesc, name);
                } else {
                    int space = left.lastIndexOf(' ');
                    if (space < 0) continue;
                    String name = left.substring(space + 1);
                    obfToOfficial.put(curObf + "." + obfName, name);
                }
            }
        }
        System.out.println("obf->official members: " + obfToOfficial.size());

        // Parse TSRG: obf -> SRG, join with obf->official to get official -> SRG
        List<String> tsrgLines = Files.readAllLines(Path.of(tsrgFile));
        String tsrgObfClass = null;
        String tsrgOfficialClass = null;
        int joined = 0;
        for (String raw : tsrgLines) {
            if (raw.startsWith("tsrg2")) continue;
            if (raw.isEmpty()) continue;
            if (raw.charAt(0) != '\t' && raw.charAt(0) != ' ') {
                String[] parts = raw.split(" ");
                if (parts.length < 2) continue;
                tsrgObfClass = parts[0];
                tsrgOfficialClass = obfToOfficialClass.get(tsrgObfClass);
            } else if (tsrgObfClass != null && tsrgOfficialClass != null) {
                String t = raw.trim();
                String[] parts = t.split(" ");
                if (parts.length < 3) continue;
                String obfName = parts[0];
                String srgName = parts[2];
                // parts[1] is obfDesc for methods, or absent for fields
                if (parts[1].startsWith("(")) {
                    String obfDesc = parts[1];
                    String officialName = obfToOfficial.get(tsrgObfClass + "." + obfName + obfDesc);
                    if (officialName != null) {
                        // convert obfDesc to official desc for the key
                        String officialDesc = toOfficialDescFromObf(obfDesc, obfToOfficialClass);
                        methodMap.computeIfAbsent(tsrgOfficialClass, k -> new HashMap<>())
                                .put(officialName + officialDesc, srgName);
                        joined++;
                    }
                } else {
                    // field: parts = obfName, srgName, id (no desc)
                    String fieldSrgName = parts[1];
                    String officialName = obfToOfficial.get(tsrgObfClass + "." + obfName);
                    if (officialName != null) {
                        fieldMap.computeIfAbsent(tsrgOfficialClass, k -> new HashMap<>())
                                .put(officialName, fieldSrgName);
                        joined++;
                    }
                }
            }
        }
        System.out.println("joined official->srg: " + joined);

        // hierarchy from mojmap jar AND the mod jar (for walking up through mod classes)
        // plus dependency jars (spore, epca, etc.) so we can walk through their classes too
        List<String> hierarchyJars = new ArrayList<>();
        hierarchyJars.add(mojmapJar);
        hierarchyJars.add(inMod);
        hierarchyJars.addAll(Arrays.asList(extraJars));
        for (String jar : hierarchyJars) {
            try (ZipFile zf = new ZipFile(jar)) {
                var en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e.getName().endsWith(".class")) {
                        try {
                            byte[] b = zf.getInputStream(e).readAllBytes();
                            ClassReader cr = new ClassReader(b);
                            superMap.put(cr.getClassName(), cr.getSuperName());
                            String[] ifs = cr.getInterfaces();
                            if (ifs != null && ifs.length > 0) {
                                interfaceMap.put(cr.getClassName(), Arrays.asList(ifs));
                            }
                        } catch (Exception ignored) {}
                    }
                }
            }
        }
    }

    static String toOfficialDesc(String type) {
        int dims = 0;
        while (type.endsWith("[]")) { dims++; type = type.substring(0, type.length() - 2); }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < dims; i++) sb.append('[');
        switch (type) {
            case "void": sb.append('V'); break;
            case "boolean": sb.append('Z'); break;
            case "byte": sb.append('B'); break;
            case "char": sb.append('C'); break;
            case "short": sb.append('S'); break;
            case "int": sb.append('I'); break;
            case "float": sb.append('F'); break;
            case "long": sb.append('J'); break;
            case "double": sb.append('D'); break;
            default: sb.append('L').append(type.replace('.', '/')).append(';');
        }
        return sb.toString();
    }

    static String toOfficialDescFromObf(String obfDesc, Map<String, String> obfToOfficialClass) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < obfDesc.length()) {
            char c = obfDesc.charAt(i);
            if (c == 'L') {
                int e = obfDesc.indexOf(';', i);
                String cls = obfDesc.substring(i + 1, e);
                sb.append('L').append(obfToOfficialClass.getOrDefault(cls, cls)).append(';');
                i = e + 1;
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    static void remapMod(String inMod, String outMod) throws Exception {
        try (ZipFile zf = new ZipFile(inMod);
             java.util.jar.JarOutputStream out = new java.util.jar.JarOutputStream(Files.newOutputStream(Path.of(outMod)))) {
            var en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                byte[] data = zf.getInputStream(e).readAllBytes();
                if (e.getName().endsWith(".class")) {
                    ClassReader cr = new ClassReader(data);
                    ClassWriter cw = new ClassWriter(cr, 0);
                    cr.accept(new ClassVisitor(Opcodes.ASM9, cw) {
                        String thisClass;
                        public void visit(int v, int acc, String n, String s, String sup, String[] ifs) {
                            thisClass = n;
                            super.visit(v, acc, n, s, sup, ifs);
                        }
                        // remap a method DECLARATION if it overrides a Minecraft method
                        String mapDecl(String n, String d) {
                            if (n.equals("<init>") || n.equals("<clinit>")) return n;
                            // walk up hierarchy including interfaces; remap when hitting a Minecraft class
                            Set<String> visited = new HashSet<>();
                            Deque<String> queue = new ArrayDeque<>();
                            String sup0 = superMap.get(thisClass);
                            if (sup0 != null) queue.add(sup0);
                            List<String> ifs0 = interfaceMap.get(thisClass);
                            if (ifs0 != null) queue.addAll(ifs0);
                            while (!queue.isEmpty()) {
                                String c = queue.poll();
                                if (c == null || !visited.add(c)) continue;
                                if (c.startsWith("net/minecraft/")) {
                                    Map<String, String> mm = methodMap.get(c);
                                    if (mm != null) {
                                        String r = mm.get(n + d);
                                        if (r != null) return r;
                                    }
                                }
                                String sup = superMap.get(c);
                                if (sup != null) queue.add(sup);
                                List<String> ifs = interfaceMap.get(c);
                                if (ifs != null) queue.addAll(ifs);
                            }
                            return n;
                        }
                        String mapMethod(String own, String n, String d) {
                            if (n.equals("<init>") || n.equals("<clinit>")) return n;
                            // walk up hierarchy including interfaces; remap when hitting a Minecraft class
                            Set<String> visited = new HashSet<>();
                            Deque<String> queue = new ArrayDeque<>();
                            queue.add(own);
                            while (!queue.isEmpty()) {
                                String c = queue.poll();
                                if (c == null || !visited.add(c)) continue;
                                if (c.startsWith("net/minecraft/")) {
                                    Map<String, String> mm = methodMap.get(c);
                                    if (mm != null) {
                                        String r = mm.get(n + d);
                                        if (r != null) return r;
                                    }
                                }
                                // enqueue superclass
                                String sup = superMap.get(c);
                                if (sup != null) queue.add(sup);
                                // enqueue interfaces
                                List<String> ifs = interfaceMap.get(c);
                                if (ifs != null) queue.addAll(ifs);
                            }
                            return n;
                        }
                        String mapField(String own, String n) {
                            Set<String> visited = new HashSet<>();
                            Deque<String> queue = new ArrayDeque<>();
                            queue.add(own);
                            while (!queue.isEmpty()) {
                                String c = queue.poll();
                                if (c == null || !visited.add(c)) continue;
                                if (c.startsWith("net/minecraft/")) {
                                    Map<String, String> fm = fieldMap.get(c);
                                    if (fm != null) {
                                        String r = fm.get(n);
                                        if (r != null) return r;
                                    }
                                }
                                String sup = superMap.get(c);
                                if (sup != null) queue.add(sup);
                                List<String> ifs = interfaceMap.get(c);
                                if (ifs != null) queue.addAll(ifs);
                            }
                            return n;
                        }
                        public MethodVisitor visitMethod(int acc, String n, String d, String s, String[] ex) {
                            // remap declaration if overriding a Minecraft method (only for mod's own classes)
                            String newName = n;
                            if (thisClass.startsWith("com/destinyui/")) {
                                newName = mapDecl(n, d);
                            }
                            MethodVisitor mv = super.visitMethod(acc, newName, d, s, ex);
                            final String declName = newName;
                            return new MethodVisitor(Opcodes.ASM9, mv) {
                                public void visitMethodInsn(int op, String o, String n2, String d2, boolean itf) {
                                    super.visitMethodInsn(op, o, mapMethod(o, n2, d2), d2, itf);
                                }
                                public void visitFieldInsn(int op, String o, String n2, String d2) {
                                    super.visitFieldInsn(op, o, mapField(o, n2), d2);
                                }
                            };
                        }
                    }, 0);
                    data = cw.toByteArray();
                }
                out.putNextEntry(new ZipEntry(e.getName()));
                out.write(data);
                out.closeEntry();
            }
        }
    }
}
