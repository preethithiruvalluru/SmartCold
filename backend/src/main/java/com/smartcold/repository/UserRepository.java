package com.smartcold.repository;

import java.util.*;
import org.springframework.data.jpa.repository.*;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    List<User> findByPasswordHash(String passwordHash);
}
