package com.centricxmc.ultimate.economy;

/** Outcome of an economy operation. Balances are hundredths and only set on SUCCESS. */
public record TxResult(Status status, long fromBalanceAfter, long toBalanceAfter) {
    public enum Status {
        SUCCESS,
        INVALID_AMOUNT,
        INSUFFICIENT_FUNDS,
        ACCOUNT_NOT_FOUND,
        BALANCE_LIMIT,
        DUPLICATE,
        DATABASE_ERROR
    }

    public static TxResult failure(Status status) {
        return new TxResult(status, 0L, 0L);
    }

    public boolean success() {
        return status == Status.SUCCESS;
    }
}
