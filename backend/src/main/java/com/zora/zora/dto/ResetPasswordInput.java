package com.zora.zora.dto;

public record ResetPasswordInput(String usernameOrEmail, String code, String password) {
}
