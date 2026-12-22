package com.umc.reply;

import org.springframework.boot.SpringApplication;

public class TestReplyApplication {

    public static void main(String[] args) {
        SpringApplication.from(ReplyApplication::main)
                .with(TestcontainersConfiguration.class)
                .run(args);
    }
}
