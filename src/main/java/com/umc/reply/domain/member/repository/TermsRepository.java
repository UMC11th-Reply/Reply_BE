package com.umc.reply.domain.member.repository;

import com.umc.reply.domain.member.entity.Terms;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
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

    /** 종류마다 지금 시행 중인 최신 버전 */
    @Query(
            value =
                    """
                    SELECT DISTINCT ON (type) * FROM terms
                    WHERE effective_at <= :now
                    ORDER BY type, effective_at DESC, id DESC
                    """,
            nativeQuery = true)
    List<Terms> findActive(Instant now);

    /** 동의 여부가 바뀔 때만 시각을 바꾼다. 없는 회원이면 저장하지 않고 0을 돌려준다. */
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO member_terms_agreement AS a (member_id, terms_id, agreed, agreed_at)
                    SELECT id, :termsId, :agreed, :now FROM member WHERE id = :memberId
                    ON CONFLICT (member_id, terms_id) DO UPDATE
                    SET agreed = EXCLUDED.agreed,
                        agreed_at = CASE WHEN a.agreed = EXCLUDED.agreed
                                         THEN a.agreed_at ELSE EXCLUDED.agreed_at END
                    """,
            nativeQuery = true)
    int saveAgreement(long memberId, long termsId, boolean agreed, Instant now);
}
