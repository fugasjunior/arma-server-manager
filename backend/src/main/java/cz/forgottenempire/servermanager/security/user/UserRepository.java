package cz.forgottenempire.servermanager.security.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    boolean existsByUsername(String username);
    boolean existsByRolesId(Long roleId);
    Optional<User> findByExternalIssuerAndExternalSubject(String externalIssuer, String externalSubject);
}
