package com.umc.reply.domain.report.repository;

import com.umc.reply.domain.report.entity.ReplyInsight;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ReplyInsightRepository extends JpaRepository<ReplyInsight, Long> {

    List<ReplyInsight> findAllByReplyIdIn(Collection<Long> replyIds);

    @Modifying
    @Query("delete from ReplyInsight i where i.replyId in :replyIds")
    void deleteAllByReplyIdIn(Collection<Long> replyIds);
}
