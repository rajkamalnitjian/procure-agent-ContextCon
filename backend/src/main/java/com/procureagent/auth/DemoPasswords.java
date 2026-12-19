package com.procureagent.auth;

import com.procureagent.approval.AppUser;
import com.procureagent.approval.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/** Gives the seeded demo users a password on first start, so they can sign in like anyone else. */
@Component
public class DemoPasswords implements ApplicationRunner {
    /** Users 1-9 come from the V2 and V5 seeds. Later users (sign-up, Google) never get the demo password. */
    private static final long LAST_SEEDED_ID = 9;
    private static final Logger log = LoggerFactory.getLogger(DemoPasswords.class);

    private final AppUserRepository users;
    private final String password;

    public DemoPasswords(AppUserRepository users, @Value("${procure.auth.demo-password:demo1234}") String password) {
        this.users = users;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (password == null || password.isBlank()) return;
        List<AppUser> missing = users.findByPasswordHashIsNullAndIdLessThanEqual(LAST_SEEDED_ID);
        if (missing.isEmpty()) return;
        String hash = AuthController.BCRYPT.encode(password);
        missing.forEach(u -> u.passwordHash = hash);
        users.saveAll(missing);
        log.info("Set the demo password for {} seeded users", missing.size());
    }
}
