package com.project.online_platform.demo;

import java.util.UUID;

/** Fixed ids so the demo script can name them. Printed form: 00000000-0000-000c-0000-000000000001 for course 1, and so on. */
final class DemoData {

    static final UUID ADMIN = new UUID(0, 0xa1);
    static final UUID LEARNER_AN = new UUID(0, 0x01);
    static final UUID LEARNER_BINH = new UUID(0, 0x02);
    static final UUID INSTRUCTOR = new UUID(0, 0x10);

    static final UUID COURSE_DB = new UUID(0xc, 1);
    static final UUID COURSE_WEB = new UUID(0xc, 2);
    static final UUID COURSE_DRAFT = new UUID(0xc, 3);

    private DemoData() {
    }
}
