package com.zora.zora.infrastructure.ssh.persistence;

import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.jdbc.core.mapping.JdbcValue;
import org.springframework.data.convert.WritingConverter;

import java.sql.JDBCType;

@WritingConverter
public class SSHServerStatusWriteConverter implements Converter<SSHServerStatus, JdbcValue> {
    @Override
    public JdbcValue convert(SSHServerStatus source) {
        return JdbcValue.of(
            source.name().toLowerCase(), JDBCType.OTHER);
    }
}
