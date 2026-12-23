package com.smartcold.repository;

import java.util.*;
import org.springframework.data.jpa.repository.*;

import com.smartcold.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAssignmentRepository extends JpaRepository<UserAssignment, Long> {

    List<UserAssignment> findByUserId(Long userId);

    @Modifying
    @Query("delete from UserAssignment a where a.userId = ?1")
    void deleteAllForUser(Long userId);
}
