package com.vinnyvangogh.skillboosts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.Test;

public class BoostEvaluatorTest
{
	private final BoostData data = TestData.real();
	private final BoostEvaluator evaluator = new BoostEvaluator(data);

	private BoostRow row(List<BoostRow> rows, String id, String skill)
	{
		for (BoostRow r : rows)
		{
			if (r.boost.id.equals(id) && r.skill.equals(skill))
			{
				return r;
			}
		}
		throw new AssertionError("no row " + id + "/" + skill);
	}

	@Test
	public void anItemCanBeBothMakeableAndObtainable()
	{
		PlayerState p = TestData.player(60, Set.of());
		List<BoostRow> rows = evaluator.evaluate(p,
			TestData.held("Tarromin potion (unf)", 1, "Limpwurt root", 1), false);
		BoostRow str = row(rows, "strength-potion", "STRENGTH");
		assertEquals(Status.CAN_MAKE, str.status);
		assertTrue(StatusFilter.CAN_MAKE.accepts(str));
		assertTrue(StatusFilter.CAN_OBTAIN.accepts(str));
	}

	@Test
	public void beerIsObtainableForAnAccountThatCannotMakeIt()
	{
		BoostRow beer = row(evaluator.evaluate(TestData.player(1, Set.of()), TestData.held(), false), "beer", "STRENGTH");
		assertEquals(Status.CAN_GET, beer.status);
		assertTrue(beer.obtainable);
		assertTrue(StatusFilter.CAN_OBTAIN.accepts(beer));
		assertFalse(StatusFilter.CAN_MAKE.accepts(beer));
	}

	@Test
	public void heldItemIsNotListedAsObtainable()
	{
		BoostRow beer = row(evaluator.evaluate(TestData.player(1, Set.of()), TestData.held("Beer", 1), false), "beer", "STRENGTH");
		assertEquals(Status.HAVE, beer.status);
		assertFalse(beer.obtainable);
	}

	@Test
	public void heldPotionCountsDosesAndShowsTheResultingLevel()
	{
		PlayerState p = TestData.player(60, Set.of(), "ATTACK", 70);
		List<BoostRow> rows = evaluator.evaluate(p, TestData.held("Super attack(3)", 1, "Super attack(4)", 2), false);
		BoostRow r = row(rows, "super-attack", "ATTACK");
		assertEquals(Status.HAVE, r.status);
		assertEquals(11, r.held);
		assertEquals(15, r.amount);
		assertEquals(85, r.levelAfter);
	}

	@Test
	public void statusLadder()
	{
		PlayerState p = TestData.player(1, Set.of(), "HERBLORE", 50);
		// Can make: unfinished potion + secondary in hand.
		List<BoostRow> rows = evaluator.evaluate(p, TestData.held("Irit potion (unf)", 1, "Eye of newt", 1), false);
		assertEquals(Status.CAN_MAKE, row(rows, "super-attack", "ATTACK").status);
		assertEquals(1, row(rows, "super-attack", "ATTACK").makeable);
		// Can get: nothing held, but a level that allows the recipe.
		assertEquals(Status.CAN_GET, row(evaluator.evaluate(p, Holdings.EMPTY, false), "super-attack", "ATTACK").status);
		// Locked: Herblore too low for nothing... a level requirement on a cape.
		assertEquals(Status.LOCKED, row(evaluator.evaluate(p, Holdings.EMPTY, false), "attack-cape", "ATTACK").status);
	}

	@Test
	public void lowHerbloreStillCountsAsCanGetWithMissingText()
	{
		PlayerState p = TestData.player(1, Set.of(), "HERBLORE", 10);
		BoostRow r = row(evaluator.evaluate(p, Holdings.EMPTY, false), "super-attack", "ATTACK");
		assertEquals(Status.CAN_GET, r.status);
		assertFalse(r.missingIngredients.isEmpty());
	}

	@Test
	public void levelRequirementLocksAndIsExplained()
	{
		PlayerState p = TestData.player(50, Set.of());
		BoostRow r = row(evaluator.evaluate(p, Holdings.EMPTY, false), "dragon-pickaxe", "MINING");
		assertEquals(Status.LOCKED, r.status);
		assertEquals(List.of("Attack 60 (you have 50)"), r.unmet);
		BoostRow ok = row(evaluator.evaluate(TestData.player(60, Set.of()), Holdings.EMPTY, false), "dragon-pickaxe", "MINING");
		assertEquals(Status.CAN_GET, ok.status);
		assertTrue(ok.unmet.isEmpty());
	}

