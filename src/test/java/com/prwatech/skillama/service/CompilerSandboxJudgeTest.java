package com.prwatech.skillama.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompilerSandboxJudgeTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void normalizeOutputTrimsTrailingWhitespaceAndBlankLines() {
        assertEquals("a\nb", CompilerSandboxService.normalizeOutput("a  \nb  \n\n"));
        assertEquals("", CompilerSandboxService.normalizeOutput(null));
        assertEquals("6", CompilerSandboxService.normalizeOutput("6\n"));
    }

    @Test
    void isJudgeResponseDetectsBatchContract() throws Exception {
        ObjectNode judge = mapper.createObjectNode();
        judge.put("passed", 2);
        judge.put("total", 2);
        judge.putArray("cases");
        assertTrue(CompilerSandboxService.isJudgeResponse(judge));

        ObjectNode legacy = mapper.createObjectNode();
        legacy.put("status", "error");
        legacy.put("stdout", "");
        legacy.put("error", "EOFError");
        assertFalse(CompilerSandboxService.isJudgeResponse(legacy));
    }
}
