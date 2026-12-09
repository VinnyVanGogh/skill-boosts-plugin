package com.vinnyvangogh.skillboosts;

/** The wiki's boost formulas, including base + floor(level * pct / 100) and special items. */
final class BoostMath
{
	private BoostMath()
	{
	}

	/** Levels gained from a boost (or lost to a drawback) at this real level. */
	static int amount(BoostData.Effect effect, int level)
	{
		if ("anglerfish".equals(effect.formula))
		{
			return level / 10 + 2 * (level / 25) + 5 * (level / 93) + 2;
		}
		int value = effect.base + level * effect.pct / 100;
		return effect.max > 0 ? Math.min(value, effect.max) : value;
	}

	/** Levels gained from a boost given the full player state (needed for cross-skill formulas). */
	static int amount(BoostData.Effect effect, PlayerState player)
	{
		int level = player.level(effect.skill);
		if ("dragon_battleaxe".equals(effect.formula))
		{
			int drained = player.level("ATTACK") / 10
				+ player.level("DEFENCE") / 10
				+ player.level("RANGED") / 10
				+ player.level("MAGIC") / 10;
			return 10 + drained / 4;
		}
		if ("moonlight".equals(effect.formula))
		{
			int herb = player.level("HERBLORE");
			if ("ATTACK".equals(effect.skill))
			{
				return herb >= 45 ? 5 + level * 15 / 100 : 3 + level * 10 / 100;
			}
			if ("STRENGTH".equals(effect.skill))
			{
				return herb >= 55 ? 5 + level * 15 / 100 : 3 + level * 10 / 100;
			}
			if ("DEFENCE".equals(effect.skill))
			{
				if (herb >= 70)
				{
					return 7 + level * 20 / 100;
				}
				if (herb >= 66)
				{
					return 5 + level * 15 / 100;
				}
				return 3 + level * 10 / 100;
			}
		}
		return amount(effect, level);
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
