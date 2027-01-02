package com.umc.reply.domain.generation.repository;

import com.umc.reply.domain.generation.dto.response.ToneSampleResponse;
import com.umc.reply.domain.generation.entity.ToneProfile;
import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.exception.ToneErrorCode;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ToneRepository {
    private final JdbcClient jdbc;

    /** 설정이 아직 없는 회원도 동시에 들어온 부분 변경이 서로 덮어쓰지 않도록 직렬화한다. */
    public ToneProfile lockProfile(long memberId) {
        jdbc.sql("SELECT id FROM member WHERE id = ? FOR UPDATE")
                .param(memberId)
                .query(Long.class)
                .optional()
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
        return jdbc.sql(
                        "SELECT selected_tone, use_accepted_replies FROM tone_profile WHERE member_id = ?")
                .param(memberId)
                .query((rs, n) ->
                        new ToneProfile(
                                Tone.valueOf(rs.getString("selected_tone")),
                                rs.getBoolean("use_accepted_replies")))
                .optional()
                .orElse(ToneProfile.DEFAULT);
    }

    public void save(long memberId, ToneProfile profile) {
        jdbc.sql(
                        """
                        INSERT INTO tone_profile (member_id, selected_tone, use_accepted_replies)
                        VALUES (?, ?, ?)
                        ON CONFLICT (member_id) DO UPDATE
                        SET selected_tone = EXCLUDED.selected_tone,
                            use_accepted_replies = EXCLUDED.use_accepted_replies
                        """)
                .params(memberId, profile.selectedTone().name(), profile.useAcceptedReplies())
                .update();
    }

    public List<ToneSampleResponse> samples(long memberId) {
        return jdbc.sql(
                        """
                        SELECT id, content FROM tone_sample
                        WHERE member_id = ?
                        ORDER BY created_at DESC, id DESC
                        """)
                .param(memberId)
                .query(ToneSampleResponse.class)
                .list();
    }

    public ToneSampleResponse addSample(long memberId, String content) {
        return jdbc.sql(
                        "INSERT INTO tone_sample (member_id, content) VALUES (?, ?) RETURNING id, content")
                .params(memberId, content)
                .query(ToneSampleResponse.class)
                .single();
    }

    public ToneSampleResponse updateSample(long memberId, long sampleId, String content) {
        return jdbc.sql(
                        "UPDATE tone_sample SET content = ? WHERE member_id = ? AND id = ? RETURNING id, content")
                .params(content, memberId, sampleId)
                .query(ToneSampleResponse.class)
                .optional()
                .orElseThrow(() -> new BusinessException(ToneErrorCode.SAMPLE_NOT_FOUND));
    }

    public boolean deleteSample(long memberId, long sampleId) {
        return jdbc.sql("DELETE FROM tone_sample WHERE member_id = ? AND id = ?")
                        .params(memberId, sampleId)
                        .update()
                == 1;
    }
}
