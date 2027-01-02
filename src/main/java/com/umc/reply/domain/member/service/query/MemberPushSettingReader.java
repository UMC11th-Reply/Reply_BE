package com.umc.reply.domain.member.service.query;

import com.umc.reply.domain.member.dto.response.NotificationSettingsResponse;
import com.umc.reply.domain.notification.port.PushSetting;
import com.umc.reply.domain.notification.port.PushSettingReader;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 푸시를 보낼 때 회원이 저장한 알림 설정을 알려 준다. */
@Component
@RequiredArgsConstructor
public class MemberPushSettingReader implements PushSettingReader {

    private final MemberQueryService memberQueryService;

    @Override
    public PushSetting read(long memberId) {
        NotificationSettingsResponse settings = memberQueryService.getSettings(memberId);
        return new PushSetting(
                settings.allAlert(),
                settings.creditAlert(),
                settings.serviceAlert(),
                settings.reportAlert());
    }
}
