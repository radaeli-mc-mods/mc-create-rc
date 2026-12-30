package com.radaeli.create_rc.integration;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The optional mods are on the compile classpath of the main source set, so nothing but the build stops a mandatory
 * class from referencing one by accident, which would crash the game without that mod. This test reads the compiled
 * classes: a reference to an optional mod's package may only appear inside that integration's own package.
 */
final class OptionalIsolationTest {
    private static final String OWN = "com/radaeli/create_rc/";

    /** Optional package (as written in class files) and the only package of ours allowed to reference it. */
    private static final Map<String, String> ALLOWED = Map.of(
            "com/getitemfromblock/create_tweaked_controllers/", OWN + "integration/tweaked/",
            "top/theillusivec4/curios/", OWN + "integration/curios/",
            "dev/ftb/mods/", OWN + "integration/ftbchunks/",
            "dev/architectury/", OWN + "integration/ftbchunks/",
            "punchy/api/", OWN + "integration/punchy/");

    @Test
    void onlyIntegrationPackagesReferenceOptionalMods() throws IOException {
        List<Path> roots = mainClassDirectories();
        List<String> leaks = new ArrayList<>();
        int checked = 0;
        for (Path root : roots) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(path -> path.toString().endsWith(".class")).toList()) {
                    String name = root.relativize(file).toString().replace(File.separatorChar, '/');
                    String bytes = new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1);
                    checked++;
                    ALLOWED.forEach((optional, owner) -> {
                        if (bytes.contains(optional) && !name.startsWith(owner)) {
                            leaks.add(name + " -> " + optional);
                        }
                    });
                }
            }
        }
        assertTrue(checked > 50, "the main classes were not found in " + roots);
        assertTrue(leaks.isEmpty(), "optional mods referenced outside their integration package: " + leaks);
    }

    @Test
    void eachIntegrationIsCompiled() {
        List<Path> roots = mainClassDirectories();
        for (String expected : List.of("integration/tweaked/client/TweakedClientMode.class",
                "integration/curios/CuriosGoggles.class", "integration/ftbchunks/FtbChunksClaims.class",
                "integration/punchy/PunchyHands.class",
                "mixin/TweakedControllerServerHandlerMixin.class")) {
            assertTrue(roots.stream().anyMatch(root -> Files.isRegularFile(root.resolve(OWN + expected))), expected);
        }
    }

    private static List<Path> mainClassDirectories() {
        String property = System.getProperty("createRc.mainClasses");
        assertTrue(property != null && !property.isBlank(), "createRc.mainClasses is set by build.gradle");
        return Stream.of(property.split(File.pathSeparator)).map(Path::of).filter(Files::isDirectory).toList();
    }
}
