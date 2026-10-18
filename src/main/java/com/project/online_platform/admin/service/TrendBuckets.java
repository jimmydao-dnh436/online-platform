package com.project.online_platform.admin.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.project.online_platform.admin.dto.DashboardResponse.TrendPoint;
import com.project.online_platform.admin.dto.Granularity;

/** Pure helper: counts times per day or ISO week (UTC); every bucket of the range is present, even when 0. */
final class TrendBuckets {

    private TrendBuckets() {
    }

    static LocalDate bucketStart(LocalDate day, Granularity g) {
        return g == Granularity.WEEK ? day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) : day;
    }

    static List<TrendPoint> build(LocalDate from, LocalDate to, Granularity g, Collection<Instant> enrolments,
            Collection<Instant> completions) {
        Map<LocalDate, long[]> buckets = new LinkedHashMap<>();
        for (LocalDate d = bucketStart(from, g); !d.isAfter(to); d = g == Granularity.WEEK ? d.plusWeeks(1) : d.plusDays(1)) {
            buckets.put(d, new long[2]);
        }
        count(enrolments, g, buckets, 0);
        count(completions, g, buckets, 1);
        List<TrendPoint> points = new ArrayList<>();
        buckets.forEach((start, c) -> points.add(new TrendPoint(start, c[0], c[1])));
        return points;
    }

    private static void count(Collection<Instant> times, Granularity g, Map<LocalDate, long[]> buckets, int slot) {
        for (Instant t : times) {
            long[] c = buckets.get(bucketStart(LocalDate.ofInstant(t, ZoneOffset.UTC), g));
            if (c != null) {
                c[slot]++;
            }
        }
    }
}
