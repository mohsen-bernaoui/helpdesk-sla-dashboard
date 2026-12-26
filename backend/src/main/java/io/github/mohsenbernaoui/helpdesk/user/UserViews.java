package io.github.mohsenbernaoui.helpdesk.user;

public final class UserViews {

    private UserViews() {
    }

    public record Me(Long id, String username, String displayName, Role role, Long teamId, String teamName,
            boolean available) {

        static Me of(UserAccount u) {
            var team = u.getTeam();
            return new Me(u.getId(), u.getUsername(), u.getDisplayName(), u.getRole(),
                    team == null ? null : team.getId(), team == null ? null : team.getName(), u.isAvailable());
        }
    }

    public record Agent(Long id, String displayName, Long teamId, boolean available) {
    }
}
