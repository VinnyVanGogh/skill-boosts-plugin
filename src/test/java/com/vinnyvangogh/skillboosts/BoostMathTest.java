package com.vinnyvangogh.skillboosts;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Every expected number below is a range printed on the wiki's Temporary skill boost page. */
public class BoostMathTest
{
	private final BoostData data = TestData.real();

	private int amount(String boostId, String skill, int level)
	{
		for (BoostData.Effect e : TestData.boost(data, boostId).boosts)
		{
			if (e.skill.equals(skill))
			{
				return BoostMath.amount(e, level);
			}
		}
		throw new AssertionError(boostId + " has no " + skill);
	}

	@Test
	public void superAttackRoundsDown()
	{
		assertEquals(5, amount("super-attack", "ATTACK", 1));
		assertEquals(15, amount("super-attack", "ATTACK", 70)); // 5 + floor(10.5)
		assertEquals(19, amount("super-attack", "ATTACK", 99)); // wiki range 5-19
	}

	@Test
	public void basicPotionRange()
	{
		assertEquals(3, amount("attack-potion", "ATTACK", 1));
		assertEquals(12, amount("attack-potion", "ATTACK", 99)); // wiki range 3-12
		assertEquals(13, amount("ranging-potion", "RANGED", 99)); // wiki range 4-13
	}

	@Test
	public void flatBoostIgnoresLevel()
	{
		assertEquals(4, amount("magic-potion", "MAGIC", 1));
		assertEquals(4, amount("magic-potion", "MAGIC", 99));
		assertEquals(3, amount("dragon-pickaxe", "MINING", 60));
	}

	@Test
	public void brewRanges()
	{
		assertEquals(21, amount("saradomin-brew", "DEFENCE", 99)); // wiki range 2-21
		assertEquals(13, amount("zamorak-brew", "STRENGTH", 99)); // wiki range 2-13
		assertEquals(21, amount("overload-plus", "ATTACK", 99)); // wiki range 6-21
	}

	@Test
	public void drawbackUsesTheSameFormula()
	{
		BoostData.Effect d = TestData.boost(data, "saradomin-brew").drawbacks.get(0);
		assertEquals(11, BoostMath.amount(d, 90)); // 2 + floor(9.0)
	}

	@Test
	public void boostedLevelAndSign()
	{
		BoostData.Effect e = new BoostData.Effect();
		e.skill = "MINING";
		e.base = 5;
		assertEquals(81, BoostMath.boostedLevel(e, 76));
		assertEquals("+5", BoostMath.signed(5));
		assertEquals("-3", BoostMath.signed(-3));
	}

	@Test
	public void nameNormalisationAndDoses()
	{
		assertEquals("super attack", Names.normalize("Super attack(4)"));
		assertEquals("super attack", Names.normalize("  Super   attack (3) "));
		assertEquals("guam potion (unf)", Names.normalize("Guam potion (unf)"));
		assertEquals("cup of tea (clay)", Names.normalize("Cup of tea (clay)"));
		assertEquals("chichilihui rose", Names.normalize("Chichilihui ros\u00e9"));
		assertEquals("grubs a la mode", Names.normalize("Grubs \u00e0 la mode"));
		assertEquals(4, Names.doses("Super attack(4)"));
		assertEquals(1, Names.doses("Imbued heart"));
	}

	@Test
	public void specialFormulasMatchWikiTables()
	{
		// Anglerfish: floor(hp/10) + 2*floor(hp/25) + 5*floor(hp/93) + 2
		BoostData.Effect angler = TestData.boost(data, "anglerfish").boosts.get(0);
		assertEquals(3, BoostMath.amount(angler, TestData.player(10, java.util.Set.of())));
		assertEquals(6, BoostMath.amount(angler, TestData.player(25, java.util.Set.of())));
		assertEquals(12, BoostMath.amount(angler, TestData.player(60, java.util.Set.of())));
		assertEquals(17, BoostMath.amount(angler, TestData.player(92, java.util.Set.of())));
		assertEquals(22, BoostMath.amount(angler, TestData.player(93, java.util.Set.of())));
		assertEquals(22, BoostMath.amount(angler, TestData.player(99, java.util.Set.of())));

		// Haddock: min(floor(hp * 0.2), 10)
		BoostData.Effect haddock = TestData.boost(data, "haddock").boosts.get(0);
		assertEquals(2, BoostMath.amount(haddock, TestData.player(10, java.util.Set.of())));
		assertEquals(6, BoostMath.amount(haddock, TestData.player(30, java.util.Set.of())));
		assertEquals(10, BoostMath.amount(haddock, TestData.player(50, java.util.Set.of())));
		assertEquals(10, BoostMath.amount(haddock, TestData.player(99, java.util.Set.of())));

		// Dragon battleaxe: 10 + floor(levelsDrained / 4) where each of Atk/Def/Rng/Mag drains floor(lvl * 0.1)
		BoostData.Effect dba = TestData.boost(data, "dragon-battleaxe").boosts.get(0);
		assertEquals(19, BoostMath.amount(dba, TestData.player(90, java.util.Set.of())));
		assertEquals(16, BoostMath.amount(dba, TestData.player(60, java.util.Set.of())));

		// Moonlight potion scales with Herblore
		BoostData.Boost moonlight = TestData.boost(data, "moonlight-potion");
		BoostData.Effect moonDef = moonlight.boosts.stream().filter(e -> e.skill.equals("DEFENCE")).findFirst().get();
		assertEquals(9, BoostMath.amount(moonDef, TestData.player(60, java.util.Set.of(), "HERBLORE", 40)));
		assertEquals(14, BoostMath.amount(moonDef, TestData.player(60, java.util.Set.of(), "HERBLORE", 66)));
		assertEquals(19, BoostMath.amount(moonDef, TestData.player(60, java.util.Set.of(), "HERBLORE", 70)));
	}
}
