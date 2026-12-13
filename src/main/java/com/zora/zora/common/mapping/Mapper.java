package com.zora.zora.common.mapping;

public interface Mapper<K,V> {
    
    V toResponse(K key);

}
