package com.centricxmc.ultimate.economy;

import java.util.UUID;

/** One ledger row. {@code from}/{@code to} are null for the "system" side. */
public record TxRecord(long id, String ref, String type, UUID from, UUID to, long amount, String note, long createdAt) {}
