package io.github.mohsenbernaoui.helpdesk.user;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface UserRepository extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByUsername(String username);

    /** Locked while routing, so nobody can go unavailable halfway through being chosen. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<UserAccount> findByTeamIdAndRoleAndAvailableTrue(Long teamId, Role role);

    List<UserAccount> findByTeamIsNotNullOrderByDisplayName();
}
