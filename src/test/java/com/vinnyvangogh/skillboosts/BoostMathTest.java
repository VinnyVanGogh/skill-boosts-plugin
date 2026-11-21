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
		assertEquals(4, Names.doses("Super attack(4)"));
		assertEquals(1, Names.doses("Imbued heart"));
	}
}
