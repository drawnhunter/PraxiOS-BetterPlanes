package de.praxios.planes.core.ui;

import org.bukkit.Sound;
import org.bukkit.entity.Player;

public final class SoundPalette {
    private SoundPalette() { }

    public static void click(Player player) { player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.45f, 1.25f); }
    public static void success(Player player) { player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.55f, 1.35f); }
    public static void error(Player player) { player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.45f, 0.75f); }
    public static void engine(Player player, boolean on) { player.playSound(player.getLocation(), Sound.BLOCK_PISTON_EXTEND, 0.5f, on ? 1.4f : 0.7f); }
}
