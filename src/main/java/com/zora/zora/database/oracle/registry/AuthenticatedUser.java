package com.zora.zora.database.oracle.registry;
import java.security.Principal;
import java.util.UUID;
public final class AuthenticatedUser {private AuthenticatedUser(){} public static UUID id(Principal p){if(p==null)throw new SecurityException("Authentication required");try{return UUID.fromString(p.getName());}catch(IllegalArgumentException e){throw new SecurityException("Authenticated principal must contain user UUID");}}}
