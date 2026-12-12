package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import com.centricxmc.ultimate.economy.AccountInfo;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Resolves a typed player name to an account (online players first, then known offline accounts). */
final class Lookup {
    /** Java names plus Floodgate-prefixed Bedrock names (leading '.'). */
    private static final Pattern NAME = Pattern.compile("^[.A-Za-z0-9_]{1,32}$");

    private Lookup() {}

    static boolean validName(String s) {
        return s != null && NAME.matcher(s).matches();
    }

    static CompletableFuture<Optional<AccountInfo>> account(CentricXMCPlugin plugin, String name) {
        if (!validName(name)) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return plugin.economy().balanceOf(online.getUniqueId())
                    .thenApply(b -> b.map(bal -> new AccountInfo(online.getUniqueId(), online.getName(), bal)));
        }
        return plugin.economy().findByName(name);
    }
}
