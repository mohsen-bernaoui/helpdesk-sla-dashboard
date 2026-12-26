package io.github.mohsenbernaoui.helpdesk.demo;

import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exists only with the "demo" profile, so the sign-in page can offer the sample accounts. */
@RestController
@Profile("demo")
class DemoController {

    record Account(String label, String name, String username, String password) {
    }

    @GetMapping("/api/auth/demo")
    List<Account> accounts() {
        return List.of(
                new Account("Supervisor", "Sam Rivera", "sam", DemoData.PASSWORD),
                new Account("Agent", "Amy Chen", "amy", DemoData.PASSWORD));
    }
}
