package com.example.backend.repository;

import com.example.backend.entity.PollOption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PollOptionRepo extends JpaRepository<PollOption,Long> {

    @Modifying
    @Query("UPDATE PollOption p SET p.voteCount = p.voteCount + 1 WHERE p.id = :id")
    int incrementVoteCount(@Param("id") Long id);
}
