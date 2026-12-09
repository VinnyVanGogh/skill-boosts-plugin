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

	@Test
	public void slayerLineRendersPlainAsciiWithBoostedLevelAndNoArrow()
	{
		List<BoostRow> evaluated = new BoostEvaluator(data).evaluate(
			TestData.player(57, Set.of()), Holdings.EMPTY, false);
		BoostRow wildPieSlayer = evaluated.stream()
			.filter(r -> r.boost.id.equals("wild-pie") && r.skill.equals("SLAYER"))
			.findFirst().get();
		String line = SkillBoostsPanel.boostLine(wildPieSlayer);
		assertTrue("Slayer line must start with '+5 Slayer ': " + line, line.startsWith("+5 Slayer "));
		assertTrue("Slayer line must show boosted level 62: " + line, line.contains("62"));
		assertFalse("Slayer line must have no Unicode arrow: " + line, line.contains("\u2192"));
		assertAsciiOnly("Slayer boost line", line);
	}

	@Test
	public void neededBoostSearchAtLevel60FiltersByRealFormulaAndSortsSmallestFirst()
	{
		// At level 60 Strength: Beer gives 1 + floor(60 * 0.02) = +2 (excluded by +3 search);
		// Grog gives 1 + floor(60 * 0.04) = +3 (included); Brandy gives +4 (included);
		// Strength potion gives 3 + floor(60 * 0.10) = +9 (included).
		List<BoostRow> lvl60 = new BoostEvaluator(data).evaluate(
			TestData.player(60, Set.of()), Holdings.EMPTY, false);
		List<BoostRow> strPlus3 = SkillBoostsPanel.filterAndSort(lvl60, "Strength", StatusFilter.ALL, "", 3);
		assertFalse("Strength +3 at level 60 must have results", strPlus3.isEmpty());
		assertTrue("Every returned Strength boost must give >= 3 at level 60",
			strPlus3.stream().allMatch(r -> r.amount >= 3));
		assertFalse("Beer (+2 at level 60) must be excluded from +3 search",
			strPlus3.stream().anyMatch(r -> r.boost.id.equals("beer")));
		assertFalse("Cooked t-bone steak (+2) must be excluded from +3 search",
			strPlus3.stream().anyMatch(r -> r.boost.id.equals("cooked-t-bone-steak")));
		assertTrue("Grog (+3 at level 60) must be included in +3 search",
			strPlus3.stream().anyMatch(r -> r.boost.id.equals("grog")));
		assertTrue("Strength potion (+9 at level 60) must be included in +3 search",
			strPlus3.stream().anyMatch(r -> r.boost.id.equals("strength-potion")));
		for (int i = 1; i < strPlus3.size(); i++)
		{
			assertTrue("Results must be sorted smallest boost first: " + strPlus3.get(i - 1).amount
				+ " <= " + strPlus3.get(i).amount,
				strPlus3.get(i - 1).amount <= strPlus3.get(i).amount);
		}
		// Typing "+3" directly in the search query gives the same filtered result.
		List<BoostRow> viaQuery = SkillBoostsPanel.filterAndSort(lvl60, "Strength", StatusFilter.ALL, "+3", 0);
		assertEquals(strPlus3.size(), viaQuery.size());

		// Crafting at level 60 with +3: excludes Crafting cape (+1) and Poison chalice (+1),
		// includes Mushroom pie (+4 -> 64) and Spicy stew (orange spice) (+5 -> 65).
		List<BoostRow> craftPlus3 = SkillBoostsPanel.filterAndSort(lvl60, "Crafting", StatusFilter.ALL, "", 3);
		assertTrue(craftPlus3.stream().anyMatch(r -> r.boost.id.equals("mushroom-pie") && r.levelAfter == 64));
		assertTrue(craftPlus3.stream().anyMatch(r -> r.boost.id.equals("spicy-stew-orange") && r.levelAfter == 65));
		assertFalse(craftPlus3.stream().anyMatch(r -> r.boost.id.equals("crafting-cape")));
		assertFalse(craftPlus3.stream().anyMatch(r -> r.boost.id.equals("poison-chalice")));
	}

	@Test
	public void neededBoostSearchEmptyShowsPlainAsciiMessage()
	{
		List<BoostRow> lvl60 = new BoostEvaluator(data).evaluate(
			TestData.player(60, Set.of()), Holdings.EMPTY, false);
		List<BoostRow> none = SkillBoostsPanel.filterAndSort(lvl60, "Crafting", StatusFilter.ALL, "", 20);
		assertTrue(none.isEmpty());
		String msg = SkillBoostsPanel.emptyMessage("Crafting", 20);
		assertTrue("Empty message must say no boost gives +20: " + msg,
			msg.toLowerCase(java.util.Locale.ROOT).contains("no boost gives +20"));
		assertAsciiOnly("empty message", msg);
	}

	@Test
	public void unverifiedDetailsRenderAsUnknown()
	{
		BoostData.Boost b = new BoostData.Boost();
		b.id = "unverified-test";
		b.name = "Test boost";
		b.details = new BoostData.Details();
		b.details.make = "Guessed recipe";
		b.details.requires = "Guessed req";
		b.details.where = "Guessed shop";
		b.details.how = "Guessed steps";
		b.details.verified = false;
		List<String> lines = SkillBoostsPanel.detailLines(b);
		assertEquals(4, lines.size());
		for (String l : lines)
		{
			assertTrue("Unverified detail must render as unknown: " + l, l.endsWith(": unknown"));
			assertAsciiOnly("unverified detail", l);
		}
	}

	@Test
	public void everyRenderedPanelStringIsPlainAscii()
	{
		List<BoostRow> all = new BoostEvaluator(data).evaluate(
			TestData.player(70, Set.of()), Holdings.EMPTY, true);
		for (BoostRow r : all)
		{
			assertAsciiOnly(r.boost.id + " name", r.boost.name);
			assertAsciiOnly(r.boost.id + " status", SkillBoostsPanel.statusText(r));
			assertAsciiOnly(r.boost.id + " boostLine", SkillBoostsPanel.boostLine(r));
			if (r.obtainable)
			{
				assertAsciiOnly(r.boost.id + " obtain", SkillBoostsPanel.obtainText(r.sources));
			}
			for (String d : SkillBoostsPanel.detailLines(r.boost))
			{
				assertAsciiOnly(r.boost.id + " detail", d);
			}
			assertAsciiOnly(r.boost.id + " tooltip", SkillBoostsPanel.cardTooltip(r));
			for (String s : r.drawbacks)
			{
				assertAsciiOnly(r.boost.id + " drawback", s);
			}
			for (String s : r.unmet)
			{
				assertAsciiOnly(r.boost.id + " unmet", s);
			}
			for (String s : r.missingIngredients)
			{
				assertAsciiOnly(r.boost.id + " missing", s);
			}
			for (String s : r.unlocks)
			{
				assertAsciiOnly(r.boost.id + " unlock", s);
			}
			if (r.boost.note != null)
			{
				assertAsciiOnly(r.boost.id + " note", r.boost.note);
			}
		}
		assertAsciiOnly("empty msg", SkillBoostsPanel.emptyMessage("Slayer", 9));
	}

	private static void assertAsciiOnly(String context, String text)
	{
		for (int i = 0; i < text.length(); i++)
		{
			char c = text.charAt(i);
			assertTrue(context + " has non-ASCII char U+" + Integer.toHexString(c) + " in: " + text,
				c >= 0x20 && c <= 0x7E);
		}
	}
}
