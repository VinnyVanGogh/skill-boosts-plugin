package com.vinnyvangogh.skillboosts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

/** The PluginMessage payloads are an API other plugins code against: pin their shape. */
public class BoostMessagesTest
{
	private final BoostData data = TestData.real();
	private final BoostEvaluator evaluator = new BoostEvaluator(data);

	@SuppressWarnings("unchecked")
	private static List<Map<String, Object>> list(Map<String, Object> payload, String key)
	{
		return (List<Map<String, Object>>) payload.get(key);
	}

	@Test
	public void boostsPayloadListsEveryBoostWithFormulaAndRequirements()
	{
		Map<String, Object> payload = BoostMessages.boosts(data);
		assertEquals(data.source.revision, payload.get("sourceRevision"));
		List<Map<String, Object>> boosts = list(payload, "boosts");
		assertEquals(data.boosts.size(), boosts.size());

		Map<String, Object> sa = boosts.stream().filter(m -> m.get("id").equals("super-attack")).findFirst().get();
		assertEquals("Super attack", sa.get("name"));
		assertEquals("potion", sa.get("kind"));
		assertNull(sa.get("where"));
		Map<String, Object> effect = list(sa, "effects").get(0);
		assertEquals("ATTACK", effect.get("skill"));
		assertEquals(5, effect.get("base"));
		assertEquals(15, effect.get("percent"));

		Map<String, Object> pick = boosts.stream().filter(m -> m.get("id").equals("crystal-pickaxe")).findFirst().get();
		@SuppressWarnings("unchecked")
		Map<String, Object> req = (Map<String, Object>) pick.get("requirements");
		assertEquals(List.of("SONG_OF_THE_ELVES"), req.get("quests"));
		assertEquals(2, ((List<?>) req.get("levels")).size());
	}

	@Test
	public void availableLeavesOutLockedBoostsAndCarriesTheResultingLevel()
	{
		PlayerState p = TestData.player(60, Set.of(), "ATTACK", 70);
		List<BoostRow> rows = evaluator.evaluate(p, TestData.held("Super attack(4)", 1), false);
		List<Map<String, Object>> out = list(BoostMessages.available(rows), "boosts");
		assertTrue(out.stream().noneMatch(m -> m.get("status").equals("LOCKED")));
		Map<String, Object> sa = out.stream()
			.filter(m -> m.get("id").equals("super-attack") && m.get("skill").equals("ATTACK")).findFirst().get();
		assertEquals("HAVE", sa.get("status"));
		assertEquals(70, sa.get("levelNow"));
		assertEquals(15, sa.get("amount"));
		assertEquals(85, sa.get("levelAfter"));
		assertEquals(4, sa.get("held"));
	}

	@Test
	public void bestForPicksHeldOverMakeableOverObtainableThenSmallestSufficient()
	{
		// Attack 70, target 80: super attack (+15 -> 85) is held, combat potion (+10 -> 80) is only makeable.
		PlayerState p = TestData.player(60, Set.of(), "ATTACK", 70, "HERBLORE", 60);
		Holdings held = TestData.held("Super attack(4)", 1, "Harralander potion (unf)", 1, "Goat horn dust", 1);
		List<BoostRow> rows = evaluator.evaluate(p, held, false);
		Map<String, Object> best = BoostMessages.bestFor(rows, "ATTACK", 80);
		assertEquals(true, best.get("found"));
		@SuppressWarnings("unchecked")
		Map<String, Object> boost = (Map<String, Object>) best.get("boost");
		assertEquals("super-attack", boost.get("id"));
		assertEquals("HAVE", boost.get("status"));
		assertFalse(list(best, "alternatives").isEmpty());
		assertEquals("combat-potion", list(best, "alternatives").stream()
			.filter(m -> m.get("status").equals("CAN_MAKE")).findFirst().get().get("id"));
	}

	@Test
	public void bestForPrefersTheSmallestBoostThatReachesTheTarget()
	{
		// Nothing held and nothing makeable: among obtainable boosts, the smallest that still reaches 74.
		PlayerState p = TestData.player(1, Set.of(), "ATTACK", 70, "HERBLORE", 99);
		List<BoostRow> rows = evaluator.evaluate(p, Holdings.EMPTY, false);
		Map<String, Object> best = BoostMessages.bestFor(rows, "ATTACK", 74);
		@SuppressWarnings("unchecked")
		Map<String, Object> boost = (Map<String, Object>) best.get("boost");
		assertEquals(Status.CAN_GET.name(), boost.get("status"));
		// Blood pint is the smallest Attack boost that still reaches 74: 2 + 4% of 70 = +4.
		assertEquals("blood-pint", boost.get("id"));
		assertEquals(4, ((Number) boost.get("amount")).intValue());
	}

	@Test
	public void bestForReportsWhenNothingReachesTheTarget()
	{
		PlayerState p = TestData.player(60, Set.of(), "ATTACK", 70);
		Map<String, Object> best = BoostMessages.bestFor(evaluator.evaluate(p, Holdings.EMPTY, false), "ATTACK", 99);
		assertEquals(false, best.get("found"));
		assertNull(best.get("boost"));
		assertTrue(list(best, "alternatives").isEmpty());
	}
}
