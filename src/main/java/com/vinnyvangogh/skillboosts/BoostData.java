package com.vinnyvangogh.skillboosts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The bundled boost data file ({@code boosts.json}), as Gson reads it. Plain
 * data, no behaviour: the file is the single source of truth and the plugin
 * never fetches anything at runtime.
 */
final class BoostData
{
	int schema;
	Source source = new Source();
	List<Unfinished> unfinished = new ArrayList<>();
	List<Boost> boosts = new ArrayList<>();
	Map<String, List<Unlock>> unlocks = new HashMap<>();
	Map<String, List<Obtain>> obtain = new HashMap<>();

	static final class Source
	{
		String url;
		long revision;
		String timestamp;
		String note;
	}

	/** {@code base + pct% of the real level, rounded down}, for one skill. */
	static final class Effect
	{
		String skill;
		int base;
		int pct;
		/** Optional upper cap on the boost amount (0 means uncapped). */
		int max;
		/** Optional named special formula: "anglerfish", "dragon_battleaxe", "moonlight". */
		String formula;
		/** True when the boost is random and {@code base} is the maximum positive boost. */
		boolean random;
	}

	static final class Level
	{
		String skill;
		int level;
	}

	static final class Requirements
	{
		List<Level> levels = new ArrayList<>();
		/** {@code net.runelite.api.Quest} constant names. */
		List<String> quests = new ArrayList<>();
	}

	static final class Ingredient
	{
		String item;
		int qty = 1;
	}

	static final class Recipe
	{
		String skill;
		int level;
		List<Ingredient> ingredients = new ArrayList<>();
	}

	/** An unfinished potion, and the herb and vial that make it. */
	static final class Unfinished
	{
		String name;
		String herb;
		String grimy;
		int cleanLevel;
		int makeLevel;
	}

	static final class Unlock
	{
		int level;
		String text;
	}

	/** One way to get an item without making it. */
	static final class Obtain
	{
		/** drop, shop, spawn, random_event or other. */
		String type;
		String where;
		/** OSRS Wiki item page the entry comes from. */
		String url;
		/** False when the entry was not read from the cited page. */
		boolean verified;

		@Override
		public boolean equals(Object o)
		{
			if (this == o)
			{
				return true;
			}
			if (!(o instanceof Obtain))
			{
				return false;
			}
			Obtain other = (Obtain) o;
			return verified == other.verified
				&& Objects.equals(type, other.type)
				&& Objects.equals(where, other.where)
				&& Objects.equals(url, other.url);
		}

		@Override
		public int hashCode()
		{
			return Objects.hash(type, where, url, verified);
		}
	}

	/**
	 * The four required acquisition fields for a boost, all plain ASCII.
	 * When {@code verified} is false, the panel displays "unknown" instead of guessing.
	 */
	static final class Details
	{
		String make;
		String requires;
		String where;
		String how;
		boolean verified;
	}

	static final class Boost
	{
		String id;
		String name;
		String kind;
		/** Item names (dose suffix optional) that count as having this boost. */
		List<String> items = new ArrayList<>();
		List<Effect> boosts = new ArrayList<>();
		List<Effect> drawbacks = new ArrayList<>();
		Requirements requires = new Requirements();
		/** Minigame or area the boost only works in, or null. */
		String where;
		String note;
		Recipe recipe;
		/** True for invisible boosts (e.g. Crystal saw, Celestial ring). */
		boolean invisible;
		/** Whether an invisible boost lets you perform higher-level actions (only Crystal saw). */
		Boolean unlocksContent;
		Details details;

		boolean canUnlock()
		{
			if (unlocksContent != null)
			{
				return unlocksContent;
			}
			return !invisible;
		}
	}

	/**
	 * Verified sources that give a boost item without crafting it, by boost id. A boost with no entry has none
	 * listed. Entries marked verified=false stay in the data for review but never count as a way to obtain it.
	 */
	List<Obtain> obtainFor(String boostId)
	{
		List<Obtain> out = new ArrayList<>();
		List<Obtain> list = obtain.get(boostId);
		if (list != null)
		{
			for (Obtain o : list)
			{
				if (o.verified)
				{
					out.add(o);
				}
			}
		}
		return out;
	}
}
