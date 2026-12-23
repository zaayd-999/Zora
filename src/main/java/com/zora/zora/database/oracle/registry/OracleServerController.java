package com.zora.zora.database.oracle.registry;
import java.security.Principal;
import org.springframework.graphql.data.method.annotation.ContextValue;
import java.util.*;
import org.springframework.stereotype.Controller;
import org.springframework.graphql.data.method.annotation.*;
@Controller public class OracleServerController {
 private final OracleRegistryService service; public OracleServerController(OracleRegistryService service){this.service=service;}
 @QueryMapping public List<OracleServerView> oracleServers(@ContextValue("sessionPrincipal") Principal p){return service.list(AuthenticatedUser.id(p));}
 @QueryMapping
 public OracleContainerCatalog oracleContainers(@Argument("serverId") UUID serverId,
         @ContextValue("sessionPrincipal") Principal principal) throws Exception {
     return service.containers(AuthenticatedUser.id(principal), serverId);
 }
 @QueryMapping public OracleServerView oracleServer(@Argument("id") String id,@ContextValue("sessionPrincipal") Principal p){return OracleServerView.from(service.owned(AuthenticatedUser.id(p),UUID.fromString(id)));}
 @MutationMapping public OracleServerView registerOracleServer(@Argument("input") OracleRegistrationInput input,@ContextValue("sessionPrincipal") Principal p)throws Exception{return service.register(AuthenticatedUser.id(p),input);}
 @MutationMapping public OracleServerView verifyOracleServer(@Argument("id") String id,@ContextValue("sessionPrincipal") Principal p)throws Exception{return service.verify(AuthenticatedUser.id(p),UUID.fromString(id));}
 @MutationMapping public boolean deleteOracleServer(@Argument("id") String id,@ContextValue("sessionPrincipal") Principal p){return service.delete(AuthenticatedUser.id(p),UUID.fromString(id));}
}
