package com.umc.reply.domain.admin.notice.service;

import com.umc.reply.domain.admin.notice.dto.ServiceNoticeResponse;
import com.umc.reply.domain.admin.notice.repository.ServiceNoticeRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ServiceNoticeQueryService {

    private static final int MAX_NOTICES = 20;

    private final ServiceNoticeRepository serviceNotices;

    public List<ServiceNoticeResponse> listRecent() {
        return serviceNotices.findRecent(Limit.of(MAX_NOTICES));
    }
}
