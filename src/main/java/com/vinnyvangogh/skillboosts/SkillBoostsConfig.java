package com.vinnyvangogh.skillboosts;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;

/**
 * Settings for Skill Boosts.
 *
 * <p>The group name and every {@code keyName} below are frozen once a version
 * is live on the Plugin Hub: renaming one silently resets that setting for
 * every user who has it. Choose them as if they were permanent, because they
 * are.
 */
@ConfigGroup(SkillBoostsConfig.GROUP)
public interface SkillBoostsConfig extends Config
{
	/** Frozen. See the class javadoc. */
	String GROUP = "skill-boosts";

	@ConfigItem(
		keyName = "showMinigameBoosts",
		name = "Minigame-only boosts",
		description = "Also list boosts that only work in a minigame or raid (Nightmare Zone, Chambers of Xeric, Tombs of Amascut, Soul Wars)",
		position = 0
	)
	default boolean showMinigameBoosts()
	{
		return false;
	}

	@ConfigItem(
		keyName = "shareWithPlugins",
		name = "Share with other plugins",
		description = "Answer other plugins' requests and broadcast what you have, can make or can get when your bank or inventory changes (PluginMessage namespace 'skill-boosts')",
		position = 1
	)
	default boolean shareWithPlugins()
	{
		return true;
	}
}
