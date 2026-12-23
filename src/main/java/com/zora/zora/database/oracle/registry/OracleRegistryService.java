package com.zora.zora.database.oracle.registry;
import com.zora.zora.common.error.ApiException;
import org.springframework.graphql.execution.ErrorType;
import java.util.*;
import java.time.Instant;
import java.sql.*;
import org.springframework.stereotype.Service;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
@Service public class OracleRegistryService {
 private final OracleServerRepository repo; private final JdbcAggregateTemplate aggregate; private final JdbcTemplate jdbc; private final OraclePasswordCipher cipher;
 public OracleRegistryService(OracleServerRepository repo,JdbcAggregateTemplate aggregate,JdbcTemplate jdbc,OraclePasswordCipher cipher){this.repo=repo;this.aggregate=aggregate;this.jdbc=jdbc;this.cipher=cipher;}
 public OracleServer owned(UUID user,UUID id){return repo.findByIdAndUserId(id,user).orElseThrow(()->new IllegalArgumentException("Oracle server not found"));}
 private String check(String s,String pattern){if(s==null||!s.matches(pattern))throw new IllegalArgumentException("Invalid Oracle registration field");return s;}
 public OracleServerView register(UUID user,OracleRegistrationInput i)throws Exception {
  String name=check(i.name(),"[^\\p{Cntrl}]{1,100}"); String host=check(i.host(),"[A-Za-z0-9.-]{1,255}");String service=check(i.serviceName(),"[A-Za-z0-9_.-]{1,128}");String sid=check(i.oracleSid(),"[A-Za-z0-9_]{1,128}");String home=check(i.oracleHome(),"/[A-Za-z0-9_./-]{1,511}");String username=check(i.username(),"[A-Za-z0-9_$#]{1,128}");String password=i.password();if(password==null||password.isEmpty()||password.length()>1024)throw new IllegalArgumentException("Invalid password");int port=i.port()==null?1521:i.port();if(port<1||port>65535)throw new IllegalArgumentException("Invalid port");UUID ssh=i.sshServerId()==null?null:UUID.fromString(i.sshServerId());if(ssh!=null&&!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM public.servers_ssh WHERE id=? AND user_id=? AND status IN ('pending_setup','verified'))",Boolean.class,ssh,user)))throw new IllegalArgumentException("SSH server not found or unavailable");UUID id=UUID.randomUUID();Instant now=Instant.now();return OracleServerView.from(aggregate.insert(new OracleServer(id,user,ssh,name,host,port,service,sid,home,username,cipher.encrypt(user,id,password),1,"PENDING_SETUP",now,now,null)));
 }
 public List<OracleServerView> list(UUID user){return repo.findAllByUserId(user).stream().map(OracleServerView::from).toList();}
 public OracleContainerCatalog containers(UUID user, UUID id) throws Exception {
     try (Connection connection = connect(user, id)) {
         return OracleContainerCatalog.read(connection);
     } catch (SQLException ex) {
         String message = switch (ex.getErrorCode()) {
             case 1017, 28000, 28001 -> "Oracle rejected the saved account. Check the credentials and account status.";
             case 12514 -> "The Oracle listener does not recognize the registered service name.";
             default -> "Could not discover containers. Verify the Oracle connection and retry.";
         };
         throw new ApiException(message, "ORACLE_DISCOVERY_FAILED", ErrorType.BAD_REQUEST);
     }
 }
 public boolean delete(UUID user,UUID id){return repo.deleteOwned(id,user)==1;}
 public Connection connect(UUID user,UUID id)throws Exception {OracleServer s=owned(user,id);
  if (s.encryptionKeyVersion() == null || s.oracleSid() == null || s.oracleHome() == null)
   throw new com.zora.zora.common.error.ApiException("This older profile needs Oracle setup before verification.", "ORACLE_SETUP_REQUIRED", org.springframework.graphql.execution.ErrorType.BAD_REQUEST);
  Properties p=new Properties();p.setProperty("user",s.username());p.setProperty("password",cipher.decrypt(s));p.setProperty("oracle.net.CONNECT_TIMEOUT","10000");p.setProperty("oracle.jdbc.ReadTimeout","30000");return DriverManager.getConnection("jdbc:oracle:thin:@//"+s.host()+":"+s.port()+"/"+s.serviceName(),p);}
 public OracleServerView verify(UUID user,UUID id)throws Exception {try(Connection c=connect(user,id);Statement st=c.createStatement();ResultSet rs=st.executeQuery("SELECT SYS_CONTEXT('USERENV','INSTANCE_NAME') FROM dual")){if(!rs.next()||!owned(user,id).oracleSid().equalsIgnoreCase(rs.getString(1)))throw new IllegalStateException("Oracle instance mismatch");}if(repo.markVerified(id,user)!=1)throw new IllegalStateException("Server removed");return OracleServerView.from(owned(user,id));}
}
