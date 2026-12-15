package com.zora.zora.infrastructure.ssh.persistence;

import com.zora.zora.infrastructure.ssh.enums.SSHKeyAlgorithm;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;

import java.util.Locale;

@ReadingConverter
public class SSHKeyAlgorithmReadConverter
        implements Converter<String, SSHKeyAlgorithm> {

    @Override
    public SSHKeyAlgorithm convert(String source) {
        return SSHKeyAlgorithm.valueOf(
                source.toUpperCase(Locale.ROOT)
        );
    }
}
