package com.zora.zora.auth.persistence;

import com.zora.zora.auth.model.VerificationCodeType;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

@ReadingConverter
public class VerificationCodeTypeReadConverter
        implements Converter<String, VerificationCodeType> {

    @Override
    public VerificationCodeType convert(String source) {
        return VerificationCodeType.valueOf(source.toUpperCase());
    }
}

