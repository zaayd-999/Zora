package com.zora.zora.infrastructure.ssh.persistence;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.jdbc.core.mapping.JdbcValue;
import org.springframework.data.convert.WritingConverter;

import java.sql.JDBCType;
import java.util.Locale;

@WritingConverter
public class SSHKeyAlgorithmWriteConverter
        implements Converter<SSHKeyAlgorithm, JdbcValue> {

    @Override
    public JdbcValue convert(SSHKeyAlgorithm source) {
        return JdbcValue.of(
                source.name().toLowerCase(Locale.ROOT),
                JDBCType.OTHER
        );
    }
}
