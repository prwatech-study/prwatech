package com.prwatech.skillama.util;

/**
 * Practice Session bank scopes.
 * Course banks use a real course Mongo id; the global DSA bank uses {@link #GLOBAL_COURSE_ID}.
 */
public final class PracticeBanks {

    /** Sentinel courseId for the platform-wide DSA practice bank (not a real Course document). */
    public static final String GLOBAL_COURSE_ID = "__global__";

    public static final String BANK_KIND_COURSE = "COURSE";
    public static final String BANK_KIND_GLOBAL = "GLOBAL";

    /** Fixed topic pack for AI global bank fill (Skillama-authored — not scraped). */
    public static final String[] GLOBAL_DSA_TOPICS = {
            "Arrays",
            "Strings",
            "Hash Maps",
            "Two Pointers",
            "Sliding Window",
            "Stacks",
            "Queues",
            "Linked Lists",
            "Binary Trees",
            "Binary Search",
            "Recursion",
            "Dynamic Programming",
            "Greedy",
            "Graphs BFS DFS",
            "Sorting"
    };

    private PracticeBanks() {}

    public static boolean isGlobal(String courseId) {
        return GLOBAL_COURSE_ID.equals(courseId);
    }

    public static String bankKindFor(String courseId) {
        return isGlobal(courseId) ? BANK_KIND_GLOBAL : BANK_KIND_COURSE;
    }
}
