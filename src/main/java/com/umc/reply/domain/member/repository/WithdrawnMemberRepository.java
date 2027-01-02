package com.umc.reply.domain.member.repository;

import com.umc.reply.domain.member.entity.WithdrawnMember;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface WithdrawnMemberRepository extends JpaRepository<WithdrawnMember, String> {

    @Modifying
    @Query("DELETE FROM WithdrawnMember w WHERE w.withdrawnAt < :time")
    int deleteBefore(Instant time);
}
