package com.zora.zora.common.provider;

public interface FactoryProvider<E extends Enum<E>,F> {
    F getFactory(E key);
}
