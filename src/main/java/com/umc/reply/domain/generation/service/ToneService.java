package com.umc.reply.domain.generation.service;

import com.umc.reply.domain.generation.dto.request.UpdateToneRequest;
import com.umc.reply.domain.generation.dto.response.ToneResponse;
import com.umc.reply.domain.generation.dto.response.ToneSampleResponse;
import com.umc.reply.domain.generation.entity.ToneProfile;
import com.umc.reply.domain.generation.enums.Tone;
import com.umc.reply.domain.generation.exception.ToneErrorCode;
import com.umc.reply.domain.generation.repository.ToneRepository;
import com.umc.reply.domain.reply.service.query.AcceptedReplyQueryService;
import com.umc.reply.global.exception.BusinessException;
import com.umc.reply.global.exception.CommonErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
@RequiredArgsConstructor
public class ToneService {
    private final ToneRepository repository;
    private final AcceptedReplyQueryService replies;

    public ToneResponse get(long memberId) {
        return resolve(memberId, repository.lockProfile(memberId), null, null);
    }

    public ToneResponse update(long memberId, UpdateToneRequest request) {
        if (request.selectedTone() == null && request.useAcceptedReplies() == null)
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        return resolve(
                memberId,
                repository.lockProfile(memberId),
                request.selectedTone(),
                request.useAcceptedReplies());
    }

    public ToneSampleResponse addSample(long memberId, String raw) {
        String content = ToneSampleContent.clean(raw);
        ToneProfile profile = repository.lockProfile(memberId);
        if (profile.selectedTone() == Tone.PERSONAL) {
            // 채택 기록 삭제로 이미 비활성화된 말투가 예시 등록만으로 다시 선택되지 않게 한다.
            resolve(memberId, profile, null, null);
        }
        return repository.addSample(memberId, content);
    }

    public void deleteSample(long memberId, long sampleId) {
        ToneProfile profile = repository.lockProfile(memberId);
        if (!repository.deleteSample(memberId, sampleId))
            throw new BusinessException(ToneErrorCode.SAMPLE_NOT_FOUND);
        if (profile.selectedTone() == Tone.PERSONAL) resolve(memberId, profile, null, null);
    }

    private ToneResponse resolve(
            long memberId, ToneProfile current, Tone requested, Boolean useAccepted) {
        boolean enabled = useAccepted != null ? useAccepted : current.useAcceptedReplies();
        var samples = repository.samples(memberId);
        boolean available = !samples.isEmpty() || (enabled && replies.existsForMember(memberId));
        Tone selected = requested != null ? requested : current.selectedTone();
        if (selected == Tone.PERSONAL && !available) {
            if (requested == Tone.PERSONAL)
                throw new BusinessException(ToneErrorCode.PERSONAL_UNAVAILABLE);
            selected = Tone.FRIENDLY;
        }
        var next = new ToneProfile(selected, enabled);
        if (!next.equals(current)) repository.save(memberId, next);
        return new ToneResponse(selected, enabled, available, samples);
    }
}
