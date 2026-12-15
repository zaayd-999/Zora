package com.zora.zora.auth.mapper;

import com.zora.zora.common.mapping.Mapper;
import com.zora.zora.auth.model.User;
import com.zora.zora.auth.dto.UserResponse;


public class UserMapper implements Mapper<User, UserResponse> {

    public static UserMapper getInstance() {
        return Holder.INSTANCE;
    }

    public UserResponse toResponse(User user) {
        return new UserResponse(
            user.getId(),
            user.getUsername(),
            user.getEmail(),
            user.getCreatedAt(),
            user.getRole() == null ? "viewer" : user.getRole()
        );
    }

    private static class Holder {
        private static final UserMapper INSTANCE = new UserMapper();
    }

}
