package com.vinnyvangogh.skillboosts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.runelite.api.Quest;
import net.runelite.api.Skill;
import org.junit.Test;

/** The bundled data file is the single source of truth, so it is validated hard. */
public class BoostDataTest
{
	private final BoostData data = TestData.real();

	private static void assertSkill(String name, String where)
	{
		assertNotNull(where + ": no skill", name);
		Skill skill = Skill.valueOf(name);
		assertTrue(where + ": OVERALL is not a skill that can be boosted", skill != Skill.OVERALL);
	}

	@Test
	public void sourceRevisionIsRecorded()
	{
		assertEquals(2, data.schema);
		assertTrue(data.source.revision > 0);
		assertTrue(data.source.url.startsWith("https://oldschool.runescape.wiki/"));
		assertNotNull(data.source.timestamp);
		assertTrue("source.note must record fetched page revisions",
			data.source.note != null && data.source.note.contains("rev "));
	}

	@Test
	public void idsAreUniqueAndFilled()
	{
		Set<String> nonItemKinds = Set.of("npc", "altar", "object", "location");
		Set<String> seen = new HashSet<>();
		for (BoostData.Boost b : data.boosts)
		{
			assertTrue("blank id", b.id != null && !b.id.isEmpty());
			assertTrue("duplicate id " + b.id, seen.add(b.id));
			assertTrue(b.id + ": name", b.name != null && !b.name.isEmpty());
			assertTrue(b.id + ": kind", b.kind != null && !b.kind.isEmpty());
			if (!nonItemKinds.contains(b.kind))
			{
				assertFalse(b.id + ": no item names", b.items.isEmpty());
			}
			assertFalse(b.id + ": no effects", b.boosts.isEmpty());
			assertNotNull(b.id + ": missing details", b.details);
			assertTrue(b.id + ": blank details.make", b.details.make != null && !b.details.make.trim().isEmpty());
			assertTrue(b.id + ": blank details.requires", b.details.requires != null && !b.details.requires.trim().isEmpty());
			assertTrue(b.id + ": blank details.where", b.details.where != null && !b.details.where.trim().isEmpty());
			assertTrue(b.id + ": blank details.how", b.details.how != null && !b.details.how.trim().isEmpty());
		}
	}

	@Test
	public void loaderRejectsMissingOrEmptyDetailFields()
	{
		Gson gson = new Gson();
		String[] badPayloads = {
			"{\"schema\":1,\"boosts\":[]}",
			"{\"schema\":2,\"boosts\":[{\"id\":\"x\",\"name\":\"X\",\"kind\":\"item\",\"items\":[\"X\"],\"boosts\":[{\"skill\":\"CRAFTING\",\"base\":1,\"pct\":0}]}]}",
			"{\"schema\":2,\"boosts\":[{\"id\":\"x\",\"name\":\"X\",\"kind\":\"item\",\"items\":[\"X\"],\"boosts\":[{\"skill\":\"CRAFTING\",\"base\":1,\"pct\":0}],\"details\":{\"requires\":\"a\",\"where\":\"b\",\"how\":\"c\",\"verified\":true}}]}",
			"{\"schema\":2,\"boosts\":[{\"id\":\"x\",\"name\":\"X\",\"kind\":\"item\",\"items\":[\"X\"],\"boosts\":[{\"skill\":\"CRAFTING\",\"base\":1,\"pct\":0}],\"details\":{\"make\":\"\",\"requires\":\"a\",\"where\":\"b\",\"how\":\"c\",\"verified\":true}}]}",
			"{\"schema\":2,\"boosts\":[{\"id\":\"x\",\"name\":\"X\",\"kind\":\"item\",\"items\":[\"X\"],\"boosts\":[{\"skill\":\"CRAFTING\",\"base\":1,\"pct\":0}],\"details\":{\"make\":\"a\",\"requires\":\"   \",\"where\":\"b\",\"how\":\"c\",\"verified\":true}}]}",
			"{\"schema\":2,\"boosts\":[{\"id\":\"x\",\"name\":\"X\",\"kind\":\"item\",\"items\":[\"X\"],\"boosts\":[{\"skill\":\"CRAFTING\",\"base\":1,\"pct\":0}],\"details\":{\"make\":\"a\",\"requires\":\"b\",\"how\":\"c\",\"verified\":true}}]}",
			"{\"schema\":2,\"boosts\":[{\"id\":\"x\",\"name\":\"X\",\"kind\":\"item\",\"items\":[\"X\"],\"boosts\":[{\"skill\":\"CRAFTING\",\"base\":1,\"pct\":0}],\"details\":{\"make\":\"a\",\"requires\":\"b\",\"where\":\"c\",\"how\":\"\",\"verified\":true}}]}"
		};
		for (int i = 0; i < badPayloads.length; i++)
		{
			boolean rejected = false;
			try
			{
				BoostDataLoader.parse(gson, new StringReader(badPayloads[i]));
			}
			catch (IOException expected)
			{
				rejected = true;
			}
			assertTrue("payload #" + i + " should have been rejected by BoostDataLoader", rejected);
		}
	}

