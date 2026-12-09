package com.vinnyvangogh.skillboosts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Turns the data file plus account state into one {@link BoostRow} per (boost, skill). Pure. */
final class BoostEvaluator
{
	private final BoostData data;
	private final RecipeResolver recipes;

	BoostEvaluator(BoostData data)
	{
		this.data = data;
		this.recipes = new RecipeResolver(data.unfinished);
	}

	/** Rows sorted by skill, then biggest boost first, then name. */
	List<BoostRow> evaluate(PlayerState player, Holdings held, boolean includeMinigame)
	{
		List<BoostRow> rows = new ArrayList<>();
		for (BoostData.Boost boost : data.boosts)
		{
			if (boost.where != null && !includeMinigame)
			{
				continue;
			}
			rows.addAll(rowsFor(boost, player, held));
		}
		rows.sort(Comparator.comparing((BoostRow r) -> r.skill)
			.thenComparing((BoostRow r) -> -r.amount)
			.thenComparing((BoostRow r) -> r.boost.name));
		return rows;
	}

	private List<BoostRow> rowsFor(BoostData.Boost boost, PlayerState player, Holdings held)
	{
		int count = 0;
		for (String item : boost.items)
		{
			count += held.doses(item);
		}
		List<String> unmet = unmetRequirements(boost, player);
		RecipeResolver.Result made = boost.recipe == null ? null : recipes.resolve(boost.recipe, held, player);

		Status status;
		if (count > 0)
		{
			status = Status.HAVE;
		}
		else if (!unmet.isEmpty())
		{
			status = Status.LOCKED;
		}
		else if (made != null && made.craftable)
		{
			status = Status.CAN_MAKE;
		}
		else
		{
			status = Status.CAN_GET;
		}
		List<String> missing = status == Status.CAN_GET && made != null ? made.missing : Collections.emptyList();
		int makeable = made == null ? 0 : made.batches;
		List<BoostData.Obtain> sources = count == 0 && unmet.isEmpty()
			? data.obtainFor(boost.id) : Collections.<BoostData.Obtain>emptyList();

		List<BoostRow> rows = new ArrayList<>();
		for (BoostData.Effect effect : boost.boosts)
		{
			int level = player.level(effect.skill);
			int amount = BoostMath.amount(effect, player);
			List<String> unlocks = boost.canUnlock()
				? unlocksBetween(effect.skill, level, level + amount)
				: Collections.emptyList();
			rows.add(new BoostRow(boost, effect.skill, status, level, amount, count, makeable, unmet, missing,
				drawbackText(boost, player), unlocks, sources, effect.random, boost.invisible));
		}
		return rows;
	}

	private static List<String> unmetRequirements(BoostData.Boost boost, PlayerState player)
	{
		List<String> unmet = new ArrayList<>();
		for (BoostData.Level req : boost.requires.levels)
		{
			if (player.level(req.skill) < req.level)
			{
				unmet.add(title(req.skill) + " " + req.level + " (you have " + player.level(req.skill) + ")");
			}
		}
		for (String quest : boost.requires.quests)
		{
			if (!player.hasFinished(quest))
			{
				unmet.add("Quest: " + title(quest.replace('_', ' ')));
			}
		}
		return unmet;
	}

	private static List<String> drawbackText(BoostData.Boost boost, PlayerState player)
	{
		List<String> out = new ArrayList<>();
		for (BoostData.Effect d : boost.drawbacks)
		{
			out.add("-" + BoostMath.amount(d, player.level(d.skill)) + " " + title(d.skill));
		}
		return out;
	}

	/** Unlocks reached by going from {@code from} (exclusive) up to {@code to} (inclusive). */
	List<String> unlocksBetween(String skill, int from, int to)
	{
		List<String> out = new ArrayList<>();
		List<BoostData.Unlock> list = data.unlocks.get(skill);
		if (list == null)
		{
			return out;
		}
		for (BoostData.Unlock u : list)
		{
			if (u.level > from && u.level <= to)
			{
				out.add(u.level + ": " + u.text);
			}
		}
		return out;
	}

	static String title(String constant)
	{
		String lower = constant.toLowerCase(Locale.ROOT);
		StringBuilder sb = new StringBuilder();
		boolean up = true;
		for (char c : lower.toCharArray())
		{
			sb.append(up ? Character.toUpperCase(c) : c);
			up = c == ' ';
		}
		return sb.toString();
	}
}
