package com.vinnyvangogh.skillboosts;

import java.util.List;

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
}
