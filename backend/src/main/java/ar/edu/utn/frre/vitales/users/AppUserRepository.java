package ar.edu.utn.frre.vitales.users;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import ar.edu.utn.frre.vitales.security.Role;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    List<AppUser> findByRoleInAndActiveTrue(List<Role> roles);

    List<AppUser> findAllByOrderByFullNameAsc();
}
