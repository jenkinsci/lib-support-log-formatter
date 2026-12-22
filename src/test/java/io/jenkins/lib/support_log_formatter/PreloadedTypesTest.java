package io.jenkins.lib.support_log_formatter;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasItem;

import java.io.IOException;
import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

/**
 * Checks {@link SupportLogFormatter#PRELOADED_TYPES} against the types the compiled classes refer to,
 * since a type missing from it could be resolved lazily, on a thread where that might deadlock.
 */
class PreloadedTypesTest {

    @Test
    void preloadedTypesCoverEverythingLinked() throws Exception {
        Set<String> linked = new TreeSet<>();
        for (Path classFile : classFiles()) {
            linked.addAll(referencedTypes(classFile));
        }
        linked.removeAll(Arrays.asList(SupportLogFormatter.PRELOADED_TYPES));
        linked.removeIf(type -> type.startsWith("edu.umd.cs.findbugs.annotations.")); // not retained at runtime
        assertThat("types to add to PRELOADED_TYPES", linked, empty());
        assertThat(Arrays.asList(SupportLogFormatter.PRELOADED_TYPES), hasItem(SupportLogFormatter.class.getName()));
    }

    @Test
    void noInvokedynamic() throws Exception {
        List<String> sites = new ArrayList<>();
        for (Path classFile : classFiles()) {
            try (InputStream in = Files.newInputStream(classFile)) {
                new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitInvokeDynamicInsn(String n, String d, Handle bsm, Object... args) {
                                sites.add(classFile.getFileName() + "." + name + " calls " + n);
                            }
                        };
                    }
                }, 0);
            }
        }
        assertThat("lambdas and string concatenation would be linked lazily", sites, empty());
    }

    private static List<Path> classFiles() throws URISyntaxException, IOException {
        Path dir = Paths.get(SupportLogFormatter.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .resolve(SupportLogFormatter.class.getPackageName().replace('.', '/'));
        List<Path> result = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "SupportLogFormatter*.class")) {
            stream.forEach(result::add);
        }
        return result;
    }

    /** Binary names of all classes referenced from a class file: ASM reports each one to a {@link Remapper}. */
    private static Set<String> referencedTypes(Path classFile) throws IOException {
        Set<String> types = new TreeSet<>();
        Remapper collector = new Remapper(Opcodes.ASM9) {
            @Override
            public String map(String internalName) {
                types.add(internalName.replace('/', '.'));
                return internalName;
            }
        };
        try (InputStream in = Files.newInputStream(classFile)) {
            // The ClassWriter delegate just ensures that method bodies are visited.
            new ClassReader(in).accept(new ClassRemapper(new ClassWriter(0), collector), 0);
        }
        return types;
    }
}
