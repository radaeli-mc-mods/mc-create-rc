package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import com.simibubi.create.content.kinetics.crafter.RecipeGridHandler;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** Every item of the mod has a recipe the game loads, made of things that exist. */
@PrefixGameTestTemplate(false)
public final class RecipeTests {
    private static final List<String> CRAFTED = List.of("remote_control_unit", "fpv_camera", "fpv_goggles",
            "basic_controller", "intermediate_controller", "advanced_controller", "copper_antenna", "dish_antenna",
            "ender_antenna", "gps_module", "label_gun");

    private RecipeTests() {
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = "empty", batch = "recipes")
    public static void everyItemCanBeCrafted(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (String id : CRAFTED) {
            ShapedRecipe recipe = (ShapedRecipe) find(level, id).value();
            List<ItemStack> grid = new ArrayList<>();
            for (Ingredient ingredient : recipe.getIngredients()) {
                helper.assertTrue(ingredient.isEmpty() || ingredient.getItems().length > 0, id + " asks for nothing");
                grid.add(ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.getItems()[0].copy());
            }
            ItemStack result;
            if (recipe instanceof MechanicalCraftingRecipe) {
                result = RecipeGridHandler.tryToApplyRecipe(level, crafters(level, recipe, grid));
            } else {
                CraftingInput input = CraftingInput.of(recipe.getWidth(), recipe.getHeight(), grid);
                helper.assertTrue(recipe.matches(input, level), id + " does not match its own grid");
                result = recipe.assemble(input, level.registryAccess());
            }
            helper.assertTrue(result != null && result.is(item(id)), id + " gives " + result);
        }
        SequencedAssemblyRecipe brass = (SequencedAssemblyRecipe) find(level, "brass_antenna").value();
        helper.assertTrue(brass.getResultItem(level.registryAccess()).is(item("brass_antenna")), "the brass antenna's result");
        helper.succeed();
    }

    /** What Mechanical Crafters hold for this grid; their rows count upwards. */
    private static RecipeGridHandler.GroupedItems crafters(ServerLevel level, ShapedRecipe recipe, List<ItemStack> grid) {
        ListTag items = new ListTag();
        for (int i = 0; i < grid.size(); i++) {
            CompoundTag entry = new CompoundTag();
            entry.putInt("x", i % recipe.getWidth());
            entry.putInt("y", recipe.getHeight() - 1 - i / recipe.getWidth());
            entry.put("item", grid.get(i).saveOptional(level.registryAccess()));
            items.add(entry);
        }
        CompoundTag tag = new CompoundTag();
        tag.put("Grid", items);
        RecipeGridHandler.GroupedItems grouped = RecipeGridHandler.GroupedItems.read(tag, level.registryAccess());
        grouped.calcStats();
        return grouped;
    }

    private static RecipeHolder<?> find(ServerLevel level, String id) {
        return level.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, id))
                .orElseThrow(() -> new IllegalStateException("recipe " + id + " is not loaded"));
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, id));
    }
}
