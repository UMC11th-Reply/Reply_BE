package com.umc.reply.global.external.push;

import java.util.Map;

/**
 * 기기 한 대에 보낼 푸시
 *
 * @param body 없으면 null
 * @param data 앱이 화면을 이동할 때 쓰는 값
 */
public record PushMessage(String token, String title, String body, Map<String, String> data) {

    /** 토큰이 로그에 섞이지 않게 한다. */
    @Override
    public String toString() {
        return "PushMessage[]";
    }
}
