package com.umc.reply.domain.reply.service;

import com.umc.reply.global.exception.InvalidInputException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalQuery;

/** 답글을 저장한 기간. 끝 시각은 포함하지 않는다. */
public record ReplyPeriod(Instant from, Instant to) {

    private static final ReplyPeriod ALL =
            new ReplyPeriod(Instant.EPOCH, Instant.parse("9999-12-31T00:00:00Z"));

    /** 연도는 네 자리만 받는다. DB가 다룰 수 없는 먼 연도가 들어가지 않게 한다. */
    private static final DateTimeFormatter MONTH =
            new DateTimeFormatterBuilder()
                    .appendValue(ChronoField.YEAR, 4)
                    .appendPattern("-MM")
                    .toFormatter();

    /** 2월 30일을 2월 28일로 바꾸지 않고 틀린 날짜로 본다. */
    private static final DateTimeFormatter DATE =
            new DateTimeFormatterBuilder()
                    .append(MONTH)
                    .appendPattern("-dd")
                    .toFormatter()
                    .withResolverStyle(ResolverStyle.STRICT);

    public static ReplyPeriod ofMonth(String yearMonth, ZoneId zone) {
        YearMonth month =
                parse(
                        "yearMonth",
                        yearMonth,
                        MONTH,
                        YearMonth::from,
                        "YYYY-MM 형식의 유효한 월을 입력해 주세요.");
        return ofMonth(month, zone);
    }

    public static ReplyPeriod ofMonth(YearMonth month, ZoneId zone) {
        return between(month.atDay(1), month.plusMonths(1).atDay(1), zone);
    }

    /** 종료일 당일까지 포함한다. 둘 다 보내지 않았으면 모든 답글이다. */
    public static ReplyPeriod ofDates(String startDate, String endDate, Clock clock) {
        if (startDate == null && endDate == null) {
            return ALL;
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate start = parseDate("startDate", startDate, today);
        LocalDate end = parseDate("endDate", endDate, today);
        if (end.isBefore(start)) {
            throw new InvalidInputException("endDate", "종료일은 시작일보다 빠를 수 없습니다.");
        }
        return between(start, end.plusDays(1), clock.getZone());
    }

    private static LocalDate parseDate(String field, String value, LocalDate today) {
        if (value == null) {
            throw new InvalidInputException(field, "시작일과 종료일을 함께 보내 주세요.");
        }
        LocalDate date =
                parse(field, value, DATE, LocalDate::from, "YYYY-MM-DD 형식의 유효한 날짜를 입력해 주세요.");
        if (date.isAfter(today)) {
            throw new InvalidInputException(field, "오늘까지의 날짜를 보내 주세요.");
        }
        return date;
    }

    private static <T> T parse(
            String field,
            String value,
            DateTimeFormatter format,
            TemporalQuery<T> type,
            String message) {
        try {
            return format.parse(value, type);
        } catch (DateTimeParseException e) {
            throw new InvalidInputException(field, message);
        }
    }

    private static ReplyPeriod between(LocalDate firstDay, LocalDate nextDay, ZoneId zone) {
        return new ReplyPeriod(
                firstDay.atStartOfDay(zone).toInstant(), nextDay.atStartOfDay(zone).toInstant());
    }
}
