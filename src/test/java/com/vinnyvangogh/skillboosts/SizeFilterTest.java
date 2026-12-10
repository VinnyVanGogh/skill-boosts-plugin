package com.vinnyvangogh.skillboosts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.Test;

/** Boost-size dropdown only offers real sizes; +N is "N or more" at the current level; unlocks never list gear. */
public class SizeFilterTest
{
	private static final String[] GEAR_WORDS = {
		"weapon", "armour", "crossbow", "whip", "rapier", "godsword", "cape", "pickaxe", "axe", "harpoon",
		"blowpipe", "trident", "shadow", "karil", "assembler", "twisted", "tools", "barrows", "torva", "justiciar"
	};

	private final BoostData data = TestData.real();
	private final BoostEvaluator evaluator = new BoostEvaluator(data);

	private List<BoostRow> rows(PlayerState p)
	{
		return evaluator.evaluate(p, TestData.held(), true);
	}

	@Test
	public void attackOffersOnlySizesAttackBoostsGive()
	{
		List<BoostRow> rows = rows(TestData.player(60, Set.of()));
		List<String> choices = SkillBoostsPanel.sizeChoices(rows, "Attack");
		assertEquals(SkillBoostsPanel.ANY_BOOST, choices.get(0));
		for (BoostRow r : rows)
		{
			if (r.skill.equals("ATTACK") && r.amount > 0)
			{
				assertTrue(choices.contains("+" + r.amount));
			}
		}
		// Attack potion at 60 gives 3 + 6 = 9; super attack gives 5 + 9 = 14.
		assertTrue(choices.contains("+9"));
		assertTrue(choices.contains("+14"));
		assertEquals(choices.size() - 1,
			rows.stream().filter(r -> r.skill.equals("ATTACK") && r.amount > 0).mapToInt(r -> r.amount).distinct().count());
	}

	@Test
	public void agilityHasNoPlus15OrPlus20()
	{
		List<String> choices = SkillBoostsPanel.sizeChoices(rows(TestData.player(60, Set.of())), "Agility");
		assertFalse(choices.toString(), choices.contains("+15"));
		assertFalse(choices.toString(), choices.contains("+20"));
		assertTrue(choices.size() > 1);
	}

	@Test
	public void rangingPotionCountsUnderPlus5AtRanged60ButNotAtRanged9()
	{
		BoostData.Boost potion = TestData.boost(data, "ranging-potion");
		BoostRow at60 = rowFor(rows(TestData.player(60, Set.of())), potion.id);
		assertEquals(10, at60.amount);
		BoostRow at9 = rowFor(rows(TestData.player(60, Set.of(), "RANGED", 9)), potion.id);
		assertEquals(4, at9.amount);

		assertTrue(shows(rows(TestData.player(60, Set.of())), potion.id, 5));
		assertFalse(shows(rows(TestData.player(60, Set.of(), "RANGED", 9)), potion.id, 5));
		// "+N" means N or higher: +4 still shows it at Ranged 9.
		assertTrue(shows(rows(TestData.player(60, Set.of(), "RANGED", 9)), potion.id, 4));
	}

	@Test
	public void noUnlockListNamesEquipment()
	{
		for (java.util.Map.Entry<String, List<BoostData.Unlock>> e : data.unlocks.entrySet())
		{
			for (BoostData.Unlock u : e.getValue())
			{
				String text = u.text.toLowerCase(Locale.ROOT);
				for (String word : GEAR_WORDS)
				{
					assertFalse(e.getKey() + " unlock names gear (" + word + "): " + u.text, text.contains(word));
				}
			}
		}
		for (String combat : new String[] {"ATTACK", "STRENGTH", "DEFENCE", "RANGED"})
		{
			assertFalse(combat + " unlocks are all equipment", data.unlocks.containsKey(combat));
		}
	}

	@Test
	public void noRowUnlocksEquipmentAtAnyLevel()
	{
		for (int level : new int[] {1, 40, 60, 80, 99})
		{
			for (BoostRow r : rows(TestData.player(level, Set.of())))
			{
				for (String u : r.unlocks)
				{
					String text = u.toLowerCase(Locale.ROOT);
					for (String word : GEAR_WORDS)
					{
						assertFalse(r.boost.id + " " + u, text.contains(word));
					}
				}
			}
		}
	}

	private static BoostRow rowFor(List<BoostRow> rows, String id)
	{
		for (BoostRow r : rows)
		{
			if (r.boost.id.equals(id))
			{
				return r;
			}
		}
		throw new AssertionError("no row " + id);
	}

	private static boolean shows(List<BoostRow> rows, String id, int min)
	{
		for (BoostRow r : SkillBoostsPanel.filterAndSort(rows, "Ranged", StatusFilter.ALL, "", min))
		{
			if (r.boost.id.equals(id))
			{
				return true;
			}
		}
		return false;
	}
}
