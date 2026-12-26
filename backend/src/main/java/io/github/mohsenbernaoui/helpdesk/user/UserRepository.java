package io.github.mohsenbernaoui.helpdesk.user;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByUsername(String username);

    List<UserAccount> findByTeamIdAndRoleAndAvailableTrue(Long teamId, Role role);

    List<UserAccount> findByTeamIsNotNullOrderByDisplayName();
}