	@Test
	public void questRequirementLocksUntilFinished()
	{
		PlayerState without = TestData.player(99, Set.of());
		PlayerState with = TestData.player(99, Set.of("SONG_OF_THE_ELVES"));
		BoostRow locked = row(evaluator.evaluate(without, Holdings.EMPTY, false), "crystal-pickaxe", "MINING");
		assertEquals(Status.LOCKED, locked.status);
		assertEquals(List.of("Quest: Song Of The Elves"), locked.unmet);
		assertEquals(Status.CAN_GET, row(evaluator.evaluate(with, Holdings.EMPTY, false), "crystal-pickaxe", "MINING").status);
	}

	@Test
	public void heldButUnusableStaysHeldAndKeepsTheWarning()
	{
		PlayerState p = TestData.player(50, Set.of());
		BoostRow r = row(evaluator.evaluate(p, TestData.held("Dragon pickaxe", 1), false), "dragon-pickaxe", "MINING");
		assertEquals(Status.HAVE, r.status);
		assertFalse(r.unmet.isEmpty());
	}

	@Test
	public void unlocksBetweenCurrentAndBoostedLevel()
	{
		// Mining 58 + 3 = 61 reaches the dragon pickaxe unlock at 61 and nothing below 59.
		PlayerState p = TestData.player(58, Set.of());
		BoostRow r = row(evaluator.evaluate(p, TestData.held("Dragon pickaxe", 1), false), "dragon-pickaxe", "MINING");
		assertEquals(61, r.levelAfter);
		assertEquals(List.of("61: Dragon pickaxe"), r.unlocks);
		// The current level's own unlocks are not repeated.
		assertTrue(evaluator.unlocksBetween("MINING", 61, 62).isEmpty());
		assertEquals(List.of("55: Mithril ore", "61: Dragon pickaxe"), evaluator.unlocksBetween("MINING", 54, 61));
	}

	@Test
	public void minigameBoostsAreHiddenUnlessAsked()
	{
		PlayerState p = TestData.player(80, Set.of());
		boolean without = evaluator.evaluate(p, Holdings.EMPTY, false).stream().anyMatch(r -> r.boost.where != null);
		boolean with = evaluator.evaluate(p, Holdings.EMPTY, true).stream().anyMatch(r -> r.boost.where != null);
		assertFalse(without);
		assertTrue(with);
	}

	@Test
	public void multiSkillBoostGetsOneRowPerSkill()
	{
		PlayerState p = TestData.player(80, Set.of());
		List<BoostRow> rows = evaluator.evaluate(p, Holdings.EMPTY, false);
		assertEquals(17, row(rows, "super-combat", "ATTACK").amount);
		assertEquals(17, row(rows, "super-combat", "STRENGTH").amount);
		assertEquals(17, row(rows, "super-combat", "DEFENCE").amount);
	}

	@Test
	public void drawbacksAreShownAtTheCurrentLevel()
	{
		PlayerState p = TestData.player(90, Set.of());
		BoostRow r = row(evaluator.evaluate(p, Holdings.EMPTY, false), "saradomin-brew", "DEFENCE");
		assertTrue(r.drawbacks.toString(), r.drawbacks.contains("-11 Attack"));
	}

	@Test
	public void rowsAreSortedBySkillThenBiggestBoost()
	{
		List<BoostRow> rows = evaluator.evaluate(TestData.player(80, Set.of()), Holdings.EMPTY, false);
		for (int i = 1; i < rows.size(); i++)
		{
			BoostRow a = rows.get(i - 1);
			BoostRow b = rows.get(i);
			int bySkill = a.skill.compareTo(b.skill);
			assertTrue(a.skill + " before " + b.skill, bySkill <= 0);
			if (bySkill == 0)
			{
				assertTrue(a.amount >= b.amount);
			}
		}
	}

	@Test
	public void holdingsMergeContainers()
	{
		java.util.Map<String, Integer> bank = java.util.Map.of("Super attack(4)", 1);
		java.util.Map<String, Integer> inv = java.util.Map.of("Super attack(2)", 2, "Vial of water", 3);
		Holdings h = Holdings.of(List.of(bank, inv));
		assertEquals(3, h.items("super attack"));
		assertEquals(8, h.doses("Super attack"));
		assertEquals(3, h.items("Vial of water"));
	}
}
