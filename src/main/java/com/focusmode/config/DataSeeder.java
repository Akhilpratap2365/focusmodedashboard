package com.focusmode.config;

import com.focusmode.entity.FocusActionType;
import com.focusmode.entity.FocusPolicy;
import com.focusmode.entity.User;
import com.focusmode.repository.FocusPolicyRepository;
import com.focusmode.repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepository;
    private final FocusPolicyRepository focusPolicyRepository;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(UserRepository userRepository,
                      FocusPolicyRepository focusPolicyRepository,
                      PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.focusPolicyRepository = focusPolicyRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (!userRepository.existsByEmail("admin@focusmode.local")) {
            userRepository.save(new User(
                    "Focus Admin",
                    "admin@focusmode.local",
                    passwordEncoder.encode("admin123"),
                    "ADMIN"
            ));
        }

        if (!userRepository.existsByEmail("user@focusmode.local")) {
            userRepository.save(new User(
                    "Demo User",
                    "user@focusmode.local",
                    passwordEncoder.encode("user123"),
                    "USER"
            ));
        }

        seedPolicy(
                "Deep Work",
                "Minimizes chat, gaming, and entertainment desktop apps while keeping browsers, IDE, and OS tools accessible.",
                "Discord,Spotify,Steam,WhatsApp,Telegram,Slack",
                FocusActionType.MINIMIZE_DISTRACTIONS.name() + ","
                        + FocusActionType.SHOW_REMINDER_BANNER.name() + ","
                        + FocusActionType.RESTORE_ON_END.name(),
                25, 120, 10
        );

        seedPolicy(
                "Study Sprint",
                "Hides social messaging and media players during short timed study blocks with gentle reminders.",
                "Discord,WhatsApp,Telegram,Spotify,VLC,EpicGamesLauncher",
                FocusActionType.MINIMIZE_DISTRACTIONS.name() + ","
                        + FocusActionType.SHOW_REMINDER_BANNER.name() + ","
                        + FocusActionType.RESTORE_ON_END.name(),
                45, 90, 15
        );

        seedPolicy(
                "Gentle Reminder Only",
                "Leaves all windows untouched and only displays periodic voluntary focus reminders in the companion.",
                "Discord,Slack,WhatsApp",
                FocusActionType.SHOW_REMINDER_BANNER.name() + ","
                        + FocusActionType.RESTORE_ON_END.name(),
                15, 60, 5
        );
    }

    private void seedPolicy(String name,
                            String description,
                            String coveredApps,
                            String actions,
                            int defaultMinutes,
                            int maxMinutes,
                            int reminderMinutes) {
        if (focusPolicyRepository.existsByNameIgnoreCase(name)) {
            return;
        }
        FocusPolicy policy = new FocusPolicy();
        policy.setName(name);
        policy.setDescription(description);
        policy.setCoveredApps(coveredApps);
        policy.setConsentedActions(actions);
        policy.setDefaultDurationMinutes(defaultMinutes);
        policy.setMaxDurationMinutes(maxMinutes);
        policy.setReminderIntervalMinutes(reminderMinutes);
        policy.setActive(true);
        policy.setCreatedByEmail("admin@focusmode.local");
        focusPolicyRepository.save(policy);
    }
}
