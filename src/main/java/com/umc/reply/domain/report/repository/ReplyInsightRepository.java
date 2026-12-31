package com.umc.reply.domain.report.repository;

import com.umc.reply.domain.report.entity.ReplyInsight;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReplyInsightRepository extends JpaRepository<ReplyInsight, Long> {

    List<ReplyInsight> findAllByReplyIdIn(Collection<Long> replyIds);
}
