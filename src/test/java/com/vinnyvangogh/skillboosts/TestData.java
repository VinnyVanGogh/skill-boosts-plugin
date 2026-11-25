package com.vinnyvangogh.skillboosts;

import com.google.gson.Gson;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Shared fixtures: the real bundled data, and small builders for account state. */
final class TestData
{
	private TestData()
	{
	}

	static BoostData real()
	{
		try
		{
			// Test-only: main code takes the injected Gson, which a unit test has no injector for.
			return BoostDataLoader.load(new Gson());
		}
		catch (IOException e)
		{
			throw new AssertionError(e);
		}
	}

	static BoostData.Boost boost(BoostData data, String id)
	{
		for (BoostData.Boost b : data.boosts)
		{
			if (b.id.equals(id))
			{
				return b;
			}
		}
		throw new AssertionError("no boost " + id);
	}

	/** Player with every skill at {@code base} except the overrides: "ATTACK", 70, "HERBLORE", 45, ... */
	static PlayerState player(int base, Set<String> quests, Object... overrides)
	{
		Map<String, Integer> levels = new HashMap<>();
		for (net.runelite.api.Skill s : net.runelite.api.Skill.values())
		{
			levels.put(s.name(), base);
		}
		for (int i = 0; i < overrides.length; i += 2)
		{
			levels.put((String) overrides[i], (Integer) overrides[i + 1]);
		}
		return new PlayerState(levels, quests);
	}

	/** Holdings from "Super attack(3)", 2, "Vial of water", 5, ... */
	static Holdings held(Object... pairs)
	{
		Map<String, Integer> raw = new HashMap<>();
		for (int i = 0; i < pairs.length; i += 2)
		{
			raw.put((String) pairs[i], (Integer) pairs[i + 1]);
		}
		List<Map<String, Integer>> list = new ArrayList<>();
		list.add(raw);
		return Holdings.of(list);
	}
}
