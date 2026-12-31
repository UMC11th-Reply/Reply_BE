package com.umc.reply.domain.generation.entity;

import com.umc.reply.domain.generation.enums.Tone;

public record ToneProfile(Tone selectedTone, boolean useAcceptedReplies) {
    public static final ToneProfile DEFAULT = new ToneProfile(Tone.FRIENDLY, true);
}
