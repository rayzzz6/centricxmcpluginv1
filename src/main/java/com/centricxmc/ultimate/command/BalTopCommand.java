package com.centricxmc.ultimate.command;

import com.centricxmc.ultimate.CentricXMCPlugin;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

/** /baltop [page] */
public final class BalTopCommand implements CommandExecutor {
    private final CentricXMCPlugin plugin;

    public BalTopCommand(CentricXMCPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        var msg = plugin.messages();
        var eco = plugin.economy();
        if (!sender.hasPermission("centricxmc.economy.baltop")) {
            msg.send(sender, "general.no-permission");
            return true;
        }
        int page = 1;
        if (args.length > 0) {
            try {
                page = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                msg.send(sender, "general.usage", "usage", "/baltop [page]");
                return true;
            }
        }
        final int pageSize = eco.settings().baltopPageSize();
        final int wanted = Math.max(1, Math.min(page, 10_000));
        eco.countAccounts().thenCompose(count -> {
            int pages = (int) Math.max(1, (count + pageSize - 1) / pageSize);
            int p = Math.min(wanted, pages);
            return eco.top((p - 1) * pageSize, pageSize).thenApply(list -> new Object[] {p, pages, list});
        }).whenComplete((res, err) -> plugin.sync(() -> {
            if (err != null) {
                msg.send(sender, "general.database-error");
                return;
            }
            int p = (Integer) res[0];
            int pages = (Integer) res[1];
            @SuppressWarnings("unchecked")
            List<com.centricxmc.ultimate.economy.AccountInfo> list = (List<com.centricxmc.ultimate.economy.AccountInfo>) res[2];
            if (list.isEmpty()) {
                msg.send(sender, "economy.baltop-empty");
                return;
            }
            sender.sendMessage(msg.get("economy.baltop-header", "page", String.valueOf(p), "pages", String.valueOf(pages)));
            int rank = (p - 1) * pageSize;
            for (var acc : list) {
                rank++;
                sender.sendMessage(msg.get("economy.baltop-line", "rank", String.valueOf(rank),
                        "player", acc.name(), "balance", eco.format(acc.balance())));
            }
        }));
        return true;
    }
}
