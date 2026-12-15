package com.zora.zora.common.provider;

public interface FactoryProvider<K, V> {
    V getFactory(K key);
}
