package com.vinnyvangogh.skillboosts;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Payloads for the {@code skill-boosts} PluginMessage namespace. Plain maps,
 * lists, strings and numbers only, so another plugin needs no class from this
 * one. Fields are documented in README.md and checked against these builders
 * by BoostMessagesTest.
 */
final class BoostMessages
{
	static final String NAMESPACE = "skill-boosts";
	static final String REQUEST = "request";
	static final String BOOSTS = "boosts";
	static final String AVAILABLE = "available";
	static final String BEST_FOR = "best-for";

	private static final int ALTERNATIVES = 5;

	private BoostMessages()
	{
	}

	/** Every boost in the data file, independent of the account. */
	static Map<String, Object> boosts(BoostData data)
	{
		Map<String, Object> out = new LinkedHashMap<>();
		out.put("sourceRevision", data.source.revision);
		List<Object> list = new ArrayList<>();
		for (BoostData.Boost b : data.boosts)
		{
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("id", b.id);
			m.put("name", b.name);
			m.put("kind", b.kind);
			m.put("where", b.where);
			m.put("items", new ArrayList<>(b.items));
			m.put("effects", effects(b.boosts));
			m.put("drawbacks", effects(b.drawbacks));
			m.put("requirements", requirements(b.requires));
			list.add(m);
		}
		out.put("boosts", list);
		return out;
	}

	/** What this account has, can make or can get (locked boosts are left out), with the resulting level. */
	static Map<String, Object> available(List<BoostRow> rows)
	{
		Map<String, Object> out = new LinkedHashMap<>();
		List<Object> list = new ArrayList<>();
		for (BoostRow r : rows)
		{
			if (r.status != Status.LOCKED)
			{
				list.add(row(r));
			}
		}
		out.put("boosts", list);
		return out;
	}

	/**
	 * The cheapest boost that lifts {@code skill} to at least {@code target}:
	 * held first, then makeable, then obtainable, and within that the smallest
	 * sufficient boost. "found" is false when none reaches it.
	 */
	static Map<String, Object> bestFor(List<BoostRow> rows, String skill, int target)
	{
		List<BoostRow> reaching = new ArrayList<>();
		for (BoostRow r : rows)
		{
			if (r.skill.equals(skill) && r.status != Status.LOCKED && r.boost.canUnlock() && r.levelAfter >= target)
			{
				reaching.add(r);
			}
		}
		reaching.sort(Comparator.comparing((BoostRow r) -> r.status)
			.thenComparing(r -> r.random)
			.thenComparingInt(r -> r.amount)
			.thenComparing(r -> r.boost.name));

		Map<String, Object> out = new LinkedHashMap<>();
		out.put("skill", skill);
		out.put("target", target);
		out.put("found", !reaching.isEmpty());
		out.put("boost", reaching.isEmpty() ? null : row(reaching.get(0)));
		List<Object> alternatives = new ArrayList<>();
		for (int i = 1; i < reaching.size() && i <= ALTERNATIVES; i++)
		{
			alternatives.add(row(reaching.get(i)));
		}
		out.put("alternatives", alternatives);
		return out;
	}

	private static Map<String, Object> row(BoostRow r)
	{
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("id", r.boost.id);
		m.put("name", r.boost.name);
		m.put("skill", r.skill);
		m.put("status", r.status.name());
		m.put("levelNow", r.levelNow);
		m.put("amount", r.amount);
		m.put("levelAfter", r.levelAfter);
		m.put("held", r.held);
		m.put("makeable", r.makeable);
		m.put("where", r.boost.where);
		return m;
	}

	private static List<Object> effects(List<BoostData.Effect> list)
	{
		List<Object> out = new ArrayList<>();
		for (BoostData.Effect e : list)
		{
			Map<String, Object> m = new LinkedHashMap<>();
			m.put("skill", e.skill);
			m.put("base", e.base);
			m.put("percent", e.pct);
			out.add(m);
		}
		return out;
	}

	private static Map<String, Object> requirements(BoostData.Requirements req)
	{
		Map<String, Object> m = new LinkedHashMap<>();
		List<Object> levels = new ArrayList<>();
		for (BoostData.Level l : req.levels)
		{
			Map<String, Object> lm = new LinkedHashMap<>();
			lm.put("skill", l.skill);
			lm.put("level", l.level);
			levels.add(lm);
		}
		m.put("levels", levels);
		m.put("quests", new ArrayList<>(req.quests));
		return m;
	}
}
