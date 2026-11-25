package com.vinnyvangogh.skillboosts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Set;
import org.junit.Test;

public class RecipeResolverTest
{
	private final BoostData data = TestData.real();
	private final RecipeResolver resolver = new RecipeResolver(data.unfinished);

	private RecipeResolver.Result superAttack(Holdings held, int herblore)
	{
		return resolver.resolve(TestData.boost(data, "super-attack").recipe, held,
			TestData.player(1, Set.of(), "HERBLORE", herblore));
	}

	@Test
	public void unfinishedPotionPlusSecondary()
	{
		RecipeResolver.Result r = superAttack(TestData.held("Irit potion (unf)", 2, "Eye of newt", 5), 45);
		assertTrue(r.craftable);
		assertEquals(2, r.batches);
		assertTrue(r.missing.isEmpty());
	}

	@Test
	public void herbAndVialStandInForTheUnfinishedPotion()
	{
		RecipeResolver.Result r = superAttack(TestData.held("Irit leaf", 1, "Vial of water", 1, "Eye of newt", 1), 45);
		assertTrue(r.craftable);
		assertEquals(1, r.batches);
	}

	@Test
	public void grimyHerbNeedsTheCleaningLevel()
	{
		// Grimy irit needs 40 to clean; unfinished irit needs 45 to make.
		BoostData.Unfinished irit = data.unfinished.get(6);
		assertEquals("Irit potion (unf)", irit.name);
		Holdings grimy = TestData.held("Grimy irit leaf", 1, "Vial of water", 1, "Eye of newt", 1);
		assertTrue(superAttack(grimy, irit.makeLevel).craftable);
		RecipeResolver.Result r = resolver.resolve(TestData.boost(data, "super-attack").recipe, grimy,
			TestData.player(1, Set.of(), "HERBLORE", irit.cleanLevel));
		assertFalse("level 40 is below the 45 needed for the recipe", r.craftable);
	}

	@Test
	public void missingVialIsExplained()
	{
		RecipeResolver.Result r = superAttack(TestData.held("Irit leaf", 1, "Eye of newt", 1), 99);
		assertFalse(r.craftable);
		assertEquals(0, r.batches);
		assertEquals(1, r.missing.size());
		assertTrue(r.missing.get(0), r.missing.get(0).contains("Vial of water"));
	}

	@Test
	public void missingSecondaryIsExplained()
	{
		RecipeResolver.Result r = superAttack(TestData.held("Irit potion (unf)", 1), 99);
		assertFalse(r.craftable);
		assertTrue(r.missing.toString(), r.missing.contains("Eye of newt"));
	}

	@Test
	public void lowLevelBlocksEvenWithEverythingHeld()
	{
		RecipeResolver.Result r = superAttack(TestData.held("Irit potion (unf)", 1, "Eye of newt", 1), 44);
		assertFalse(r.craftable);
		assertTrue(r.missing.toString(), r.missing.get(0).startsWith("Herblore 45"));
	}

	@Test
	public void batchesAreLimitedByTheScarcestIngredient()
	{
		RecipeResolver.Result r = superAttack(TestData.held("Irit potion (unf)", 9, "Eye of newt", 3), 45);
		assertEquals(3, r.batches);
	}

	@Test
	public void superCombatNeedsAllFourIngredientsAnyDose()
	{
		BoostData.Recipe recipe = TestData.boost(data, "super-combat").recipe;
		PlayerState p = TestData.player(1, Set.of(), "HERBLORE", 90);
		Holdings all = TestData.held("Super attack(2)", 1, "Super strength(4)", 1, "Super defence(1)", 1, "Torstol", 1);
		assertTrue(resolver.resolve(recipe, all, p).craftable);
		Holdings noTorstol = TestData.held("Super attack(2)", 1, "Super strength(4)", 1, "Super defence(1)", 1);
		RecipeResolver.Result r = resolver.resolve(recipe, noTorstol, p);
		assertFalse(r.craftable);
		assertTrue(r.missing.contains("Torstol"));
	}

	@Test
	public void cookingRecipeNeedsTheRawPieAndTheLevel()
	{
		BoostData.Recipe recipe = TestData.boost(data, "wild-pie").recipe;
		Holdings raw = TestData.held("Raw wild pie", 2);
		assertTrue(resolver.resolve(recipe, raw, TestData.player(1, Set.of(), "COOKING", 85)).craftable);
		assertFalse(resolver.resolve(recipe, raw, TestData.player(1, Set.of(), "COOKING", 84)).craftable);
	}
}
