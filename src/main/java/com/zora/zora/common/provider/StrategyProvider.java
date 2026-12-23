package com.zora.zora.common.provider;

public interface StrategyProvider<E extends Enum<E>,S> {
    S getStrategy(E key);
}
