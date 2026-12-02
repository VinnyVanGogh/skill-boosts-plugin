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
		assertEquals("Have: 4 doses", SkillBoostsPanel.statusText(have));
		assertTrue(StatusFilter.HAVE.accepts(have));
		assertFalse(StatusFilter.HAVE.accepts(row("beer")));
		assertFalse(StatusFilter.MISSING.accepts(have));
	}

	private BoostRow row(String id)
	{
		return rows.stream().filter(r -> r.boost.id.equals(id)).findFirst().get();
	}

	@Test
	public void dropdownShowsProperCaseLabelsNotEnumNames()
	{
		javax.swing.JComboBox<StatusFilter> box = new javax.swing.JComboBox<>(StatusFilter.values());
		java.util.List<String> shown = new java.util.ArrayList<>();
		for (int i = 0; i < box.getItemCount(); i++)
		{
			// What the default renderer paints is String.valueOf(item).
			shown.add(String.valueOf(box.getItemAt(i)));
		}
		assertEquals(java.util.Arrays.asList("All", "Have", "Can make", "Can obtain", "Missing"), shown);
	}

	@Test
	public void canObtainShowsBeerForAnAccountThatCannotBrew()
	{
		// Brewing 1, no ingredients: cannot make anything, but a beer can be bought.
		BoostRow beer = row("beer");
		assertTrue(beer.obtainable);
		assertTrue(StatusFilter.CAN_OBTAIN.accepts(beer));
		assertFalse(StatusFilter.CAN_MAKE.accepts(beer));
		assertTrue(StatusFilter.MISSING.accepts(beer));
		assertTrue(SkillBoostsPanel.obtainText(beer.sources).startsWith("Can obtain: "));
	}

	@Test
	public void statusLineWrapsInsteadOfTruncating()
	{
		String html = SkillBoostsPanel.wrapped("98 boosts. Bank is remembered from your last visit.", SkillBoostsPanel.CONTENT_WIDTH);
		assertTrue(html.contains("width:" + SkillBoostsPanel.CONTENT_WIDTH + "px"));
		assertTrue(SkillBoostsPanel.CONTENT_WIDTH <= 225);
		// icon 36 + gap 6 + card padding 12 + text must fit the content width.
		assertTrue(36 + 6 + 12 + SkillBoostsPanel.TEXT_WIDTH <= SkillBoostsPanel.CONTENT_WIDTH);
	}

	@Test
	public void canObtainSkipsHeldItems()
	{
		BoostRow have = row("super-attack");
		assertFalse(StatusFilter.CAN_OBTAIN.accepts(have));
	}
}
