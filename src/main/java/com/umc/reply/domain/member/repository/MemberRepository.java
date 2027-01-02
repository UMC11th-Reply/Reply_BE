package com.umc.reply.domain.member.repository;

import com.umc.reply.domain.member.entity.Member;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MemberRepository extends JpaRepository<Member, Long> {

    // TODO: 가게 API(PR 31)이 머지되면 StoreCommandService로 옮긴다.
    @Modifying
    @Query(value = "INSERT INTO store (member_id) VALUES (:memberId)", nativeQuery = true)
    void insertEmptyStore(long memberId);

    /** 탈퇴와 사진 변경이 겹치지 않게 회원을 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Member> findWithLockById(long id);

    /** 회원과 연결된 데이터는 DB의 ON DELETE CASCADE가 함께 지운다. */
    @Modifying
    @Query("DELETE FROM Member m WHERE m.id = :memberId")
    void deleteWithData(long memberId);

    /** null인 값은 그대로 둔다. 없는 회원이면 0이다. */
    @Modifying(clearAutomatically = true)
    @Query(
            """
            UPDATE Member m SET
              m.allAlert = coalesce(:all, m.allAlert),
              m.creditAlert = coalesce(:credit, m.creditAlert),
              m.serviceAlert = coalesce(:service, m.serviceAlert),
              m.reportAlert = coalesce(:report, m.reportAlert)
            WHERE m.id = :memberId
            """)
    int updateSettings(long memberId, Boolean all, Boolean credit, Boolean service, Boolean report);
}
