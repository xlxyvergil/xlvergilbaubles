package com.xlxyvergil.xlvergilbaubles.defense;

import java.util.ArrayDeque;
import java.util.Deque;

/** Identity-scoped exemption for the server's normal player removal operation. */
public final class PlayerRemovalScope {
    private static final ThreadLocal<Deque<Object>> PLAYERS = ThreadLocal.withInitial(ArrayDeque::new);

    private PlayerRemovalScope() {}

    public static void run(Object player, Runnable action) {
        Deque<Object> players = PLAYERS.get();
        players.push(player);
        try {
            action.run();
        } finally {
            players.pop();
            if (players.isEmpty()) PLAYERS.remove();
        }
    }

    public static boolean blocks(Object player, boolean active, boolean killed) {
        if (!active || !killed) return false;
        Deque<Object> players = PLAYERS.get();
        try {
            for (Object scoped : players) if (scoped == player) return false;
            return true;
        } finally {
            if (players.isEmpty()) PLAYERS.remove();
        }
    }
}
