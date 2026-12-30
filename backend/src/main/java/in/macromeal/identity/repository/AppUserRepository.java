package in.macromeal.identity.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByPhone(String phone);
    List<AppUser> findByRoleNotOrderById(in.macromeal.identity.api.Role role);
}
