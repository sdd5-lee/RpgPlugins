package org.Economy.economyCorePlugin;

import java.util.UUID;

public interface IEconomyProvider {
    long getBalance(UUID uuid);
    void deposit(UUID uuid, long amount);
    boolean withdraw(UUID uuid, long amount);
}