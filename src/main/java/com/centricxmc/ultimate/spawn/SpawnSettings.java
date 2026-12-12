package com.centricxmc.ultimate.spawn;

public record SpawnSettings(
        String world, double x, double y, double z, float yaw, float pitch,
        boolean teleportFirstJoin, boolean teleportEveryJoin, boolean teleportOnRespawn,
        boolean protect, boolean peaceful) {}
