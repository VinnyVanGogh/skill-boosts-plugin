package com.vinnyvangogh.skillboosts;

import java.util.List;
import java.util.Objects;

/** One boost's effect on one skill for this account. Immutable. */
final class BoostRow
{
	final BoostData.Boost boost;
	final String skill;
	final Status status;
	final int levelNow;
	final int amount;
	final int levelAfter;
	/** Doses (potions) or items held; 0 when not held. */
	final int held;
	/** Times it could be made from what is held; 0 when not craftable. */
	final int makeable;
	/** Unmet level and quest requirements, as text. */
	final List<String> unmet;
	/** What is missing to make it; empty when held or craftable. */
	final List<String> missingIngredients;
	/** Cost of the drawbacks at this level, as "-7 Attack". */
	final List<String> drawbacks;
	/** Unlocks reached between the current level and the boosted one. */
	final List<String> unlocks;
	/** Shop, drop, spawn or event sources; empty when held, locked, or none are listed. */
	final List<BoostData.Obtain> sources;
	/** Not held, requirements met, and the data lists at least one source. */
	final boolean obtainable;
	/** True when the boost amount is random (amount is the maximum positive boost). */
	final boolean random;
	/** True for invisible boosts. */
	final boolean invisible;
	private int cachedHash;

	BoostRow(BoostData.Boost boost, String skill, Status status, int levelNow, int amount, int held, int makeable,
		List<String> unmet, List<String> missingIngredients, List<String> drawbacks, List<String> unlocks,
		List<BoostData.Obtain> sources, boolean random, boolean invisible)
	{
		this.sources = sources;
		this.obtainable = !sources.isEmpty();
		this.boost = boost;
		this.skill = skill;
		this.status = status;
		this.levelNow = levelNow;
		this.amount = amount;
		this.levelAfter = levelNow + amount;
		this.held = held;
		this.makeable = makeable;
		this.unmet = unmet;
		this.missingIngredients = missingIngredients;
		this.drawbacks = drawbacks;
		this.unlocks = unlocks;
		this.random = random;
		this.invisible = invisible;
	}

	/** Stable cache key for one (boost, skill) row across refreshes. */
	String key()
	{
		return boost.id + '\0' + skill;
	}

	@Override
	public boolean equals(Object o)
	{
		if (this == o)
		{
			return true;
		}
		if (!(o instanceof BoostRow))
		{
			return false;
		}
		BoostRow other = (BoostRow) o;
		return levelNow == other.levelNow
			&& amount == other.amount
			&& levelAfter == other.levelAfter
			&& held == other.held
			&& makeable == other.makeable
			&& obtainable == other.obtainable
			&& random == other.random
			&& invisible == other.invisible
			&& status == other.status
			&& sameBoost(boost, other.boost)
			&& Objects.equals(skill, other.skill)
			&& Objects.equals(unmet, other.unmet)
			&& Objects.equals(missingIngredients, other.missingIngredients)
			&& Objects.equals(drawbacks, other.drawbacks)
			&& Objects.equals(unlocks, other.unlocks)
			&& Objects.equals(sources, other.sources);
	}

	private static boolean sameBoost(BoostData.Boost a, BoostData.Boost b)
	{
		if (a == b)
		{
			return true;
		}
		if (a == null || b == null)
		{
			return false;
		}
		return Objects.equals(a.id, b.id)
			&& Objects.equals(a.name, b.name)
			&& Objects.equals(a.kind, b.kind)
			&& Objects.equals(a.where, b.where)
			&& Objects.equals(a.note, b.note);
	}

	@Override
	public int hashCode()
	{
		int h = cachedHash;
		if (h == 0)
		{
			h = Objects.hash(
				boost == null ? null : boost.id,
				skill, status, levelNow, amount, levelAfter, held, makeable,
				obtainable, random, invisible, unmet, missingIngredients, drawbacks, unlocks, sources);
			cachedHash = h;
		}
		return h;
	}
}
