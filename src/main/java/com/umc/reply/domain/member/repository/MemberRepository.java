package com.umc.reply.domain.member.repository;

import com.umc.reply.domain.member.entity.Member;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MemberRepository extends JpaRepository<Member, Long> {

    // TODO: 가게 API(PR 31)이 머지되면 StoreCommandService로 옮긴다.
    @Modifying
    @Query(value = "INSERT INTO store (member_id) VALUES (:memberId)", nativeQuery = true)
    void insertEmptyStore(long memberId);
}
