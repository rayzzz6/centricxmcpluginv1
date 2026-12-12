package com.centricxmc.ultimate.command;

import java.util.List;
import java.util.Locale;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

final class TabHelper {
    private TabHelper() {}

    static List<String> filter(Iterable<String> options, String typed) {
        String t = typed.toLowerCase(Locale.ROOT);
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String o : options) {
            if (o.toLowerCase(Locale.ROOT).startsWith(t)) {
                out.add(o);
            }
        }
        return out;
    }

    static List<String> players(String typed) {
        return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), typed);
    }
}
