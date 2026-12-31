package com.umc.reply.domain.report.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 가게의 한 달 리포트. 건수는 저장하지 않고 남은 답글에서 계산하며, AI가 쓴 문구만 저장한다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MonthlyReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long storeId;

    /** 한국 시간의 달. YYYY-MM */
    private String yearMonth;

    private String summary;

    /** 고쳐볼 점 */
    @JdbcTypeCode(SqlTypes.JSON)
    private ReportImprovement improvement;

    /** 답글이 바뀌어 문구를 다시 만들어야 하는지 */
    private boolean needsRefresh;

    /** 도착한 시각. 아직 발행하지 않았으면 null */
    private Instant publishedAt;

    /** 마이에서 처음 읽은 시각 */
    private Instant readAt;

    public boolean isPublished() {
        return publishedAt != null;
    }

    public void publish(Instant now) {
        publishedAt = now;
    }

    /** 새 문구로 바꾼다. 남은 리뷰가 없으면 둘 다 null이다. */
    public void write(String summary, ReportImprovement improvement) {
        this.summary = summary;
        this.improvement = improvement;
        needsRefresh = false;
    }
}
