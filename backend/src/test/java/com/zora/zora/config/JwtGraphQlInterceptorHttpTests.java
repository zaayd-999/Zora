package com.zora.zora.config;

import com.zora.zora.model.User;
import com.zora.zora.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class JwtGraphQlInterceptorHttpTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Test
    void protectedGraphQlOperationsRequireAnAccessToken() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/graphql")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"query Protected { __typename }"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].extensions.code").value("UNAUTHENTICATED"));
    }

    @Test
    void validAccessTokenIsAcceptedAndRefreshTokenIsRejected() throws Exception {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername("test-user");
        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);

        mockMvc.perform(MockMvcRequestBuilders.post("/graphql")
                        .header("Authorization", "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"query Protected { __typename }"}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(MockMvcRequestBuilders.post("/graphql")
                        .header("Authorization", "Bearer " + refreshToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"query Protected { __typename }"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errors[0].extensions.code").value("UNAUTHENTICATED"));
    }

    @Test
    void loginMutationRemainsPublic() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.post("/graphql")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"query":"mutation Login($input: LoginInput!) { login(input: $input) { accessToken } }",
                                 "operationName":"Login",
                                 "variables":{"input":{"usernameOrEmail":"missing-user","password":"wrong-password"}}}
                                """))
                .andExpect(status().isOk());
    }

    @Test
    void deniesUnconfiguredHttpEndpoints() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get("/unconfigured"))
                .andExpect(status().isForbidden());
    }
}
