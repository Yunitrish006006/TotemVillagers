package dev.totem.villagers.woodcutter;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class WoodcuttingDataTest {
    private static final Path ROOT = Path.of("src/main/resources/data/totem/recipe/woodcutting");

    @Test
    void recipesStayIndependentAndHaveUnambiguousMaterialCosts() throws IOException {
        Set<String> conversions = new HashSet<>();
        try (var files = Files.list(ROOT)) {
            for (var path : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                var recipe = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
                assertEquals("totem:woodcutting", recipe.get("type").getAsString(), path.toString());
                String input = recipe.get("ingredient").getAsString();
                var result = recipe.getAsJsonObject("result");
                String output = result.get("id").getAsString();
                assertTrue(conversions.add(input + " -> " + output), path.toString());
                assertNotEquals(input, output);
                assertTrue(recipe.get("count").getAsInt() > 0 && recipe.get("count").getAsInt() <= 64);
                assertTrue(result.get("count").getAsInt() > 0 && result.get("count").getAsInt() <= 64);
            }
        }
        assertTrue(conversions.contains("#minecraft:planks -> minecraft:stick"));
        assertTrue(conversions.contains("#minecraft:oak_logs -> minecraft:oak_planks"));
        assertTrue(conversions.contains("#minecraft:mangrove_logs -> minecraft:mangrove_planks"));
        assertFalse(conversions.contains("minecraft:bamboo_planks -> minecraft:ladder"), "GameTest data in production");
    }

    @Test
    void oneForestryLogStillSuppliesEightSticks() throws IOException {
        var sticks = JsonParser.parseString(Files.readString(ROOT.resolve("stick.json"))).getAsJsonObject();
        for (String species : Set.of("oak", "mangrove")) {
            var planks = JsonParser.parseString(Files.readString(ROOT.resolve(species + "_planks.json"))).getAsJsonObject();
            assertEquals(1, planks.get("count").getAsInt());
            int boards = planks.getAsJsonObject("result").get("count").getAsInt();
            assertEquals(8, boards / sticks.get("count").getAsInt() * sticks.getAsJsonObject("result").get("count").getAsInt());
        }
    }
}
