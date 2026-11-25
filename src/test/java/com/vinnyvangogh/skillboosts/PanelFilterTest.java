package com.vinnyvangogh.skillboosts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.Test;

public class PanelFilterTest
{
	private final BoostData data = TestData.real();
	private final List<BoostRow> rows = new BoostEvaluator(data).evaluate(
		TestData.player(70, Set.of()), TestData.held("Super attack(4)", 1, "Irit potion (unf)", 1, "Eye of newt", 1), false);

	private long count(String skill, StatusFilter status, String query)
	{
		return rows.stream().filter(r -> SkillBoostsPanel.matches(r, skill, status, query)).count();
	}

	@Test
	public void skillFilterKeepsOnlyThatSkill()
	{
		assertTrue(count("Mining", StatusFilter.ALL, "") > 0);
		assertTrue(rows.stream().filter(r -> SkillBoostsPanel.matches(r, "Mining", StatusFilter.ALL, ""))
			.allMatch(r -> r.skill.equals("MINING")));
		assertEquals(rows.size(), count(SkillBoostsPanel.ALL_SKILLS, StatusFilter.ALL, ""));
	}

	@Test
	public void statusFiltersPartitionTheRows()
	{
		long all = count(SkillBoostsPanel.ALL_SKILLS, StatusFilter.ALL, "");
		long parts = count(SkillBoostsPanel.ALL_SKILLS, StatusFilter.HAVE, "")
			+ count(SkillBoostsPanel.ALL_SKILLS, StatusFilter.CAN_MAKE, "")
			+ count(SkillBoostsPanel.ALL_SKILLS, StatusFilter.MISSING, "");
		assertEquals(all, parts);
		assertEquals(1, count("Attack", StatusFilter.HAVE, "super attack"));
		assertEquals(0, count("Attack", StatusFilter.CAN_MAKE, "super attack"));
	}

	@Test
	public void searchMatchesNameItemAndSkill()
	{
		assertTrue(count(SkillBoostsPanel.ALL_SKILLS, StatusFilter.ALL, "superattack mix") > 0);
		assertTrue(count(SkillBoostsPanel.ALL_SKILLS, StatusFilter.ALL, "  SARADOMIN ") > 0);
		assertTrue(count(SkillBoostsPanel.ALL_SKILLS, StatusFilter.ALL, "herblore") > 0);
		assertEquals(0, count(SkillBoostsPanel.ALL_SKILLS, StatusFilter.ALL, "no such boost"));
	}

	@Test
	public void statusTextNamesTheState()
	{
		BoostRow have = rows.stream().filter(r -> r.boost.id.equals("super-attack")).findFirst().get();
		assertEquals("Have it: 4 doses", SkillBoostsPanel.statusText(have));
		assertFalse(StatusFilter.HAVE.accepts(Status.CAN_GET));
		assertTrue(StatusFilter.MISSING.accepts(Status.LOCKED));
	}
}
