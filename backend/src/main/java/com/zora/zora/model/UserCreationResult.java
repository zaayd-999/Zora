package com.zora.zora.model;

import java.util.List;

public record UserCreationResult(
        String username,
        boolean created,
        boolean sessionAccessGranted,
        List<String> grantedPrivileges,
        List<String> failedPrivileges,
        String message
) {
}
