package com.vinnyvangogh.skillboosts;

import java.util.Map;
import java.util.Set;

/** Real (unboosted) skill levels and finished quests, as plain data. */
final class PlayerState
{
	static final PlayerState EMPTY = new PlayerState(Map.of(), Set.of());

	private final Map<String, Integer> levels;
	private final Set<String> finishedQuests;

	/** @param levels Skill constant name (ATTACK) to real level. */
	PlayerState(Map<String, Integer> levels, Set<String> finishedQuests)
	{
		this.levels = levels;
		this.finishedQuests = finishedQuests;
	}

	int level(String skill)
	{
		return levels.getOrDefault(skill, 1);
	}

	boolean hasFinished(String quest)
	{
		return finishedQuests.contains(quest);
	}
}
