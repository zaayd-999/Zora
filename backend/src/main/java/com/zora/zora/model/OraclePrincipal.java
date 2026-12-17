package com.zora.zora.model;

import java.util.List;

public record OraclePrincipal(String name, Kind kind, String accountStatus,
                              boolean editable, List<String> roles,
                              List<String> privileges, List<String> revocablePrivileges) {
    public enum Kind { USER, ROLE }
    public enum Action { LOCK, UNLOCK, RESET_PASSWORD, GRANT_PRIVILEGE, REVOKE_PRIVILEGE }
}
