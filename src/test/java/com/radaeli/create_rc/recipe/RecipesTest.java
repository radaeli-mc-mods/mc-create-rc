package com.radaeli.create_rc.recipe;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every item of the mod can be made in survival. */
final class RecipesTest {
    private static final Path RECIPES = Path.of("src/main/resources/data/create_rc/recipe");

    @Test
    void everyItemInTheCreativeTabHasARecipe() throws IOException {
        for (String id : List.of("remote_control_unit", "fpv_camera", "fpv_goggles", "basic_controller",
                "intermediate_controller", "advanced_controller", "copper_antenna", "brass_antenna", "dish_antenna",
                "ender_antenna", "gps_module", "label_gun")) {
            Path file = RECIPES.resolve(id + ".json");
            assertTrue(Files.exists(file), id + " has no recipe");
            assertTrue(Files.readString(file).contains("\"id\": \"create_rc:" + id + "\""), id + " is not the result");
        }
    }

    /** Aeronautics' Levitite blocks have no recipe and drop nothing: only the blend can be held in survival. */
    @Test
    void noRecipeAsksForALevititeBlock() throws IOException {
        try (Stream<Path> files = Files.list(RECIPES)) {
            for (Path file : files.toList()) {
                String json = Files.readString(file);
                assertFalse(json.contains("aeronautics:levitite\"") || json.contains("aeronautics:pearlescent_levitite\""),
                        file.getFileName() + " cannot be made in survival");
            }
        }
    }
}
