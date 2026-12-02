package com.zora.zora.config;

import com.zora.zora.model.User;
import com.zora.zora.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SecurityConfigTests {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserDetailsService userDetailsService =
            new SecurityConfig().userDetailsService(userRepository);

    @Test
    void loadsUserDetailsByUsername() {
        User user = user("alice", "encoded-password");
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));

        UserDetails details = userDetailsService.loadUserByUsername("alice");

        assertEquals("alice", details.getUsername());
        assertEquals("encoded-password", details.getPassword());
        assertEquals("ROLE_USER", details.getAuthorities().iterator().next().getAuthority());
    }

    @Test
    void loadsUserDetailsByNormalizedEmail() {
        User user = user("alice", "encoded-password");
        when(userRepository.findByUsername("ALICE@EXAMPLE.COM")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Optional.of(user));

        UserDetails details = userDetailsService.loadUserByUsername(" ALICE@EXAMPLE.COM ");

        assertEquals("alice", details.getUsername());
        verify(userRepository).findByEmail("alice@example.com");
    }

    @Test
    void throwsWhenUserDoesNotExist() {
        when(userRepository.findByUsername("missing")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("missing")).thenReturn(Optional.empty());

        assertThrows(
                UsernameNotFoundException.class,
                () -> userDetailsService.loadUserByUsername("missing")
        );
    }

    private static User user(String username, String passwordHash) {
        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(passwordHash);
        return user;
    }
}
