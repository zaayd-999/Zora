package com.zora.zora.auth.persistence;

import com.zora.zora.auth.model.DeviceKind;
import com.zora.zora.auth.model.VerificationCodeType;
import org.junit.jupiter.api.Test;

import java.sql.JDBCType;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuthEnumConvertersTests {
    @Test
    void convertersMatchExistingLowercasePostgresEnums() {
        var device = new DeviceKindWriteConverter().convert(DeviceKind.OTHER);
        var recovery = new VerificationCodeTypeWriteConverter()
                .convert(VerificationCodeType.PASSWORD_RECOVERY);

        assertEquals("other", device.getValue());
        assertEquals(JDBCType.OTHER, device.getJdbcType());
        assertEquals(DeviceKind.OTHER, new DeviceKindReadConverter().convert("other"));
        assertEquals("password_recovery", recovery.getValue());
        assertEquals(JDBCType.OTHER, recovery.getJdbcType());
        assertEquals(VerificationCodeType.PASSWORD_RECOVERY,
                new VerificationCodeTypeReadConverter().convert("password_recovery"));
    }
}
