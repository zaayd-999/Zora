package com.zora.zora.common.provider;

public interface StrategyProvider<K, V> {
    V getStrategy(K key);
}
