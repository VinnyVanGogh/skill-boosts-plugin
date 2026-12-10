package com.vinnyvangogh.skillboosts;

import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.Range;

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

	/** Frozen keyName. Default 7 keeps the button where earlier versions put it. */
	@ConfigItem(
		keyName = "sidebarPosition",
		name = "Sidebar position",
		description = "Where the Skill Boosts button sits in the sidebar. Lower numbers sit nearer the top; other plugins use values from about 0 to 20",
		position = 2
	)
	@Range(min = 0, max = 100)
	default int sidebarPosition()
	{
		return 7;
	}
}
