package com.umc.reply.domain.report.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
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
    private String improvement;

    /** 답글이 바뀌어 문구를 다시 만들어야 하는지 */
    private boolean needsRefresh;
}
