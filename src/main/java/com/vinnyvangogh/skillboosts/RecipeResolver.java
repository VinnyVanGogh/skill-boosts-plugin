package com.vinnyvangogh.skillboosts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Can this recipe be made from what is held? One step back only: a recipe
 * ingredient that is an unfinished potion can also be satisfied by a herb
 * (clean, or grimy once it can be cleaned) plus a vial of water.
 */
final class RecipeResolver
{
	static final String VIAL = "Vial of water";
	private static final String HERBLORE = "HERBLORE";

	private final Map<String, BoostData.Unfinished> unfinishedByName = new HashMap<>();

	RecipeResolver(List<BoostData.Unfinished> unfinished)
	{
		for (BoostData.Unfinished u : unfinished)
		{
			unfinishedByName.put(Names.normalize(u.name), u);
		}
	}

	static final class Result
	{
		/** Level met and every ingredient available at least once. */
		final boolean craftable;
		/** How many times it can be made, 0 when not craftable. */
		final int batches;
		/** Human text for everything still missing; empty when craftable. */
		final List<String> missing;

		Result(boolean craftable, int batches, List<String> missing)
		{
			this.craftable = craftable;
			this.batches = batches;
			this.missing = missing;
		}
	}

	Result resolve(BoostData.Recipe recipe, Holdings held, PlayerState player)
	{
		List<String> missing = new ArrayList<>();
		boolean levelOk = player.level(recipe.skill) >= recipe.level;
		if (!levelOk)
		{
			missing.add(skillName(recipe.skill) + " " + recipe.level + " (you have " + player.level(recipe.skill) + ")");
		}
		int batches = Integer.MAX_VALUE;
		for (BoostData.Ingredient ing : recipe.ingredients)
		{
			int need = Math.max(1, ing.qty);
			int have = held.items(ing.item);
			BoostData.Unfinished unf = unfinishedByName.get(Names.normalize(ing.item));
			if (unf != null)
			{
				have += unfinishedMakeable(unf, held, player, have < need ? missing : null);
			}
			else if (have < need)
			{
				missing.add(need == 1 ? ing.item : need + " x " + ing.item);
			}
			batches = Math.min(batches, have / need);
		}
		if (recipe.ingredients.isEmpty())
		{
			batches = 0;
		}
		boolean craftable = levelOk && batches >= 1 && batches != Integer.MAX_VALUE;
		return new Result(craftable, craftable ? batches : 0, missing);
	}

	/** Unfinished potions makeable right now from herb + vial; explains gaps into {@code why} when given. */
	private int unfinishedMakeable(BoostData.Unfinished unf, Holdings held, PlayerState player, List<String> why)
	{
		boolean levelOk = player.level(HERBLORE) >= unf.makeLevel;
		int clean = held.items(unf.herb);
		int grimy = player.level(HERBLORE) >= unf.cleanLevel ? held.items(unf.grimy) : 0;
		int herbs = clean + grimy;
		int vials = held.items(VIAL);
		int makeable = levelOk ? Math.min(herbs, vials) : 0;
		if (makeable == 0 && why != null)
		{
			if (!levelOk)
			{
				why.add(unf.name + ": Herblore " + unf.makeLevel + " to make (you have " + player.level(HERBLORE) + ")");
			}
			else
			{
				List<String> parts = new ArrayList<>();
				if (herbs == 0)
				{
					parts.add(held.items(unf.grimy) > 0
						? unf.grimy + " (needs Herblore " + unf.cleanLevel + " to clean)"
						: unf.herb);
				}
				if (vials == 0)
				{
					parts.add(VIAL);
				}
				why.add(unf.name + " or " + String.join(" + ", parts));
			}
		}
		return makeable;
	}

	private static String skillName(String skill)
	{
		return skill.charAt(0) + skill.substring(1).toLowerCase(java.util.Locale.ROOT);
	}
}
