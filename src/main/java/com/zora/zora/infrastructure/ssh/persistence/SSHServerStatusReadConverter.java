package com.zora.zora.infrastructure.ssh.persistence;

import com.zora.zora.infrastructure.ssh.enums.SSHServerStatus;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

import java.util.Locale;

@ReadingConverter
public class SSHServerStatusReadConverter implements Converter<String, SSHServerStatus> {

    @Override
    public SSHServerStatus convert(String source) {
        return SSHServerStatus.valueOf(
            source.toUpperCase(Locale.ROOT)
        );
    }
}
