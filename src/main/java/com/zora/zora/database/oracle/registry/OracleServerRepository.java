package com.zora.zora.database.oracle.registry;
import java.util.*;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.jdbc.repository.query.*;
import org.springframework.data.repository.query.Param;
public interface OracleServerRepository extends CrudRepository<OracleServer,UUID> {
 Optional<OracleServer> findByIdAndUserId(UUID id, UUID userId);
 List<OracleServer> findAllByUserId(UUID userId);
 @Modifying @Query("UPDATE public.servers_oracle SET status='VERIFIED', verified_at=now(), updated_at=now() WHERE id=:id AND user_id=:user")
 int markVerified(@Param("id") UUID id,@Param("user") UUID user);
 @Modifying @Query("DELETE FROM public.servers_oracle WHERE id=:id AND user_id=:user")
 int deleteOwned(@Param("id") UUID id,@Param("user") UUID user);
}
