package com.project.online_platform.course.utils;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class SlugUtils {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");
    private static final Pattern EDGE_DASHES = Pattern.compile("^-+|-+$");

    private SlugUtils() {
    }

    // 1. Dùng để slug phù hợp từ tên tiêu đề (v.d. "  Lập trình C++ & Đại học!  "   →   "lap-trinh-c-dai-hoc") - chuẩn hóa url 

    public static String slugify(String input) {
        String s = input.trim().replace('đ', 'd').replace('Đ', 'D');
        s = Normalizer.normalize(s, Normalizer.Form.NFD);
        s = DIACRITICS.matcher(s).replaceAll("");
        s = NON_ALPHANUMERIC.matcher(s.toLowerCase(Locale.ROOT)).replaceAll("-");
        s = EDGE_DASHES.matcher(s).replaceAll("");
        return s.isEmpty() ? "course" : s;
    }
}
