package ru.afina.accountant.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.afina.accountant.model.User;
import ru.afina.accountant.model.enums.UserRole;
import ru.afina.accountant.repository.UserRepository;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserInitializationService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.default-admin.username}")
    private String defaultAdminUsername;

    @Value("${app.default-admin.password}")
    private String defaultAdminPassword;

    @Value("${app.default-admin.email}")
    private String defaultAdminEmail;

    @Value("${app.default-admin.full-name}")
    private String defaultAdminFullName;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void initDefaultAdminUser() {
        try {
            if (userRepository.findByUsername(defaultAdminUsername).isPresent()) {
                log.info("Пользователь SUPER_ADMIN уже существует: {}", defaultAdminUsername);
                return;
            }
            User adminUser = User.builder()
                    .username(defaultAdminUsername)
                    .password(passwordEncoder.encode(defaultAdminPassword))
                    .email(defaultAdminEmail)
                    .fullName(defaultAdminFullName)
                    .role(UserRole.SUPER_ADMIN)
                    .isActive(true)
                    .createdAt(LocalDateTime.now())
                    .updatedAt(LocalDateTime.now())
                    .build();
            userRepository.save(adminUser);
            log.info("Создан пользователь SUPER_ADMIN по умолчанию:");
            log.info("  Логин: {}", defaultAdminUsername);
            log.info("  Роль: {}", UserRole.SUPER_ADMIN);
        } catch (Exception e) {
            log.error("Ошибка при создании пользователя SUPER_ADMIN по умолчанию: {}", e.getMessage(), e);
        }
    }

}
