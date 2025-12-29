package ru.afina.accountant.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.afina.accountant.model.User;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

}
