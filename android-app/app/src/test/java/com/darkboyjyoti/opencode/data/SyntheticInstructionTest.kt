package com.darkboyjyoti.opencode.data

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyntheticInstructionTest {
    private val instructionMetadata: JsonObject = buildJsonObject {
        put("instruction", buildJsonObject {
            put("paths", "[\"/repo/AGENTS.md\"]")
        })
    }

    @Test fun syntheticInstructionMetadataIsHidden() {
        assertTrue(
            isInjectedInstructionMessage(
                type = "synthetic",
                metadata = instructionMetadata,
                text = "Instructions from: /repo/AGENTS.md\n# AGENTS.md",
            )
        )
    }

    @Test fun syntheticInstructionPrefixIsHiddenEvenWithoutMetadata() {
        assertTrue(
            isInjectedInstructionMessage(
                type = "synthetic",
                metadata = null,
                text = "Instructions from: /repo/AGENTS.md\n# AGENTS.md",
            )
        )
    }

    @Test fun realUserPromptWithSamePrefixStaysVisible() {
        assertFalse(
            isInjectedInstructionMessage(
                type = "user",
                metadata = instructionMetadata,
                text = "Instructions from: /repo/AGENTS.md",
            )
        )
    }

    @Test fun syntheticBackgroundAndRestartMessagesAreNotHidden() {
        assertFalse(
            isInjectedInstructionMessage(
                type = "synthetic",
                metadata = buildJsonObject { put("source", "shell") },
                text = "<background-result kind=\"shell\" id=\"sh_1\" state=\"completed\"></background-result>",
            )
        )
        assertFalse(
            isInjectedInstructionMessage(
                type = "synthetic",
                metadata = null,
                text = "The server restarted while you were working",
            )
        )
    }
}
