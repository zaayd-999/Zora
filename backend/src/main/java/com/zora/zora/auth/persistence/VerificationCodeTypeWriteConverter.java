package com.zora.zora.auth.persistence;

import com.zora.zora.auth.model.VerificationCodeType;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.jdbc.core.mapping.JdbcValue;
import org.springframework.data.convert.WritingConverter;

import java.sql.JDBCType;
import java.util.Locale;



@WritingConverter
public class VerificationCodeTypeWriteConverter
        implements Converter<VerificationCodeType, JdbcValue> {

    @Override
    public JdbcValue convert(VerificationCodeType source) {
        return JdbcValue.of(
            source.name().toLowerCase(Locale.ROOT), JDBCType.OTHER);
    }
}
