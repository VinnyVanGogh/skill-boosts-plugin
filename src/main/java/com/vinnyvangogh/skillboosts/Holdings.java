package com.vinnyvangogh.skillboosts;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * What the account holds, by normalized item name: bank (remembered), inventory
 * and worn items merged. {@code items} counts item stacks' quantities,
 * {@code doses} counts potion doses (a Super attack(3) is 3).
 */
final class Holdings
{
	static final Holdings EMPTY = new Holdings(new HashMap<>(), new HashMap<>());

	private final Map<String, Integer> items;
	private final Map<String, Integer> doses;

	private Holdings(Map<String, Integer> items, Map<String, Integer> doses)
	{
		this.items = items;
		this.doses = doses;
	}

	/** Each map is raw item name (as in game, dose suffix included) to quantity. */
	static Holdings of(Collection<Map<String, Integer>> containers)
	{
		Map<String, Integer> items = new HashMap<>();
		Map<String, Integer> doses = new HashMap<>();
		for (Map<String, Integer> container : containers)
		{
			for (Map.Entry<String, Integer> e : container.entrySet())
			{
				int qty = e.getValue();
				if (qty <= 0)
				{
					continue;
				}
				String key = Names.normalize(e.getKey());
				items.merge(key, qty, Integer::sum);
				doses.merge(key, qty * Names.doses(e.getKey()), Integer::sum);
			}
		}
		return new Holdings(items, doses);
	}

	int items(String name)
	{
		return items.getOrDefault(Names.normalize(name), 0);
	}

	int doses(String name)
	{
		return doses.getOrDefault(Names.normalize(name), 0);
	}
}
