package com.umc.reply.domain.member.repository;

import com.umc.reply.domain.member.entity.Terms;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface TermsRepository extends JpaRepository<Terms, Long> {

    /** 종류마다 지금 시행 중인 최신 버전만 본다. 필수 약관이 하나도 없으면 false다. */
    @Query(
            value =
                    """
                    SELECT count(*) > 0 AND coalesce(bool_and(coalesce(a.agreed, false)), false)
                    FROM (
                      SELECT DISTINCT ON (type) id, required FROM terms
                      WHERE effective_at <= :now
                      ORDER BY type, effective_at DESC, id DESC
                    ) t
                    LEFT JOIN member_terms_agreement a
                      ON a.terms_id = t.id AND a.member_id = :memberId
                    WHERE t.required
                    """,
            nativeQuery = true)
    boolean hasAgreedToRequired(long memberId, Instant now);
}
