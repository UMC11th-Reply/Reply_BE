package com.umc.reply.domain.usage.controller;

import com.umc.reply.domain.usage.controller.docs.AdRewardControllerDocs;
import com.umc.reply.domain.usage.service.command.AdRewardCommandService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/ads/rewards/callback")
public class AdRewardController implements AdRewardControllerDocs {

    private final AdRewardCommandService adRewardCommandService;

    /** 서명은 받은 쿼리 문자열로 확인해야 해서 값을 따로 받지 않는다. */
    @Override
    @GetMapping
    public void receive(HttpServletRequest request) {
        adRewardCommandService.receive(request.getQueryString());
    }
}