	@Test
	public void effectsUseRealSkillsAndSaneNumbers()
	{
		for (BoostData.Boost b : data.boosts)
		{
			Set<String> skills = new HashSet<>();
			for (BoostData.Effect e : b.boosts)
			{
				assertSkill(e.skill, b.id);
				assertTrue(b.id + ": skill listed twice " + e.skill, skills.add(e.skill));
				boolean hasFormula = e.formula != null && !e.formula.isEmpty();
				assertTrue(b.id + ": base", hasFormula || e.base > 0 || e.pct > 0);
				assertTrue(b.id + ": pct", e.pct >= 0 && e.pct <= 100);
				assertTrue(b.id + ": base too big", e.base <= 40);
			}
			for (BoostData.Effect d : b.drawbacks)
			{
				assertSkill(d.skill, b.id + " drawback");
				assertTrue(b.id + ": drawback pct", d.pct >= 0 && d.pct <= 100);
			}
		}
	}

	@Test
	public void requirementsReferToRealSkillsAndQuests()
	{
		for (BoostData.Boost b : data.boosts)
		{
			for (BoostData.Level l : b.requires.levels)
			{
				assertSkill(l.skill, b.id + " requirement");
				assertTrue(b.id, l.level >= 1 && l.level <= 99);
			}
			for (String quest : b.requires.quests)
			{
				// valueOf throws if the constant is not a Quest.
				assertNotNull(Quest.valueOf(quest));
			}
		}
	}

	@Test
	public void recipesAreResolvable()
	{
		Set<String> unfinished = new HashSet<>();
		for (BoostData.Unfinished u : data.unfinished)
		{
			assertTrue(u.name.endsWith("(unf)"));
			assertTrue(u.makeLevel >= 1 && u.cleanLevel >= 1);
			assertTrue(u.grimy.toLowerCase().startsWith("grimy "));
			assertTrue("duplicate unfinished " + u.name, unfinished.add(Names.normalize(u.name)));
		}
		Set<String> madeNames = new HashSet<>();
		for (BoostData.Boost b : data.boosts)
		{
			for (String item : b.items)
			{
				madeNames.add(Names.normalize(item));
			}
		}
		for (BoostData.Boost b : data.boosts)
		{
			if (b.recipe == null)
			{
				continue;
			}
			assertSkill(b.recipe.skill, b.id + " recipe");
			assertTrue(b.id, b.recipe.level >= 1 && b.recipe.level <= 99);
			assertFalse(b.id + ": recipe without ingredients", b.recipe.ingredients.isEmpty());
			for (BoostData.Ingredient ing : b.recipe.ingredients)
			{
				assertTrue(b.id + ": ingredient qty", ing.qty >= 1);
				assertTrue(b.id + ": ingredient name", ing.item != null && !ing.item.isEmpty());
			}
		}
		// Unfinished potions only appear in Herblore recipes.
		for (BoostData.Boost b : data.boosts)
		{
			if (b.recipe == null)
			{
				continue;
			}
			for (BoostData.Ingredient ing : b.recipe.ingredients)
			{
				if (unfinished.contains(Names.normalize(ing.item)))
				{
					assertEquals(b.id, "HERBLORE", b.recipe.skill);
				}
			}
		}
	}

	@Test
	public void everyObtainableEntryHasATypedCitedSource()
	{
		Set<String> types = Set.of("drop", "shop", "spawn", "random_event", "other");
		Set<String> ids = new HashSet<>();
		for (BoostData.Boost b : data.boosts)
		{
			ids.add(b.id);
		}
		for (java.util.Map.Entry<String, List<BoostData.Obtain>> e : data.obtain.entrySet())
		{
			assertTrue("obtain entry for unknown boost " + e.getKey(), ids.contains(e.getKey()));
			assertFalse(e.getKey() + ": empty source list", e.getValue().isEmpty());
			for (BoostData.Obtain o : e.getValue())
			{
				assertTrue(e.getKey() + ": obtain type " + o.type, o.type != null && types.contains(o.type));
				assertTrue(e.getKey() + ": obtain where", o.where != null && !o.where.trim().isEmpty());
				assertTrue(e.getKey() + ": obtain url", o.url != null && o.url.startsWith("https://oldschool.runescape.wiki/w/"));
			}
		}
		assertFalse("beer must be obtainable", data.obtainFor("beer").isEmpty());
		assertFalse("strength potion must be obtainable", data.obtainFor("strength-potion").isEmpty());
	}

	@Test
	public void noObtainSourceIsAStashUnitOrEmoteClue()
	{
		// A STASH unit holds items you bring to an emote clue; it is not a reward table.
		for (java.util.Map.Entry<String, List<BoostData.Obtain>> e : data.obtain.entrySet())
		{
			for (BoostData.Obtain o : e.getValue())
			{
				String where = o.where.toLowerCase();
				assertFalse(e.getKey() + ": cites a STASH unit: " + o.where, where.contains("stash"));
				assertFalse(e.getKey() + ": cites an emote clue: " + o.where, where.contains("emote clue"));
			}
		}
		for (String id : new String[]{"infernal-pickaxe", "crystal-pickaxe", "infernal-axe", "crystal-axe", "crystal-felling-axe"})
		{
			assertTrue(id + " is only made, never obtained", data.obtainFor(id).isEmpty());
		}
	}

