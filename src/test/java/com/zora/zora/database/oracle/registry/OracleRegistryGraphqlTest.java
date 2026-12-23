package com.zora.zora.database.oracle.registry;

import com.zora.zora.auth.service.UserSessionService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext
class OracleRegistryGraphqlTest {
    @Autowired MockMvc mvc;
    @MockitoBean UserSessionService sessions;
    @MockitoBean OracleRegistryService registry;

    private final UUID session = UUID.randomUUID();
    private final UUID device = UUID.randomUUID();

    private ResultActions request(String body) throws Exception {
        var response = mvc.perform(post("/graphql").contentType(MediaType.APPLICATION_JSON)
                .cookie(new Cookie("session_id", session.toString()), new Cookie("device_id", device.toString()),
                        new Cookie("refresh_token", "test-token"))
                .content(body));
        var result = response.andReturn();
        return (result.getRequest().isAsyncStarted() ? mvc.perform(asyncDispatch(result)) : response)
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    @Test
    void containerSelectorUsesTheSessionOwner() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        when(sessions.findActiveUserId(session, device, "test-token")).thenReturn(Optional.of(owner));
        when(registry.containers(owner, id)).thenReturn(new OracleContainerCatalog("APP",
                java.util.List.of(new OracleContainerCatalog.Option("APP", "READ WRITE"))));
        request("""
                {"query":"query($serverId:ID!){oracleContainers(serverId:$serverId){current containers{name openMode}}}",
                 "variables":{"serverId":"%s"}}
                """.formatted(id))
                .andExpect(jsonPath("$.data.oracleContainers.current").value("APP"))
                .andExpect(jsonPath("$.data.oracleContainers.containers[0].name").value("APP"))
                .andExpect(jsonPath("$.data.oracleContainers.containers[0].openMode").value("READ WRITE"));
    }

    @Test
    void registryUsesTheCookieOwnerForEveryOperation() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        when(sessions.findActiveUserId(session, device, "test-token")).thenReturn(Optional.of(owner));
        var input = new OracleRegistrationInput("Test", "db.example", 1521, "orcl", "ORCL",
                "/opt/oracle", "demo", "dummy", null);
        var server = new OracleServer(id, owner, null, input.name(), input.host(), input.port(),
                input.serviceName(), input.oracleSid(), input.oracleHome(), input.username(), "dummy", 1,
                "PENDING_SETUP", Instant.EPOCH, Instant.EPOCH, null);
        when(registry.register(owner, input)).thenReturn(OracleServerView.from(server));
        when(registry.owned(owner, id)).thenReturn(server);
        when(registry.verify(owner, id)).thenReturn(OracleServerView.from(server));
        when(registry.delete(owner, id)).thenReturn(true);

        request("""
                {"query":"mutation ($input: OracleRegistrationInput!) { registerOracleServer(input: $input) { id status } }",
                 "variables":{"input":{"name":"Test","host":"db.example","port":1521,"serviceName":"orcl",
                  "oracleSid":"ORCL","oracleHome":"/opt/oracle","username":"demo","password":"dummy","sshServerId":null}}}
                """).andExpect(jsonPath("$.data.registerOracleServer.status").value("PENDING_SETUP"));
        request("""
                {"query":"query ($id: ID!) { oracleServer(id: $id) { id oracleSid } }","variables":{"id":"%s"}}
                """.formatted(id)).andExpect(jsonPath("$.data.oracleServer.oracleSid").value("ORCL"));
        request("""
                {"query":"mutation ($id: ID!) { verifyOracleServer(id: $id) { id } }","variables":{"id":"%s"}}
                """.formatted(id)).andExpect(jsonPath("$.data.verifyOracleServer.id").value(id.toString()));
        request("""
                {"query":"mutation ($id: ID!) { deleteOracleServer(id: $id) }","variables":{"id":"%s"}}
                """.formatted(id)).andExpect(jsonPath("$.data.deleteOracleServer").value(true));
        verify(registry).delete(owner, id);
    }
}
