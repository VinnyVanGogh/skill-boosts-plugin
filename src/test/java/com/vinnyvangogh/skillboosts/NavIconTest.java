package com.vinnyvangogh.skillboosts;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.awt.image.BufferedImage;
import net.runelite.client.util.ImageUtil;
import org.junit.Test;

public class NavIconTest
{
	@Test
	public void iconResourceLoads()
	{
		assertNotNull(SkillBoostsPlugin.class.getResourceAsStream("icon.png"));
		BufferedImage icon = ImageUtil.loadImageResource(SkillBoostsPlugin.class, "icon.png");
		assertNotNull(icon);
		assertEquals(48, icon.getWidth());
		assertEquals(48, icon.getHeight());
	}

	@Test
	public void sidebarIconIs16x16()
	{
		BufferedImage nav = SkillBoostsPlugin.navIcon();
		assertNotNull(nav);
		assertEquals(16, nav.getWidth());
		assertEquals(16, nav.getHeight());
	}
}
