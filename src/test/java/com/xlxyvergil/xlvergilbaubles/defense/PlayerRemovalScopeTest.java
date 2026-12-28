package com.xlxyvergil.xlvergilbaubles.defense;

public final class PlayerRemovalScopeTest {
    private static void check(boolean condition) {
        if (!condition) throw new AssertionError();
    }

    @org.junit.Test
    public void exemptsOnlyScopedPlayersAndRestoresAfterFailure() {
        Object player = new Object();
        Object other = new Object();
        check(PlayerRemovalScope.blocks(player, true, true));
        check(!PlayerRemovalScope.blocks(player, false, true));
        check(!PlayerRemovalScope.blocks(player, true, false));
        PlayerRemovalScope.run(player, () -> {
            check(!PlayerRemovalScope.blocks(player, true, true));
            check(PlayerRemovalScope.blocks(other, true, true));
            PlayerRemovalScope.run(other, () -> {
                check(!PlayerRemovalScope.blocks(player, true, true));
                check(!PlayerRemovalScope.blocks(other, true, true));
            });
            check(PlayerRemovalScope.blocks(other, true, true));
        });
        check(PlayerRemovalScope.blocks(player, true, true));
        try {
            PlayerRemovalScope.run(player, () -> { throw new IllegalStateException(); });
            throw new AssertionError("exception was swallowed");
        } catch (IllegalStateException expected) {
            check(PlayerRemovalScope.blocks(player, true, true));
        }
    }
}
