package com.vinnyvangogh.skillboosts;

/** The wiki's boost formula: {@code base + floor(level * pct / 100)}. */
final class BoostMath
{
	private BoostMath()
	{
	}

	/** Levels gained from a boost (or lost to a drawback) at this real level. */
	static int amount(BoostData.Effect effect, int level)
	{
		return effect.base + level * effect.pct / 100;
	}

	static int boostedLevel(BoostData.Effect effect, int level)
	{
		return level + amount(effect, level);
	}

	/** Signed text the panel shows: "+5". */
	static String signed(int amount)
	{
		return amount >= 0 ? "+" + amount : String.valueOf(amount);
	}
}
