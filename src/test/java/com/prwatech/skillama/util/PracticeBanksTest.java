package com.prwatech.skillama.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PracticeBanksTest {

    @Test
    void globalSentinel() {
        assertTrue(PracticeBanks.isGlobal(PracticeBanks.GLOBAL_COURSE_ID));
        assertFalse(PracticeBanks.isGlobal("abc123"));
        assertFalse(PracticeBanks.isGlobal(null));
        assertEquals(PracticeBanks.BANK_KIND_GLOBAL, PracticeBanks.bankKindFor("__global__"));
        assertEquals(PracticeBanks.BANK_KIND_COURSE, PracticeBanks.bankKindFor("course-1"));
        assertTrue(PracticeBanks.GLOBAL_DSA_TOPICS.length >= 5);
    }
}
