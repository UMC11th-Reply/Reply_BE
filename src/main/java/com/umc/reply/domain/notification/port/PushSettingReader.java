package com.umc.reply.domain.notification.port;

/** 회원의 알림 설정을 읽는다. 구현이 없는 서버에서는 푸시를 보내지 않는다. */
public interface PushSettingReader {

    PushSetting read(long memberId);
}
