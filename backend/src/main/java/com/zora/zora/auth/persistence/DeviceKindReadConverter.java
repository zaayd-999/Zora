package com.zora.zora.auth.persistence;

import com.zora.zora.auth.model.DeviceKind;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

@ReadingConverter
public class DeviceKindReadConverter
        implements Converter<String, DeviceKind> {

    @Override
    public DeviceKind convert(String source) {
        return DeviceKind.valueOf(source.toUpperCase());
    }
}