	@Test
	public void noSourceThatOnlyGivesAComponent()
	{
		// The Forestry Shop sells felling axe handles, not felling axes, and the Phantom Muspah drops the
		// ancient essence a saturated heart is made with, not the heart. A component's source is not the item's.
		for (java.util.Map.Entry<String, List<BoostData.Obtain>> e : data.obtain.entrySet())
		{
			for (BoostData.Obtain o : e.getValue())
			{
				String where = o.where.toLowerCase();
				assertFalse(e.getKey() + ": Forestry Shop sells only components: " + o.where, where.contains("forestry shop"));
				assertFalse(e.getKey() + ": Muspah drops only essence: " + o.where, where.contains("muspah"));
			}
		}
		for (String id : new String[]{"dragon-felling-axe", "third-age-felling-axe", "saturated-heart"})
		{
			assertTrue(id + " is only made, never obtained", data.obtain.get(id) == null);
		}
	}

	@Test
	public void unverifiedSourcesAreNotObtainable()
	{
		BoostData d = new BoostData();
		BoostData.Obtain yes = new BoostData.Obtain();
		yes.type = "shop";
		yes.where = "Checked shop";
		yes.verified = true;
		BoostData.Obtain no = new BoostData.Obtain();
		no.type = "shop";
		no.where = "Unchecked shop";
		no.verified = false;
		d.obtain.put("mixed", java.util.Arrays.asList(yes, no));
		d.obtain.put("unchecked", java.util.Collections.singletonList(no));

		assertEquals(java.util.Collections.singletonList(yes), d.obtainFor("mixed"));
		assertTrue(d.obtainFor("unchecked").isEmpty());
		assertTrue(d.obtainFor("absent").isEmpty());
	}

	@Test
	public void unlocksAreOrderedAndInRange()
	{
		for (java.util.Map.Entry<String, List<BoostData.Unlock>> e : data.unlocks.entrySet())
		{
			assertSkill(e.getKey(), "unlocks");
			int last = 0;
			for (BoostData.Unlock u : e.getValue())
			{
				assertTrue(e.getKey() + " level " + u.level, u.level > last && u.level <= 99);
				assertTrue(e.getKey(), u.text != null && !u.text.isEmpty());
				last = u.level;
			}
		}
	}

	@Test
	public void coversEveryWikiSkillAndCoverageDoc() throws IOException
	{
		Set<String> covered = new HashSet<>(SkillBoostsPlugin.skillsWithBoosts(data));
		Path coveragePath = Paths.get("docs", "boost-coverage.md");
		assertTrue("docs/boost-coverage.md must exist", Files.exists(coveragePath));
		String coverageDoc = new String(Files.readAllBytes(coveragePath), StandardCharsets.UTF_8);

		for (Skill skill : Skill.values())
		{
			assertTrue(skill.name() + " has no boosts in boosts.json", covered.contains(skill.name()));
			String title = BoostEvaluator.title(skill.name());
			assertTrue("docs/boost-coverage.md missing row for " + title,
				coverageDoc.contains("| " + title + " |"));
		}
	}

	@Test
	public void craftingIncludesEveryBoostFromWikiSubpage()
	{
		BoostEvaluator evaluator = new BoostEvaluator(data);
		List<BoostRow> rows = evaluator.evaluate(TestData.player(60, Set.of()), Holdings.EMPTY, true);
		Set<String> craftingIds = new HashSet<>();
		for (BoostRow r : rows)
		{
			if ("CRAFTING".equals(r.skill))
			{
				craftingIds.add(r.boost.id);
			}
		}
		assertTrue("Crafting must list at least 3 boosts, got: " + craftingIds, craftingIds.size() >= 3);
		assertTrue("Crafting missing crafting-cape: " + craftingIds, craftingIds.contains("crafting-cape"));
		assertTrue("Crafting missing poison-chalice: " + craftingIds, craftingIds.contains("poison-chalice"));
		assertTrue("Crafting missing mushroom-pie: " + craftingIds, craftingIds.contains("mushroom-pie"));
		assertTrue("Crafting missing spicy-stew-orange: " + craftingIds, craftingIds.contains("spicy-stew-orange"));
	}

	@Test
	public void relevantNamesCoverEveryBoostItemAndIngredient()
	{
		Set<String> names = SkillBoostsPlugin.relevantNames(data);
		assertTrue(names.contains("super attack"));
		assertTrue(names.contains("vial of water"));
		assertTrue(names.contains("grimy irit leaf"));
		assertTrue(names.contains("irit potion (unf)"));
		assertTrue(names.contains("raw wild pie"));
	}
}
